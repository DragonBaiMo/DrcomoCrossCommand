package cn.drcomo.crosscommand.proxy.dispatch;

import cn.drcomo.crosscommand.proxy.format.ResultFormatter;
import cn.drcomo.crosscommand.proxy.protocol.ExecResponseMessage;
import cn.drcomo.crosscommand.proxy.protocol.ResultMessage;
import cn.drcomo.crosscommand.proxy.transport.BridgeSession;
import cn.drcomo.crosscommand.proxy.transport.ConnectionRegistry;
import com.google.gson.Gson;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 结果聚合器。
 * <p>
 * 负责收集 Bridge 返回的执行结果，管理聚合状态，
 * 在全部完成或超时后触发最终回显。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class Aggregator {

    private static final Gson GSON = new Gson();

    /** 活跃的聚合状态 */
    private final Map<String, AggregationState> activeStates = new ConcurrentHashMap<>();

    private final ProxyServer proxyServer;
    private final ResultFormatter formatter;
    private final Logger logger;
    private final ScheduledExecutorService timeoutExecutor;

    /** 连接注册表（用于向 Bridge 发送 exec_response） */
    private volatile ConnectionRegistry registry;

    /**
     * 创建聚合器。
     *
     * @param proxyServer 代理服务器
     * @param formatter   结果格式化器
     * @param logger      日志记录器
     */
    public Aggregator(@NotNull ProxyServer proxyServer,
                      @NotNull ResultFormatter formatter,
                      @NotNull Logger logger) {
        this.proxyServer = proxyServer;
        this.formatter = formatter;
        this.logger = logger;
        this.timeoutExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "DrcomoCrossCommand-Aggregator");
            t.setDaemon(true);
            return t;
        });
    }

    /**
     * 设置连接注册表（用于向 Bridge 回传 exec_response）。
     *
     * @param registry 连接注册表
     */
    public void setRegistry(@NotNull ConnectionRegistry registry) {
        this.registry = registry;
    }

    /**
     * 注册聚合状态。
     *
     * @param state 聚合状态
     */
    public void register(@NotNull AggregationState state) {
        activeStates.put(state.getRequestId(), state);

        // 调度超时检查
        long delay = state.getDeadlineAt() - System.currentTimeMillis();
        if (delay > 0) {
            timeoutExecutor.schedule(() -> checkTimeout(state.getRequestId()), delay, TimeUnit.MILLISECONDS);
        } else {
            // 已经超时
            checkTimeout(state.getRequestId());
        }

        logger.debug("[Aggregator] 注册聚合状态: {}", state.getRequestId());
    }

    /**
     * 处理结果消息。
     *
     * @param result 结果消息
     */
    public void onResult(@NotNull ResultMessage result) {
        AggregationState state = activeStates.get(result.getRequestId());
        if (state == null) {
            logger.debug("[Aggregator] 收到未知请求 ID 的结果: {}", result.getRequestId());
            return;
        }

        if (state.isFinalized()) {
            logger.debug("[Aggregator] 请求已完成，忽略结果: {}", result.getRequestId());
            return;
        }

        // 转换为 ResultItem
        ResultItem item;
        if (result.isOk()) {
            item = ResultItem.success(result.getServerName(), result.getOutputTail());
        } else {
            item = ResultItem.failed(result.getServerName(), result.getErrorCode(),
                    result.getErrorMessage(), result.getOutputTail());
        }

        // 设置结果
        boolean isNew = state.setResult(result.getServerName(), item);
        if (!isNew) {
            logger.debug("[Aggregator] 收到重复结果: {} from {}", result.getRequestId(), result.getServerName());
            return;
        }

        logger.debug("[Aggregator] 收到结果: requestId={}, server={}, completed={}/{}",
                result.getRequestId(), result.getServerName(),
                state.getCompletedCount(), state.getTotalTargets());

        // 检查是否全部完成
        if (state.isAllCompleted()) {
            finalize(state);
        }
    }

    /**
     * 检查超时。
     *
     * @param requestId 请求 ID
     */
    private void checkTimeout(String requestId) {
        AggregationState state = activeStates.get(requestId);
        if (state == null || state.isFinalized()) {
            return;
        }

        logger.debug("[Aggregator] 超时检查: {}", requestId);

        // 填充超时结果
        state.fillTimeoutResults();

        // 完成
        finalize(state);
    }

    /**
     * 完成聚合并发送结果。
     *
     * @param state 聚合状态
     */
    private void finalize(AggregationState state) {
        // 确保只执行一次
        if (!state.tryFinalize()) {
            return;
        }

        // 移除状态
        activeStates.remove(state.getRequestId());

        logger.info("[Aggregator] 请求完成: requestId={}, success={}, failed={}, disconnected={}, timeout={}",
                state.getRequestId(),
                state.countSuccess(),
                state.countFailed(),
                state.countNotConnected(),
                state.countTimeout());

        // 如果请求来自 Bridge，则发送 exec_response 回源 Bridge
        if (state.isFromBridge()) {
            sendExecResponseToBridge(state);
        } else {
            // 获取执行者并发送结果（Velocity 命令）
            CommandSource source = resolveIssuer(state.getIssuerId());
            if (source != null) {
                formatter.sendResult(source, state);
            }
        }

        // 记录审计日志
        logAudit(state);
    }

    /**
     * 向来源 Bridge 发送 exec_response。
     *
     * @param state 聚合状态
     */
    private void sendExecResponseToBridge(AggregationState state) {
        if (registry == null) {
            logger.warn("[Aggregator] 无法发送 exec_response：registry 未设置");
            return;
        }

        BridgeSession session = registry.getByServerName(state.getSourceBridgeName());
        if (session == null || !session.isReady()) {
            logger.warn("[Aggregator] 无法发送 exec_response：源 Bridge {} 已离线",
                    state.getSourceBridgeName());
            return;
        }

        // 构造 exec_response
        List<ExecResponseMessage.ResultItem> resultItems = new ArrayList<>();
        boolean allOk = true;

        for (Map.Entry<String, ResultItem> entry : state.getResults().entrySet()) {
            ResultItem item = entry.getValue();
            boolean itemOk = item.getStatus() == ResultItem.Status.SUCCESS;
            if (!itemOk) {
                allOk = false;
            }

            String errorCode = "";
            String errorMessage = "";
            if (item.getStatus() == ResultItem.Status.FAILED) {
                errorCode = item.getErrorCode() != null ? item.getErrorCode() : "FAILED";
                errorMessage = item.getErrorMessage() != null ? item.getErrorMessage() : "";
            } else if (item.getStatus() == ResultItem.Status.NOT_CONNECTED) {
                errorCode = "NOT_CONNECTED";
                errorMessage = "Server not connected";
            } else if (item.getStatus() == ResultItem.Status.TIMEOUT) {
                errorCode = "TIMEOUT";
                errorMessage = "Execution timeout";
            }

            resultItems.add(new ExecResponseMessage.ResultItem(
                    entry.getKey(),
                    itemOk,
                    errorCode,
                    errorMessage,
                    item.getOutputTail() != null ? item.getOutputTail() : new ArrayList<>(),
                    item.getFinishedAt()
            ));
        }

        ExecResponseMessage response = new ExecResponseMessage(
                state.getRequestId(),
                allOk,
                allOk ? "OK" : "PARTIAL_FAILURE",
                allOk ? "" : "Some targets failed",
                resultItems
        );

        String json = GSON.toJson(response);
        session.send(json);

        logger.debug("[Aggregator] 已发送 exec_response 到 Bridge {}: requestId={}",
                state.getSourceBridgeName(), state.getRequestId());
    }

    /**
     * 解析执行者。
     *
     * @param issuerId 执行者 ID
     * @return 命令源，找不到返回 null
     */
    private CommandSource resolveIssuer(String issuerId) {
        if ("CONSOLE".equals(issuerId)) {
            return proxyServer.getConsoleCommandSource();
        }

        try {
            UUID uuid = UUID.fromString(issuerId);
            Optional<Player> playerOpt = proxyServer.getPlayer(uuid);
            return playerOpt.orElse(null);
        } catch (IllegalArgumentException e) {
            // 尝试按名称查找
            Optional<Player> playerOpt = proxyServer.getPlayer(issuerId);
            return playerOpt.orElse(null);
        }
    }

    /**
     * 记录审计日志。
     *
     * @param state 聚合状态
     */
    private void logAudit(AggregationState state) {
        logger.info("[Audit] requestId={}, issuer={}, mode={}, target={}, targets={}, commands={}, " +
                        "success={}, failed={}, disconnected={}, timeout={}",
                state.getRequestId(),
                state.getIssuerId(),
                state.getPlan().getMode(),
                state.getPlan().getTargetExpr(),
                state.getTotalTargets(),
                state.getPlan().getCommandCount(),
                state.countSuccess(),
                state.countFailed(),
                state.countNotConnected(),
                state.countTimeout());
    }

    /**
     * 获取活跃状态数量。
     *
     * @return 数量
     */
    public int getActiveCount() {
        return activeStates.size();
    }

    /**
     * 关闭聚合器。
     */
    public void shutdown() {
        timeoutExecutor.shutdown();
        try {
            if (!timeoutExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                timeoutExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            timeoutExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        activeStates.clear();
    }
}
