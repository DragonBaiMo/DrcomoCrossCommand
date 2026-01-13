package cn.drcomo.crosscommand.proxy.protocol;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * HelloAck 消息 (Proxy → Bridge)。
 * <p>
 * Proxy 对 Hello 消息的认证响应。
 * 成功时 ok=true, message="READY"；
 * 失败时 ok=false, errorCode 指示失败原因。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class HelloAckMessage implements ProtocolMessage {

    private final String type = "hello_ack";
    private final int protocolVersion = PROTOCOL_VERSION;
    private boolean ok;
    private String message;
    private String errorCode;

    /**
     * 默认构造器（用于 Gson 序列化）。
     */
    public HelloAckMessage() {
    }

    /**
     * 创建成功的 HelloAck 消息。
     *
     * @return 成功响应
     */
    public static HelloAckMessage success() {
        HelloAckMessage msg = new HelloAckMessage();
        msg.ok = true;
        msg.message = "READY";
        msg.errorCode = null;
        return msg;
    }

    /**
     * 创建失败的 HelloAck 消息。
     *
     * @param errorCode 错误码
     * @param message   错误描述
     * @return 失败响应
     */
    public static HelloAckMessage failure(@NotNull String errorCode, @NotNull String message) {
        HelloAckMessage msg = new HelloAckMessage();
        msg.ok = false;
        msg.message = message;
        msg.errorCode = errorCode;
        return msg;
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
     * 认证是否成功。
     *
     * @return true 表示成功
     */
    public boolean isOk() {
        return ok;
    }

    /**
     * 获取状态消息。
     *
     * @return 消息内容
     */
    public String getMessage() {
        return message;
    }

    /**
     * 获取错误码（仅失败时有值）。
     *
     * @return 错误码或 null
     */
    @Nullable
    public String getErrorCode() {
        return errorCode;
    }

    @Override
    public String toString() {
        return "HelloAckMessage{" +
                "type='" + type + '\'' +
                ", protocolVersion=" + protocolVersion +
                ", ok=" + ok +
                ", message='" + message + '\'' +
                ", errorCode='" + errorCode + '\'' +
                '}';
    }
}
