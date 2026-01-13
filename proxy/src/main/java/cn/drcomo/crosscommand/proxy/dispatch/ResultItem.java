package cn.drcomo.crosscommand.proxy.dispatch;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 单服执行结果项。
 * <p>
 * 表示单个目标服务器的执行结果。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class ResultItem {

    /**
     * 结果状态枚举。
     */
    public enum Status {
        /** 成功 */
        SUCCESS,
        /** 失败 */
        FAILED,
        /** 未连接 */
        NOT_CONNECTED,
        /** 超时 */
        TIMEOUT
    }

    private final String serverName;
    private final Status status;
    private final String errorCode;
    private final String errorMessage;
    private final List<String> outputTail;
    private final long finishedAt;

    /**
     * 创建结果项。
     *
     * @param serverName   服务器名称
     * @param status       状态
     * @param errorCode    错误码
     * @param errorMessage 错误信息
     * @param outputTail   输出尾部
     * @param finishedAt   完成时间
     */
    public ResultItem(@NotNull String serverName,
                      @NotNull Status status,
                      @Nullable String errorCode,
                      @Nullable String errorMessage,
                      @Nullable List<String> outputTail,
                      long finishedAt) {
        this.serverName = serverName;
        this.status = status;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.outputTail = outputTail;
        this.finishedAt = finishedAt;
    }

    /**
     * 创建成功结果。
     *
     * @param serverName 服务器名称
     * @param outputTail 输出尾部
     * @return 成功结果
     */
    public static ResultItem success(@NotNull String serverName, @Nullable List<String> outputTail) {
        return new ResultItem(serverName, Status.SUCCESS, "OK", null, outputTail, System.currentTimeMillis());
    }

    /**
     * 创建失败结果。
     *
     * @param serverName   服务器名称
     * @param errorCode    错误码
     * @param errorMessage 错误信息
     * @param outputTail   输出尾部
     * @return 失败结果
     */
    public static ResultItem failed(@NotNull String serverName,
                                    @NotNull String errorCode,
                                    @Nullable String errorMessage,
                                    @Nullable List<String> outputTail) {
        return new ResultItem(serverName, Status.FAILED, errorCode, errorMessage, outputTail, System.currentTimeMillis());
    }

    /**
     * 创建未连接结果。
     *
     * @param serverName 服务器名称
     * @return 未连接结果
     */
    public static ResultItem notConnected(@NotNull String serverName) {
        return new ResultItem(serverName, Status.NOT_CONNECTED, "NOT_CONNECTED", "Server not connected", null, System.currentTimeMillis());
    }

    /**
     * 创建超时结果。
     *
     * @param serverName 服务器名称
     * @return 超时结果
     */
    public static ResultItem timeout(@NotNull String serverName) {
        return new ResultItem(serverName, Status.TIMEOUT, "TIMEOUT", "Response timeout", null, System.currentTimeMillis());
    }

    /**
     * 获取服务器名称。
     *
     * @return 服务器名称
     */
    @NotNull
    public String getServerName() {
        return serverName;
    }

    /**
     * 获取状态。
     *
     * @return 状态
     */
    @NotNull
    public Status getStatus() {
        return status;
    }

    /**
     * 是否成功。
     *
     * @return true 成功
     */
    public boolean isSuccess() {
        return status == Status.SUCCESS;
    }

    /**
     * 获取错误码。
     *
     * @return 错误码
     */
    @Nullable
    public String getErrorCode() {
        return errorCode;
    }

    /**
     * 获取错误信息。
     *
     * @return 错误信息
     */
    @Nullable
    public String getErrorMessage() {
        return errorMessage;
    }

    /**
     * 获取输出尾部。
     *
     * @return 输出尾部
     */
    @Nullable
    public List<String> getOutputTail() {
        return outputTail;
    }

    /**
     * 获取完成时间。
     *
     * @return 完成时间戳
     */
    public long getFinishedAt() {
        return finishedAt;
    }

    @Override
    public String toString() {
        return "ResultItem{" +
                "serverName='" + serverName + '\'' +
                ", status=" + status +
                ", errorCode='" + errorCode + '\'' +
                '}';
    }
}
