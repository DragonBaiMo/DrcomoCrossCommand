package cn.drcomo.crosscommand.proxy.transport;

import org.java_websocket.WebSocket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Bridge 会话对象。
 * <p>
 * 表示一个已连接的 Bridge 端会话，包含连接状态、
 * 服务器名称、版本信息等。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class BridgeSession {

    /**
     * 会话状态枚举。
     */
    public enum State {
        /** 认证中 */
        AUTHENTICATING,
        /** 就绪 */
        READY,
        /** 已断开 */
        DISCONNECTED
    }

    private final String sessionId;
    private final WebSocket connection;
    private final String remoteAddress;
    private final long connectedAt;

    private volatile State state;
    private volatile String serverName;
    private volatile String bridgeVersion;
    private volatile long lastSeenAt;

    /**
     * 创建 Bridge 会话。
     *
     * @param sessionId     会话 ID
     * @param connection    WebSocket 连接
     * @param remoteAddress 远程地址
     */
    public BridgeSession(@NotNull String sessionId,
                         @NotNull WebSocket connection,
                         @NotNull String remoteAddress) {
        this.sessionId = sessionId;
        this.connection = connection;
        this.remoteAddress = remoteAddress;
        this.connectedAt = System.currentTimeMillis();
        this.lastSeenAt = this.connectedAt;
        this.state = State.AUTHENTICATING;
    }

    /**
     * 获取会话 ID。
     *
     * @return 会话 ID
     */
    @NotNull
    public String getSessionId() {
        return sessionId;
    }

    /**
     * 获取 WebSocket 连接。
     *
     * @return 连接对象
     */
    @NotNull
    public WebSocket getConnection() {
        return connection;
    }

    /**
     * 获取远程地址。
     *
     * @return 远程地址
     */
    @NotNull
    public String getRemoteAddress() {
        return remoteAddress;
    }

    /**
     * 获取连接时间。
     *
     * @return 连接时间戳（毫秒）
     */
    public long getConnectedAt() {
        return connectedAt;
    }

    /**
     * 获取会话状态。
     *
     * @return 状态
     */
    @NotNull
    public State getState() {
        return state;
    }

    /**
     * 设置会话状态。
     *
     * @param state 新状态
     */
    public void setState(@NotNull State state) {
        this.state = state;
    }

    /**
     * 获取服务器名称。
     *
     * @return 服务器名称
     */
    @Nullable
    public String getServerName() {
        return serverName;
    }

    /**
     * 设置服务器名称。
     *
     * @param serverName 服务器名称
     */
    public void setServerName(@NotNull String serverName) {
        this.serverName = serverName;
    }

    /**
     * 获取 Bridge 版本。
     *
     * @return 版本号
     */
    @Nullable
    public String getBridgeVersion() {
        return bridgeVersion;
    }

    /**
     * 设置 Bridge 版本。
     *
     * @param bridgeVersion 版本号
     */
    public void setBridgeVersion(@NotNull String bridgeVersion) {
        this.bridgeVersion = bridgeVersion;
    }

    /**
     * 获取最后活动时间。
     *
     * @return 时间戳（毫秒）
     */
    public long getLastSeenAt() {
        return lastSeenAt;
    }

    /**
     * 更新最后活动时间。
     */
    public void updateLastSeen() {
        this.lastSeenAt = System.currentTimeMillis();
    }

    /**
     * 检查是否已就绪。
     *
     * @return true 已就绪
     */
    public boolean isReady() {
        return state == State.READY;
    }

    /**
     * 检查连接是否打开。
     *
     * @return true 连接打开
     */
    public boolean isOpen() {
        return connection != null && connection.isOpen();
    }

    /**
     * 发送消息。
     *
     * @param message 消息内容
     */
    public void send(@NotNull String message) {
        if (isOpen()) {
            connection.send(message);
        }
    }

    /**
     * 关闭连接。
     */
    public void close() {
        if (connection != null && connection.isOpen()) {
            connection.close();
        }
        this.state = State.DISCONNECTED;
    }

    /**
     * 关闭连接并指定原因。
     *
     * @param code   关闭码
     * @param reason 关闭原因
     */
    public void close(int code, String reason) {
        if (connection != null && connection.isOpen()) {
            connection.close(code, reason);
        }
        this.state = State.DISCONNECTED;
    }

    @Override
    public String toString() {
        return "BridgeSession{" +
                "sessionId='" + sessionId + '\'' +
                ", serverName='" + serverName + '\'' +
                ", state=" + state +
                ", remoteAddress='" + remoteAddress + '\'' +
                ", bridgeVersion='" + bridgeVersion + '\'' +
                '}';
    }
}
