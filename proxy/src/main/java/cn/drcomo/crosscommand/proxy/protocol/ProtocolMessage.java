package cn.drcomo.crosscommand.proxy.protocol;

/**
 * WebSocket 协议消息基础接口。
 * <p>
 * 所有 Proxy ↔ Bridge 通信消息必须实现此接口，
 * 确保包含消息类型和协议版本字段。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public interface ProtocolMessage {

    /**
     * 当前协议版本号。
     * <p>
     * 协议版本用于确保 Proxy 与 Bridge 之间的兼容性。
     * 不匹配的版本将导致连接被拒绝。
     * </p>
     */
    int PROTOCOL_VERSION = 1;

    /**
     * 获取消息类型。
     *
     * @return 消息类型标识符（如 "hello", "exec", "result" 等）
     */
    String getType();

    /**
     * 获取协议版本。
     *
     * @return 协议版本号
     */
    int getProtocolVersion();
}
