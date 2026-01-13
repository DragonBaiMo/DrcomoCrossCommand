package cn.drcomo.crosscommand.bridge.protocol;

import java.util.List;

/**
 * Exec 消息 (Proxy → Bridge)
 * <p>
 * Proxy 向 Bridge 发送的执行命令请求。
 * Bridge 收到后需要在 Bukkit 主线程执行命令列表。
 * </p>
 *
 * @author DrComo
 * @version 1.0.0
 */
public class ExecMessage implements ProtocolMessage {

    private String type;
    private int protocolVersion;
    private String requestId;
    private String serverName;
    private List<String> commands;
    private int timeoutMs;
    private long issuedAt;

    /**
     * 默认构造函数（用于 JSON 反序列化）
     */
    public ExecMessage() {
    }

    @Override
    public String getType() {
        return type;
    }

    @Override
    public int getProtocolVersion() {
        return protocolVersion;
    }

    /**
     * 获取请求唯一标识符
     *
     * @return 请求 ID
     */
    public String getRequestId() {
        return requestId;
    }

    /**
     * 获取目标服务器名称
     *
     * @return 服务器名称
     */
    public String getServerName() {
        return serverName;
    }

    /**
     * 获取待执行的命令列表
     *
     * @return 命令列表
     */
    public List<String> getCommands() {
        return commands;
    }

    /**
     * 获取超时时间（毫秒）
     *
     * @return 超时时间
     */
    public int getTimeoutMs() {
        return timeoutMs;
    }

    /**
     * 获取请求发起时间戳（毫秒）
     *
     * @return 请求发起时间戳
     */
    public long getIssuedAt() {
        return issuedAt;
    }
}
