package cn.drcomo.crosscommand.proxy.protocol;

import org.jetbrains.annotations.NotNull;

/**
 * Hello 消息 (Bridge → Proxy)。
 * <p>
 * Bridge 连接后发送的第一条消息，用于认证和注册。
 * 包含共享 Token、服务器名称和 Bridge 版本信息。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class HelloMessage implements ProtocolMessage {

    private final String type = "hello";
    private final int protocolVersion = PROTOCOL_VERSION;
    private String token;
    private String serverName;
    private String bridgeVersion;

    /**
     * 默认构造器（用于 Gson 反序列化）。
     */
    public HelloMessage() {
    }

    /**
     * 创建 Hello 消息。
     *
     * @param token         共享认证口令
     * @param serverName    子服名称
     * @param bridgeVersion Bridge 插件版本
     */
    public HelloMessage(@NotNull String token, @NotNull String serverName, @NotNull String bridgeVersion) {
        this.token = token;
        this.serverName = serverName;
        this.bridgeVersion = bridgeVersion;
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
     * 获取认证口令。
     *
     * @return Token
     */
    public String getToken() {
        return token;
    }

    /**
     * 获取子服名称。
     *
     * @return 服务器名称
     */
    public String getServerName() {
        return serverName;
    }

    /**
     * 获取 Bridge 插件版本。
     *
     * @return 版本号
     */
    public String getBridgeVersion() {
        return bridgeVersion;
    }

    @Override
    public String toString() {
        return "HelloMessage{" +
                "type='" + type + '\'' +
                ", protocolVersion=" + protocolVersion +
                ", serverName='" + serverName + '\'' +
                ", bridgeVersion='" + bridgeVersion + '\'' +
                '}';
    }
}
