package cn.drcomo.crosscommand.bridge.transport;

/**
 * 连接状态枚举
 * <p>
 * 定义 Bridge 端与 Proxy 端 WebSocket 连接的生命周期状态。
 * </p>
 *
 * @author DrComo
 * @version 1.0.0
 */
public enum ConnectionState {

    /**
     * 未连接状态
     * <p>
     * 初始状态或连接断开后的状态。
     * 触发重连机制尝试恢复连接。
     * </p>
     */
    DISCONNECTED,

    /**
     * 正在连接状态
     * <p>
     * WebSocket 连接正在建立中，尚未完成握手。
     * </p>
     */
    CONNECTING,

    /**
     * 正在认证状态
     * <p>
     * WebSocket 连接已建立，但尚未完成 hello 认证握手。
     * 此状态下仅允许发送 hello 消息。
     * </p>
     */
    AUTHENTICATING,

    /**
     * 就绪状态
     * <p>
     * 认证成功，连接已就绪，可以接收和处理 exec 请求。
     * </p>
     */
    READY,

    /**
     * 正在关闭状态
     * <p>
     * 连接正在主动关闭过程中。
     * </p>
     */
    CLOSING
}
