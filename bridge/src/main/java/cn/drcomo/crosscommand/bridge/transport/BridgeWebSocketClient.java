package cn.drcomo.crosscommand.bridge.transport;

import cn.drcomo.corelib.json.JsonUtil;
import cn.drcomo.corelib.util.DebugUtil;
import cn.drcomo.crosscommand.bridge.config.BridgeConfig;
import cn.drcomo.crosscommand.bridge.execute.CommandExecutor;
import cn.drcomo.crosscommand.bridge.protocol.*;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.jetbrains.annotations.NotNull;

import java.net.URI;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Bridge 端 WebSocket 客户端
 * <p>
 * 负责与 Proxy 端建立 WebSocket 连接、处理认证握手、
 * 接收执行请求并转发给 CommandExecutor 处理。
 * </p>
 *
 * @author DrComo
 * @version 1.0.0
 */
public class BridgeWebSocketClient extends WebSocketClient {

    private final BridgeConfig config;
    private final JsonUtil jsonUtil;
    private final DebugUtil logger;
    private final CommandExecutor commandExecutor;
    private final ConnectionManager connectionManager;
    private final String pluginVersion;

    private volatile ConnectionState state = ConnectionState.DISCONNECTED;

    /** exec_response 回调 */
    private volatile Consumer<ExecResponseMessage> execResponseCallback;

    /**
     * 创建 WebSocket 客户端
     *
     * @param serverUri         Proxy 端 WebSocket URI
     * @param config            配置管理器
     * @param jsonUtil          JSON 工具
     * @param logger            日志工具
     * @param commandExecutor   命令执行器
     * @param connectionManager 连接管理器
     * @param pluginVersion     插件版本号
     */
    public BridgeWebSocketClient(@NotNull URI serverUri,
                                  @NotNull BridgeConfig config,
                                  @NotNull JsonUtil jsonUtil,
                                  @NotNull DebugUtil logger,
                                  @NotNull CommandExecutor commandExecutor,
                                  @NotNull ConnectionManager connectionManager,
                                  @NotNull String pluginVersion) {
        super(serverUri);
        this.config = config;
        this.jsonUtil = jsonUtil;
        this.logger = logger;
        this.commandExecutor = commandExecutor;
        this.connectionManager = connectionManager;
        this.pluginVersion = pluginVersion;
    }

    /**
     * 获取当前连接状态
     *
     * @return 连接状态
     */
    public ConnectionState getState() {
        return state;
    }

    /**
     * 设置连接状态
     *
     * @param state 新状态
     */
    public void setState(ConnectionState state) {
        this.state = state;
    }

    @Override
    public void onOpen(ServerHandshake handshakedata) {
        logger.info("WebSocket 连接已建立，正在发送认证请求...");
        state = ConnectionState.AUTHENTICATING;

        // 发送 hello 消息进行认证
        HelloMessage hello = new HelloMessage(
                config.getToken(),
                config.getServerName(),
                pluginVersion
        );

        String json = jsonUtil.toJson(hello);
        logger.debug("发送 hello 消息: " + json);
        send(json);
    }

    @Override
    public void onMessage(String message) {
        logger.debug("收到消息: " + message);

        try {
            // 先解析消息类型
            @SuppressWarnings("unchecked")
            Map<String, Object> baseMessage = jsonUtil.fromJson(message, Map.class);

            if (baseMessage == null) {
                logger.warn("收到无效的 JSON 消息");
                return;
            }

            String type = (String) baseMessage.get("type");
            Number protocolVersionNum = (Number) baseMessage.get("protocolVersion");

            if (type == null) {
                logger.warn("消息缺少 type 字段");
                return;
            }

            // 验证协议版本
            if (protocolVersionNum == null) {
                logger.error("消息缺少 protocolVersion 字段");
                return;
            }

            int protocolVersion = protocolVersionNum.intValue();
            if (protocolVersion != ProtocolMessage.PROTOCOL_VERSION) {
                logger.error("协议版本不匹配: 期望 " + ProtocolMessage.PROTOCOL_VERSION
                        + ", 收到 " + protocolVersion);
                close();
                return;
            }

            // 根据消息类型分发处理
            switch (type) {
                case "hello_ack":
                    handleHelloAck(message);
                    break;
                case "exec":
                    handleExec(message);
                    break;
                case "exec_response":
                    handleExecResponse(message);
                    break;
                default:
                    logger.warn("收到未知消息类型: " + type);
            }

        } catch (Exception e) {
            logger.error("处理消息时发生异常", e);
        }
    }

    /**
     * 处理 hello_ack 认证响应
     *
     * @param message JSON 消息
     */
    private void handleHelloAck(String message) {
        HelloAckMessage ack = jsonUtil.fromJson(message, HelloAckMessage.class);

        if (ack == null) {
            logger.error("无法解析 hello_ack 消息");
            close();
            return;
        }

        if (ack.isOk()) {
            state = ConnectionState.READY;
            logger.info("认证成功，连接已就绪");
            connectionManager.onConnected();
        } else {
            String errorCode = ack.getErrorCode();
            String errorMsg = ack.getMessage();
            logger.error("认证失败: [" + errorCode + "] " + errorMsg);
            state = ConnectionState.DISCONNECTED;
            close();
        }
    }

    /**
     * 处理 exec 执行请求
     *
     * @param message JSON 消息
     */
    private void handleExec(String message) {
        // 必须在 READY 状态才能处理 exec 请求
        if (state != ConnectionState.READY) {
            logger.warn("收到 exec 请求但当前状态不是 READY: " + state);
            return;
        }

        ExecMessage exec = jsonUtil.fromJson(message, ExecMessage.class);

        if (exec == null) {
            logger.error("无法解析 exec 消息");
            return;
        }

        logger.info("收到执行请求: requestId=" + exec.getRequestId()
                + ", commands=" + exec.getCommands().size() + " 条");

        // 交给命令执行器处理
        commandExecutor.execute(exec, this::sendResult);
    }

    /**
     * 处理 exec_response 响应
     *
     * @param message JSON 消息
     */
    private void handleExecResponse(String message) {
        ExecResponseMessage response = jsonUtil.fromJson(message, ExecResponseMessage.class);

        if (response == null) {
            logger.error("无法解析 exec_response 消息");
            return;
        }

        logger.info("收到 exec_response: requestId=" + response.getRequestId()
                + ", ok=" + response.isOk());

        // 调用回调
        Consumer<ExecResponseMessage> callback = execResponseCallback;
        if (callback != null) {
            callback.accept(response);
        }
    }

    /**
     * 设置 exec_response 回调。
     *
     * @param callback 回调函数
     */
    public void setExecResponseCallback(Consumer<ExecResponseMessage> callback) {
        this.execResponseCallback = callback;
    }

    /**
     * 发送 exec_request 请求。
     *
     * @param request 请求消息
     */
    public void sendExecRequest(ExecRequestMessage request) {
        if (!isOpen()) {
            logger.warn("无法发送 exec_request，连接已关闭");
            return;
        }

        String json = jsonUtil.toJson(request);
        logger.debug("发送 exec_request: " + json);
        send(json);
    }

    /**
     * 发送执行结果
     *
     * @param result 结果消息
     */
    public void sendResult(ResultMessage result) {
        if (!isOpen()) {
            logger.warn("无法发送结果，连接已关闭: requestId=" + result.getRequestId());
            return;
        }

        String json = jsonUtil.toJson(result);
        logger.debug("发送结果: " + json);
        send(json);
    }

    @Override
    public void onClose(int code, String reason, boolean remote) {
        String source = remote ? "远程" : "本地";
        logger.info("WebSocket 连接关闭 (" + source + "): code=" + code + ", reason=" + reason);

        ConnectionState previousState = state;
        state = ConnectionState.DISCONNECTED;

        // SERVER_NAME_CONFLICT 表示同名服务器已存在，不应触发重连（否则会死循环）
        if ("SERVER_NAME_CONFLICT".equals(reason)) {
            logger.error("检测到服务器名称冲突！可能存在多个使用相同 server-name 的实例，请检查配置。");
            return;
        }

        // 通知连接管理器触发重连
        if (previousState != ConnectionState.CLOSING) {
            connectionManager.onDisconnected();
        }
    }

    @Override
    public void onError(Exception ex) {
        logger.error("WebSocket 发生错误", ex);
    }

    /**
     * 主动关闭连接（不触发重连）
     */
    public void shutdown() {
        state = ConnectionState.CLOSING;
        close();
    }
}
