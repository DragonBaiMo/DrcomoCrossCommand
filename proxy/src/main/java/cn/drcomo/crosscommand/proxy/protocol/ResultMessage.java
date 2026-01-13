package cn.drcomo.crosscommand.proxy.protocol;

import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Result 消息 (Bridge → Proxy)。
 * <p>
 * Bridge 对 Exec 请求的执行结果响应。
 * 包含执行状态、错误码、错误信息和输出尾部。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class ResultMessage implements ProtocolMessage {

    private final String type = "result";
    private final int protocolVersion = PROTOCOL_VERSION;
    private String requestId;
    private String serverName;
    private boolean ok;
    private String errorCode;
    private String errorMessage;
    private List<String> outputTail;
    private long finishedAt;

    /**
     * 默认构造器（用于 Gson 反序列化）。
     */
    public ResultMessage() {
    }

    /**
     * 创建成功的 Result 消息。
     *
     * @param requestId  请求 ID
     * @param serverName 服务器名称
     * @param outputTail 输出尾部
     * @return 成功响应
     */
    public static ResultMessage success(@NotNull String requestId,
                                        @NotNull String serverName,
                                        @NotNull List<String> outputTail) {
        ResultMessage msg = new ResultMessage();
        msg.requestId = requestId;
        msg.serverName = serverName;
        msg.ok = true;
        msg.errorCode = "OK";
        msg.errorMessage = "";
        msg.outputTail = outputTail;
        msg.finishedAt = System.currentTimeMillis();
        return msg;
    }

    /**
     * 创建失败的 Result 消息。
     *
     * @param requestId    请求 ID
     * @param serverName   服务器名称
     * @param errorCode    错误码
     * @param errorMessage 错误描述
     * @param outputTail   输出尾部
     * @return 失败响应
     */
    public static ResultMessage failure(@NotNull String requestId,
                                        @NotNull String serverName,
                                        @NotNull String errorCode,
                                        @NotNull String errorMessage,
                                        @NotNull List<String> outputTail) {
        ResultMessage msg = new ResultMessage();
        msg.requestId = requestId;
        msg.serverName = serverName;
        msg.ok = false;
        msg.errorCode = errorCode;
        msg.errorMessage = errorMessage;
        msg.outputTail = outputTail;
        msg.finishedAt = System.currentTimeMillis();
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
     * 获取请求 ID。
     *
     * @return 请求唯一标识
     */
    public String getRequestId() {
        return requestId;
    }

    /**
     * 获取服务器名称。
     *
     * @return 服务器名称
     */
    public String getServerName() {
        return serverName;
    }

    /**
     * 执行是否成功。
     *
     * @return true 表示成功
     */
    public boolean isOk() {
        return ok;
    }

    /**
     * 获取错误码。
     *
     * @return 错误码
     */
    public String getErrorCode() {
        return errorCode;
    }

    /**
     * 获取错误描述。
     *
     * @return 错误描述
     */
    public String getErrorMessage() {
        return errorMessage;
    }

    /**
     * 获取输出尾部行。
     *
     * @return 输出行列表
     */
    public List<String> getOutputTail() {
        return outputTail;
    }

    /**
     * 获取执行完成时间戳。
     *
     * @return 时间戳（毫秒）
     */
    public long getFinishedAt() {
        return finishedAt;
    }

    @Override
    public String toString() {
        return "ResultMessage{" +
                "type='" + type + '\'' +
                ", protocolVersion=" + protocolVersion +
                ", requestId='" + requestId + '\'' +
                ", serverName='" + serverName + '\'' +
                ", ok=" + ok +
                ", errorCode='" + errorCode + '\'' +
                ", errorMessage='" + errorMessage + '\'' +
                ", outputTail=" + outputTail +
                ", finishedAt=" + finishedAt +
                '}';
    }
}
