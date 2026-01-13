package cn.drcomo.crosscommand.proxy.protocol;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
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

    public ExecResponseMessage(@NotNull String requestId,
                               boolean ok,
                               String errorCode,
                               String errorMessage,
                               @NotNull List<ResultItem> results) {
        this.requestId = requestId;
        this.ok = ok;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.results = new ArrayList<>(results);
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

        public ResultItem(String serverName, boolean ok, String errorCode, String errorMessage, List<String> outputTail, long finishedAt) {
            this.serverName = serverName;
            this.ok = ok;
            this.errorCode = errorCode;
            this.errorMessage = errorMessage;
            this.outputTail = outputTail;
            this.finishedAt = finishedAt;
        }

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
