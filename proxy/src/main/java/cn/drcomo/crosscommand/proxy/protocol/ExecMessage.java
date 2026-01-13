package cn.drcomo.crosscommand.proxy.protocol;

import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Exec 消息 (Proxy → Bridge)。
 * <p>
 * Proxy 向 Bridge 发送的命令执行请求。
 * 包含请求 ID、目标服务器、待执行命令列表和超时时间。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class ExecMessage implements ProtocolMessage {

    private final String type = "exec";
    private final int protocolVersion = PROTOCOL_VERSION;
    private String requestId;
    private String serverName;
    private List<String> commands;
    private int timeoutMs;
    private long issuedAt;

    /**
     * 默认构造器（用于 Gson 序列化）。
     */
    public ExecMessage() {
    }

    /**
     * 创建 Exec 消息。
     *
     * @param requestId  请求唯一标识
     * @param serverName 目标服务器名称
     * @param commands   待执行命令列表
     * @param timeoutMs  超时时间（毫秒）
     * @param issuedAt   请求发起时间戳
     */
    public ExecMessage(@NotNull String requestId,
                       @NotNull String serverName,
                       @NotNull List<String> commands,
                       int timeoutMs,
                       long issuedAt) {
        this.requestId = requestId;
        this.serverName = serverName;
        this.commands = commands;
        this.timeoutMs = timeoutMs;
        this.issuedAt = issuedAt;
    }

    @Override
    public @NotNull String getType() {
        return type;
    }

    @Override
    public int getProtocolVersion() {
        return protocolVersion;
    }

    /**
     * 获取请求 ID。
     *
     * @return 请求唯一标识
     */
    public String getRequestId() {
        return requestId;
    }

    /**
     * 获取目标服务器名称。
     *
     * @return 服务器名称
     */
    public String getServerName() {
        return serverName;
    }

    /**
     * 获取待执行命令列表。
     *
     * @return 命令列表
     */
    public List<String> getCommands() {
        return commands;
    }

    /**
     * 获取超时时间。
     *
     * @return 超时时间（毫秒）
     */
    public int getTimeoutMs() {
        return timeoutMs;
    }

    /**
     * 获取请求发起时间戳。
     *
     * @return 时间戳（毫秒）
     */
    public long getIssuedAt() {
        return issuedAt;
    }

    @Override
    public String toString() {
        return "ExecMessage{" +
                "type='" + type + '\'' +
                ", protocolVersion=" + protocolVersion +
                ", requestId='" + requestId + '\'' +
                ", serverName='" + serverName + '\'' +
                ", commands=" + commands +
                ", timeoutMs=" + timeoutMs +
                ", issuedAt=" + issuedAt +
                '}';
    }
}
