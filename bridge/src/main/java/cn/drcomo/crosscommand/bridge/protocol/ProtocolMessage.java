package cn.drcomo.crosscommand.bridge.protocol;

/**
 * 协议消息基础接口
 * <p>
 * 所有 WebSocket 通信消息都必须实现此接口，
 * 提供统一的消息类型和协议版本访问方式。
 * </p>
 *
 * @author DrComo
 * @version 1.0.0
 */
public interface ProtocolMessage {

    /**
     * 当前协议版本号
     */
    int PROTOCOL_VERSION = 1;

    /**
     * 获取消息类型
     *
     * @return 消息类型字符串（如 "hello", "exec", "result" 等）
     */
    String getType();

    /**
     * 获取协议版本号
     *
     * @return 协议版本号
     */
    int getProtocolVersion();
}
