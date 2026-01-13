package cn.drcomo.crosscommand.bridge.protocol;

import org.jetbrains.annotations.Nullable;

/**
 * HelloAck 消息 (Proxy → Bridge)
 * <p>
 * Proxy 对 Hello 消息的响应。
 * 认证成功时 ok=true，message="READY"；
 * 认证失败时 ok=false，errorCode 包含错误码。
 * </p>
 *
 * @author DrComo
 * @version 1.0.0
 */
public class HelloAckMessage implements ProtocolMessage {

    private String type;
    private int protocolVersion;
    private boolean ok;
    private String message;
    private String errorCode;

    /**
     * 默认构造函数（用于 JSON 反序列化）
     */
    public HelloAckMessage() {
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
     * 判断认证是否成功
     *
     * @return true 表示认证成功
     */
    public boolean isOk() {
        return ok;
    }

    /**
     * 获取状态消息
     *
     * @return 状态消息（成功时为 "READY"）
     */
    public String getMessage() {
        return message;
    }

    /**
     * 获取错误码（仅在失败时有值）
     *
     * @return 错误码，成功时为 null
     */
    @Nullable
    public String getErrorCode() {
        return errorCode;
    }
}
