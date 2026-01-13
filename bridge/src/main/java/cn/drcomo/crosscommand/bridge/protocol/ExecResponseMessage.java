package cn.drcomo.crosscommand.bridge.protocol;

import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * exec_response 消息 (Proxy → Bridge)
 * <p>
 * Proxy 聚合跨服执行结果后回传给发起请求的 Bridge。
 * </p>
 */
public class ExecResponseMessage implements ProtocolMessage {

    private final String type = "exec_response";
    private final int protocolVersion = PROTOCOL_VERSION;

    private String requestId;
    private boolean ok;
    private String errorCode;
    private String errorMessage;
    private List<ResultItem> results;

    public ExecResponseMessage() {
    }

    @Override
    public @NotNull String getType() {
        return type;
    }

    @Override
    public int getProtocolVersion() {
        return protocolVersion;
    }

    public String getRequestId() {
        return requestId;
    }

    public boolean isOk() {
        return ok;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public List<ResultItem> getResults() {
        return results;
    }

    /**
     * 单个目标的执行结果。
     */
    public static class ResultItem {
        private String serverName;
        private boolean ok;
        private String errorCode;
        private String errorMessage;
        private List<String> outputTail;
        private long finishedAt;

        public ResultItem() {}

        public String getServerName() {
            return serverName;
        }

        public boolean isOk() {
            return ok;
        }

        public String getErrorCode() {
            return errorCode;
        }

        public String getErrorMessage() {
            return errorMessage;
        }

        public List<String> getOutputTail() {
            return outputTail;
        }

        public long getFinishedAt() {
            return finishedAt;
        }
    }
}
