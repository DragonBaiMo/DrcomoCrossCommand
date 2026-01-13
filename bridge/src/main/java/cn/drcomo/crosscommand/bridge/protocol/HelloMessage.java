package cn.drcomo.crosscommand.bridge.protocol;

import org.jetbrains.annotations.NotNull;

/**
 * Hello 消息 (Bridge → Proxy)
 * <p>
 * Bridge 连接 Proxy 后发送的第一条消息，用于认证和注册。
 * Proxy 收到后验证 token，成功则将会话标记为 READY。
 * </p>
 *
 * @author DrComo
 * @version 1.0.0
 */
public class HelloMessage implements ProtocolMessage {

    private final String type = "hello";
    private final int protocolVersion = PROTOCOL_VERSION;
    private String token;
    private String serverName;
    private String bridgeVersion;

    /**
     * 默认构造函数（用于 JSON 反序列化）
     */
    public HelloMessage() {
    }

    /**
     * 创建 Hello 消息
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
    public String getType() {
        return type;
    }

    @Override
    public int getProtocolVersion() {
        return protocolVersion;
    }

    /**
     * 获取认证口令
     *
     * @return 认证口令
     */
    public String getToken() {
        return token;
    }

    /**
     * 获取子服名称
     *
     * @return 子服名称
     */
    public String getServerName() {
        return serverName;
    }

    /**
     * 获取 Bridge 插件版本
     *
     * @return Bridge 插件版本
     */
    public String getBridgeVersion() {
        return bridgeVersion;
    }
}
