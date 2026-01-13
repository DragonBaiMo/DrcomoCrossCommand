package cn.drcomo.crosscommand.proxy.transport;

import cn.drcomo.crosscommand.proxy.config.ProxyConfig;
import cn.drcomo.crosscommand.proxy.dispatch.Aggregator;
import cn.drcomo.crosscommand.proxy.dispatch.AggregationState;
import cn.drcomo.crosscommand.proxy.dispatch.ResultItem;
import cn.drcomo.crosscommand.proxy.plan.ExecutionPlan;
import cn.drcomo.crosscommand.proxy.protocol.*;
import cn.drcomo.crosscommand.proxy.resolve.TargetResolver;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Proxy WebSocket 服务端。
 * <p>
 * 监听来自 Bridge 端的连接，处理 hello/result 消息，
 * 管理 Bridge 会话生命周期。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class ProxyWebSocketServer extends WebSocketServer {

    private static final Gson GSON = new Gson();
    private static final String SESSION_KEY = "bridge_session";

    private final ProxyConfig config;
    private final ConnectionRegistry registry;
    private final Aggregator aggregator;
    private final Logger logger;

    /** 目标解析器（用于处理 exec_request） */
    private volatile TargetResolver targetResolver;

    /**
     * 创建 WebSocket 服务端。
     *
     * @param config     配置管理器
     * @param registry   连接注册表
     * @param aggregator 结果聚合器
     * @param logger     日志记录器
     */
    public ProxyWebSocketServer(@NotNull ProxyConfig config,
                                @NotNull ConnectionRegistry registry,
                                @NotNull Aggregator aggregator,
                                @NotNull Logger logger) {
        super(new InetSocketAddress(config.getListenHost(), config.getListenPort()));
        this.config = config;
        this.registry = registry;
        this.aggregator = aggregator;
        this.logger = logger;

        // 设置连接丢失超时
        setConnectionLostTimeout(30);
    }

    /**
     * 设置目标解析器（用于处理 exec_request）。
     *
     * @param targetResolver 目标解析器
     */
    public void setTargetResolver(@NotNull TargetResolver targetResolver) {
        this.targetResolver = targetResolver;
    }

    @Override
    public void onOpen(WebSocket conn, ClientHandshake handshake) {
        String sessionId = UUID.randomUUID().toString();
        String remoteAddress = conn.getRemoteSocketAddress().toString();

        BridgeSession session = new BridgeSession(sessionId, conn, remoteAddress);
        conn.setAttachment(session);
        registry.register(session);

        logger.debug("[WS] 新连接: {} 来自 {}", sessionId, remoteAddress);
    }

    @Override
    public void onClose(WebSocket conn, int code, String reason, boolean remote) {
        BridgeSession session = conn.getAttachment();
        if (session != null) {
            String serverName = session.getServerName();
            registry.unregister(session);
            logger.info("[WS] 连接关闭: {} (server={}, code={}, reason={})",
                    session.getSessionId(), serverName, code, reason);
        }
    }

    @Override
    public void onMessage(WebSocket conn, String message) {
        BridgeSession session = conn.getAttachment();
        if (session == null) {
            logger.warn("[WS] 收到未注册连接的消息，忽略");
            conn.close(1002, "UNREGISTERED");
            return;
        }

        session.updateLastSeen();

        try {
            // 解析 JSON
            JsonObject json = JsonParser.parseString(message).getAsJsonObject();

            // 检查协议版本
            if (!json.has("protocolVersion")) {
                sendError(session, "BAD_REQUEST", "Missing protocolVersion");
                return;
            }
            int protocolVersion = json.get("protocolVersion").getAsInt();
            if (protocolVersion != ProtocolMessage.PROTOCOL_VERSION) {
                logger.warn("[WS] 协议版本不匹配: 期望 {}, 收到 {}",
                        ProtocolMessage.PROTOCOL_VERSION, protocolVersion);
                session.close(1002, "PROTOCOL_MISMATCH");
                return;
            }

            // 检查消息类型
            if (!json.has("type")) {
                sendError(session, "BAD_REQUEST", "Missing type");
                return;
            }
            String type = json.get("type").getAsString();

            // 处理消息
            switch (type) {
                case "hello":
                    handleHello(session, message);
                    break;
                case "result":
                    handleResult(session, message);
                    break;
                case "exec_request":
                    handleExecRequest(session, message);
                    break;
                case "heartbeat":
                    // 心跳只需更新 lastSeen，已在上面完成
                    logger.trace("[WS] 收到心跳: {}", session.getServerName());
                    break;
                default:
                    if (!session.isReady()) {
                        sendError(session, "AUTH_REQUIRED", "Authentication required");
                        session.close(1002, "AUTH_REQUIRED");
                    } else {
                        logger.warn("[WS] 未知消息类型: {}", type);
                    }
                    break;
            }

        } catch (JsonSyntaxException e) {
            logger.warn("[WS] JSON 解析失败: {}", e.getMessage());
            sendError(session, "BAD_REQUEST", "Invalid JSON");
        } catch (Exception e) {
            logger.error("[WS] 处理消息时出错", e);
            sendError(session, "BAD_REQUEST", "Processing error");
        }
    }

    /**
     * 处理 hello 消息。
     *
     * @param session 会话
     * @param message 原始消息
     */
    private void handleHello(BridgeSession session, String message) {
        HelloMessage hello = GSON.fromJson(message, HelloMessage.class);

        // 验证必填字段
        if (hello.getToken() == null || hello.getServerName() == null) {
            sendHelloAck(session, false, "BAD_REQUEST", "Missing required fields");
            session.close(1002, "BAD_REQUEST");
            return;
        }

        // 验证 Token
        if (!config.getToken().equals(hello.getToken())) {
            logger.warn("[WS] Token 验证失败: {} 来自 {}",
                    session.getSessionId(), session.getRemoteAddress());
            sendHelloAck(session, false, "AUTH_FAILED", "Invalid token");
            session.close(1002, "AUTH_FAILED");
            return;
        }

        // 设置会话信息
        session.setBridgeVersion(hello.getBridgeVersion());

        // 标记为就绪
        registry.markReady(session, hello.getServerName());

        // 发送成功响应
        sendHelloAck(session, true, null, "READY");

        logger.info("[WS] 认证成功: server={}, version={}, address={}",
                hello.getServerName(), hello.getBridgeVersion(), session.getRemoteAddress());
    }

    /**
     * 处理 result 消息。
     *
     * @param session 会话
     * @param message 原始消息
     */
    private void handleResult(BridgeSession session, String message) {
        // 检查认证状态
        if (!session.isReady()) {
            sendError(session, "AUTH_REQUIRED", "Authentication required");
            session.close(1002, "AUTH_REQUIRED");
            return;
        }

        ResultMessage result = GSON.fromJson(message, ResultMessage.class);

        // 验证必填字段
        if (result.getRequestId() == null || result.getServerName() == null) {
            logger.warn("[WS] Result 消息缺少必填字段");
            return;
        }

        logger.debug("[WS] 收到执行结果: requestId={}, server={}, ok={}",
                result.getRequestId(), result.getServerName(), result.isOk());

        // 传递给聚合器
        aggregator.onResult(result);
    }

    /**
     * 处理 exec_request 消息（Bridge 发起的跨服执行请求）。
     *
     * @param session 会话
     * @param message 原始消息
     */
    private void handleExecRequest(BridgeSession session, String message) {
        // 检查认证状态
        if (!session.isReady()) {
            sendError(session, "AUTH_REQUIRED", "Authentication required");
            session.close(1002, "AUTH_REQUIRED");
            return;
        }

        if (targetResolver == null) {
            logger.error("[WS] exec_request 处理失败：targetResolver 未设置");
            sendExecResponseError(session, "INTERNAL_ERROR", "Server not ready", null);
            return;
        }

        ExecRequestMessage req = GSON.fromJson(message, ExecRequestMessage.class);

        // 验证必填字段
        if (req.getRequestId() == null || req.getTargetExpr() == null || req.getCommands() == null || req.getCommands().isEmpty()) {
            logger.warn("[WS] exec_request 消息缺少必填字段");
            sendExecResponseError(session, "BAD_REQUEST", "Missing required fields", req.getRequestId());
            return;
        }

        logger.info("[WS] 收到 exec_request: requestId={}, from={}, target={}, commands={}",
                req.getRequestId(), session.getServerName(), req.getTargetExpr(), req.getCommands().size());

        // 解析目标
        TargetResolver.ResolveResult resolveResult = targetResolver.resolve(req.getTargetExpr());
        if (!resolveResult.isSuccess()) {
            logger.warn("[WS] exec_request 目标解析失败: {}", resolveResult.getErrorKey());
            sendExecResponseError(session, "TARGET_ERROR", resolveResult.getErrorKey(), req.getRequestId());
            return;
        }

        List<String> targets = resolveResult.getTargets();
        if (targets.isEmpty()) {
            sendExecResponseError(session, "NO_TARGETS", "No available targets", req.getRequestId());
            return;
        }

        // 构造 ExecutionPlan（使用传入的 requestId）
        String issuerId = req.getIssuerId() != null ? req.getIssuerId() : "BRIDGE:" + session.getServerName();
        ExecutionPlan plan = new ExecutionPlanFromRequest(
                req.getRequestId(),
                issuerId,
                req.getTargetExpr(),
                targets,
                req.getCommands()
        );

        // 创建聚合状态
        long deadlineAt = System.currentTimeMillis() + config.getDispatchTimeoutMs();
        AggregationState state = new AggregationState(
                req.getRequestId(),
                issuerId,
                plan,
                deadlineAt
        );
        state.setSourceBridgeName(session.getServerName());

        // 注册到聚合器
        aggregator.register(state);

        // 分发到每个目标
        int sentCount = 0;
        for (String serverName : targets) {
            if (!registry.isReady(serverName)) {
                state.setResult(serverName, ResultItem.notConnected(serverName));
                logger.debug("[WS] exec_request 目标未连接: {}", serverName);
                continue;
            }

            ExecMessage exec = new ExecMessage(
                    req.getRequestId(),
                    serverName,
                    req.getCommands(),
                    config.getDispatchTimeoutMs(),
                    System.currentTimeMillis()
            );

            boolean sent = sendExec(serverName, exec);
            if (sent) {
                sentCount++;
            } else {
                state.setResult(serverName, ResultItem.notConnected(serverName));
            }
        }

        logger.info("[WS] exec_request 分发完成: requestId={}, sent={}/{}", req.getRequestId(), sentCount, targets.size());
    }

    /**
     * 发送 exec_response 错误响应。
     */
    private void sendExecResponseError(BridgeSession session, String errorCode, String errorMessage, String requestId) {
        ExecResponseMessage resp = new ExecResponseMessage(
                requestId != null ? requestId : "",
                false,
                errorCode,
                errorMessage,
                new ArrayList<>()
        );
        session.send(GSON.toJson(resp));
    }

    /**
     * 内部类：从 exec_request 构造的 ExecutionPlan（使用传入的 requestId）。
     */
    private static class ExecutionPlanFromRequest extends ExecutionPlan {
        private final String fixedPlanId;

        public ExecutionPlanFromRequest(String planId, String issuerId, String targetExpr,
                                         List<String> targets, List<String> commands) {
            super(issuerId, targetExpr, targets, commands, false, Mode.RAW_SEND, null);
            this.fixedPlanId = planId;
        }

        @Override
        public @NotNull String getPlanId() {
            return fixedPlanId;
        }
    }

    /**
     * 发送 HelloAck 响应。
     *
     * @param session   会话
     * @param ok        是否成功
     * @param errorCode 错误码
     * @param message   消息
     */
    private void sendHelloAck(BridgeSession session, boolean ok, String errorCode, String message) {
        HelloAckMessage ack;
        if (ok) {
            ack = HelloAckMessage.success();
        } else {
            ack = HelloAckMessage.failure(errorCode, message);
        }
        session.send(GSON.toJson(ack));
    }

    /**
     * 发送错误响应。
     *
     * @param session   会话
     * @param errorCode 错误码
     * @param message   消息
     */
    private void sendError(BridgeSession session, String errorCode, String message) {
        JsonObject json = new JsonObject();
        json.addProperty("type", "error");
        json.addProperty("protocolVersion", ProtocolMessage.PROTOCOL_VERSION);
        json.addProperty("errorCode", errorCode);
        json.addProperty("message", message);
        session.send(json.toString());
    }

    @Override
    public void onError(WebSocket conn, Exception ex) {
        if (conn != null) {
            BridgeSession session = conn.getAttachment();
            if (session != null) {
                logger.error("[WS] 连接错误: {} - {}", session.getSessionId(), ex.getMessage());
            } else {
                logger.error("[WS] 连接错误: {}", ex.getMessage());
            }
        } else {
            logger.error("[WS] 服务器错误: {}", ex.getMessage(), ex);
        }
    }

    @Override
    public void onStart() {
        logger.info("[WS] WebSocket 服务器已启动，监听 {}:{}",
                config.getListenHost(), config.getListenPort());
    }

    /**
     * 发送 Exec 消息到指定服务器。
     *
     * @param serverName 服务器名称
     * @param exec       Exec 消息
     * @return true 发送成功
     */
    public boolean sendExec(@NotNull String serverName, @NotNull ExecMessage exec) {
        BridgeSession session = registry.getByServerName(serverName);
        if (session == null || !session.isReady()) {
            logger.warn("[WS] 发送 Exec 失败: 服务器 {} 未连接", serverName);
            return false;
        }

        String json = GSON.toJson(exec);
        session.send(json);
        logger.debug("[WS] 发送 Exec: server={}, requestId={}, commands={}",
                serverName, exec.getRequestId(), exec.getCommands().size());
        return true;
    }

    /**
     * 停止服务器。
     *
     * @param timeout 超时时间（毫秒）
     * @throws InterruptedException 中断异常
     */
    public void shutdown(int timeout) throws InterruptedException {
        logger.info("[WS] 正在停止 WebSocket 服务器...");
        stop(timeout);
        logger.info("[WS] WebSocket 服务器已停止");
    }
}
