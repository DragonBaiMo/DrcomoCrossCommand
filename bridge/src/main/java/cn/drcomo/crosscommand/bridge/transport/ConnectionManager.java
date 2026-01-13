package cn.drcomo.crosscommand.bridge.transport;

import cn.drcomo.corelib.async.AsyncTaskManager;
import cn.drcomo.corelib.json.JsonUtil;
import cn.drcomo.corelib.util.DebugUtil;
import cn.drcomo.crosscommand.bridge.config.BridgeConfig;
import cn.drcomo.crosscommand.bridge.execute.CommandExecutor;
import cn.drcomo.crosscommand.bridge.protocol.ExecResponseMessage;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * 连接管理器
 * <p>
 * 负责管理 WebSocket 连接的生命周期，包括：
 * <ul>
 *   <li>初始连接建立</li>
 *   <li>断线自动重连</li>
 *   <li>连接状态追踪</li>
 *   <li>优雅关闭</li>
 * </ul>
 * </p>
 *
 * @author DrComo
 * @version 1.0.0
 */
public class ConnectionManager {

    private final BridgeConfig config;
    private final JsonUtil jsonUtil;
    private final DebugUtil logger;
    private final AsyncTaskManager asyncManager;
    private final CommandExecutor commandExecutor;
    private final String pluginVersion;

    private final AtomicReference<BridgeWebSocketClient> clientRef = new AtomicReference<>();
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean reconnecting = new AtomicBoolean(false);

    private volatile ScheduledFuture<?> reconnectTask;

    /** exec_response 回调 */
    private volatile Consumer<ExecResponseMessage> execResponseCallback;

    /**
     * 创建连接管理器
     *
     * @param config          配置管理器
     * @param jsonUtil        JSON 工具
     * @param logger          日志工具
     * @param asyncManager    异步任务管理器
     * @param commandExecutor 命令执行器
     * @param pluginVersion   插件版本号
     */
    public ConnectionManager(@NotNull BridgeConfig config,
                              @NotNull JsonUtil jsonUtil,
                              @NotNull DebugUtil logger,
                              @NotNull AsyncTaskManager asyncManager,
                              @NotNull CommandExecutor commandExecutor,
                              @NotNull String pluginVersion) {
        this.config = config;
        this.jsonUtil = jsonUtil;
        this.logger = logger;
        this.asyncManager = asyncManager;
        this.commandExecutor = commandExecutor;
        this.pluginVersion = pluginVersion;
    }

    /**
     * 启动连接管理器并建立初始连接
     */
    public void start() {
        if (running.getAndSet(true)) {
            logger.warn("连接管理器已在运行中");
            return;
        }

        logger.info("启动连接管理器，目标地址: " + config.getProxyUrl());
        connect();
    }

    /**
     * 停止连接管理器并关闭连接
     */
    public void stop() {
        if (!running.getAndSet(false)) {
            logger.debug("连接管理器已停止");
            return;
        }

        logger.info("正在停止连接管理器...");

        // 取消重连任务
        cancelReconnectTask();

        // 关闭当前连接
        BridgeWebSocketClient client = clientRef.getAndSet(null);
        if (client != null) {
            client.shutdown();
        }

        logger.info("连接管理器已停止");
    }

    /**
     * 建立 WebSocket 连接
     */
    private void connect() {
        if (!running.get()) {
            logger.debug("连接管理器已停止，跳过连接");
            return;
        }

        try {
            logger.info("正在连接到 Proxy: " + config.getProxyUrl());

            BridgeWebSocketClient client = new BridgeWebSocketClient(
                    config.getProxyUri(),
                    config,
                    jsonUtil,
                    logger,
                    commandExecutor,
                    this,
                    pluginVersion
            );

            // 设置 exec_response 回调
            if (execResponseCallback != null) {
                client.setExecResponseCallback(execResponseCallback);
            }

            client.setState(ConnectionState.CONNECTING);
            clientRef.set(client);

            // 异步连接，不阻塞主线程
            asyncManager.submitAsync(() -> {
                try {
                    client.connect();
                } catch (Exception e) {
                    logger.error("连接时发生异常", e);
                    onDisconnected();
                }
            });

        } catch (Exception e) {
            logger.error("创建 WebSocket 客户端时发生异常", e);
            scheduleReconnect();
        }
    }

    /**
     * 连接成功回调
     * <p>
     * 由 {@link BridgeWebSocketClient#handleHelloAck} 调用
     * </p>
     */
    public void onConnected() {
        reconnecting.set(false);
        cancelReconnectTask();
        logger.info("已成功连接到 Proxy，服务器名称: " + config.getServerName());
    }

    /**
     * 连接断开回调
     * <p>
     * 由 {@link BridgeWebSocketClient#onClose} 调用
     * </p>
     */
    public void onDisconnected() {
        if (!running.get()) {
            return;
        }

        clientRef.set(null);

        if (config.isAutoReconnect()) {
            scheduleReconnect();
        } else {
            logger.warn("自动重连已禁用，不会尝试重新连接");
        }
    }

    /**
     * 调度重连任务
     */
    private void scheduleReconnect() {
        if (!running.get()) {
            return;
        }

        if (reconnecting.getAndSet(true)) {
            logger.debug("重连任务已在等待中");
            return;
        }

        int interval = config.getReconnectIntervalSeconds();
        logger.info("将在 " + interval + " 秒后尝试重新连接...");

        reconnectTask = asyncManager.scheduleAsync(
                () -> {
                    reconnecting.set(false);
                    connect();
                },
                interval,
                TimeUnit.SECONDS
        );
    }

    /**
     * 取消重连任务
     */
    private void cancelReconnectTask() {
        ScheduledFuture<?> task = reconnectTask;
        if (task != null && !task.isDone()) {
            task.cancel(false);
            reconnectTask = null;
        }
        reconnecting.set(false);
    }

    /**
     * 获取当前连接状态
     *
     * @return 当前连接状态
     */
    public ConnectionState getState() {
        BridgeWebSocketClient client = clientRef.get();
        return client != null ? client.getState() : ConnectionState.DISCONNECTED;
    }

    /**
     * 判断是否已连接并就绪
     *
     * @return true 表示已连接并就绪
     */
    public boolean isReady() {
        return getState() == ConnectionState.READY;
    }

    /**
     * 获取当前 WebSocket 客户端
     *
     * @return 当前客户端，可能为 null
     */
    public BridgeWebSocketClient getClient() {
        return clientRef.get();
    }

    /**
     * 设置 exec_response 回调。
     *
     * @param callback 回调函数
     */
    public void setExecResponseCallback(Consumer<ExecResponseMessage> callback) {
        this.execResponseCallback = callback;
        // 如果已有客户端，也设置给它
        BridgeWebSocketClient client = clientRef.get();
        if (client != null) {
            client.setExecResponseCallback(callback);
        }
    }
}
