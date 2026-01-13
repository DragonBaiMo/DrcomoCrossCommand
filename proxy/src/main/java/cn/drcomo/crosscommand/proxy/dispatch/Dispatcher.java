package cn.drcomo.crosscommand.proxy.dispatch;

import cn.drcomo.crosscommand.proxy.config.ProxyConfig;
import cn.drcomo.crosscommand.proxy.macro.MacroManager;
import cn.drcomo.crosscommand.proxy.plan.ExecutionPlan;
import cn.drcomo.crosscommand.proxy.protocol.ExecMessage;
import cn.drcomo.crosscommand.proxy.transport.ConnectionRegistry;
import cn.drcomo.crosscommand.proxy.transport.ProxyWebSocketServer;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

import java.util.List;

/**
 * 请求分发器。
 * <p>
 * 负责将执行计划分发到各个目标服务器，创建聚合状态并跟踪结果。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class Dispatcher {

    private final ProxyConfig config;
    private final ConnectionRegistry registry;
    private final MacroManager macroManager;
    private final Aggregator aggregator;
    private final Logger logger;

    // WebSocket 服务器引用（延迟设置）
    private volatile ProxyWebSocketServer wsServer;

    /**
     * 创建分发器。
     *
     * @param config       配置管理器
     * @param registry     连接注册表
     * @param macroManager 宏命令管理器
     * @param aggregator   聚合器
     * @param logger       日志记录器
     */
    public Dispatcher(@NotNull ProxyConfig config,
                      @NotNull ConnectionRegistry registry,
                      @NotNull MacroManager macroManager,
                      @NotNull Aggregator aggregator,
                      @NotNull Logger logger) {
        this.config = config;
        this.registry = registry;
        this.macroManager = macroManager;
        this.aggregator = aggregator;
        this.logger = logger;
    }

    /**
     * 设置 WebSocket 服务器引用。
     *
     * @param wsServer WebSocket 服务器
     */
    public void setWsServer(@NotNull ProxyWebSocketServer wsServer) {
        this.wsServer = wsServer;
    }

    /**
     * 分发执行计划。
     *
     * @param plan 执行计划
     * @return 分发结果
     */
    @NotNull
    public DispatchResult dispatch(@NotNull ExecutionPlan plan) {
        if (wsServer == null) {
            logger.error("[Dispatcher] WebSocket 服务器未初始化");
            return DispatchResult.failure("WebSocket server not initialized");
        }

        String requestId = plan.getPlanId();
        long deadlineAt = System.currentTimeMillis() + config.getDispatchTimeoutMs();

        // 创建聚合状态
        AggregationState state = new AggregationState(
                requestId,
                plan.getIssuerId(),
                plan,
                deadlineAt
        );

        // 注册到聚合器
        aggregator.register(state);

        logger.info("[Dispatcher] 开始分发: requestId={}, targets={}, commands={}",
                requestId, plan.getTargetCount(), plan.getCommandCount());

        // 分发到每个目标
        int sentCount = 0;
        for (String serverName : plan.getTargets()) {
            // 检查连接状态
            if (!registry.isReady(serverName)) {
                state.setResult(serverName, ResultItem.notConnected(serverName));
                logger.debug("[Dispatcher] 服务器未连接: {}", serverName);
                continue;
            }

            // 替换 {server} 占位符
            List<String> expandedCommands = macroManager.expandServerPlaceholder(
                    plan.getCommands(), serverName);

            // 创建 Exec 消息
            ExecMessage exec = new ExecMessage(
                    requestId,
                    serverName,
                    expandedCommands,
                    config.getDispatchTimeoutMs(),
                    System.currentTimeMillis()
            );

            // 发送
            boolean sent = wsServer.sendExec(serverName, exec);
            if (sent) {
                sentCount++;
            } else {
                state.setResult(serverName, ResultItem.notConnected(serverName));
            }
        }

        logger.debug("[Dispatcher] 分发完成: requestId={}, sent={}/{}",
                requestId, sentCount, plan.getTargetCount());

        return DispatchResult.success(requestId, sentCount);
    }

    /**
     * 分发结果。
     */
    public static class DispatchResult {

        private final boolean success;
        private final String requestId;
        private final int sentCount;
        private final String errorMessage;

        private DispatchResult(boolean success, String requestId, int sentCount, String errorMessage) {
            this.success = success;
            this.requestId = requestId;
            this.sentCount = sentCount;
            this.errorMessage = errorMessage;
        }

        /**
         * 创建成功结果。
         *
         * @param requestId 请求 ID
         * @param sentCount 已发送数量
         * @return 成功结果
         */
        public static DispatchResult success(@NotNull String requestId, int sentCount) {
            return new DispatchResult(true, requestId, sentCount, null);
        }

        /**
         * 创建失败结果。
         *
         * @param errorMessage 错误信息
         * @return 失败结果
         */
        public static DispatchResult failure(@NotNull String errorMessage) {
            return new DispatchResult(false, null, 0, errorMessage);
        }

        /**
         * 是否成功。
         *
         * @return true 成功
         */
        public boolean isSuccess() {
            return success;
        }

        /**
         * 获取请求 ID。
         *
         * @return 请求 ID
         */
        public String getRequestId() {
            return requestId;
        }

        /**
         * 获取已发送数量。
         *
         * @return 已发送数量
         */
        public int getSentCount() {
            return sentCount;
        }

        /**
         * 获取错误信息。
         *
         * @return 错误信息
         */
        public String getErrorMessage() {
            return errorMessage;
        }
    }
}
