package cn.drcomo.crosscommand.proxy.protocol;

import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * exec_request 消息 (Bridge → Proxy)
 * <p>
 * Bridge 侧发起的跨服执行请求，Proxy 负责解析目标并分发到对应子服。
 * </p>
 */
public class ExecRequestMessage implements ProtocolMessage {

    private final String type = "exec_request";
    private final int protocolVersion = PROTOCOL_VERSION;

    private String requestId;
    private String issuerId;
    private String issuerName;
    private String targetExpr;
    private List<String> commands;

    // for Gson
    public ExecRequestMessage() {
    }

    public ExecRequestMessage(@NotNull String requestId,
                              @NotNull String issuerId,
                              @NotNull String issuerName,
                              @NotNull String targetExpr,
                              @NotNull List<String> commands) {
        this.requestId = requestId;
        this.issuerId = issuerId;
        this.issuerName = issuerName;
        this.targetExpr = targetExpr;
        this.commands = commands;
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

    public String getIssuerId() {
        return issuerId;
    }

    public String getIssuerName() {
        return issuerName;
    }

    public String getTargetExpr() {
        return targetExpr;
    }

    public List<String> getCommands() {
        return commands;
    }
}
