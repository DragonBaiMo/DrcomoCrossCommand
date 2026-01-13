package cn.drcomo.crosscommand.proxy.format;

import cn.drcomo.crosscommand.proxy.config.ProxyConfig;
import cn.drcomo.crosscommand.proxy.dispatch.AggregationState;
import cn.drcomo.crosscommand.proxy.dispatch.ResultItem;
import cn.drcomo.crosscommand.proxy.lang.LangManager;
import com.velocitypowered.api.command.CommandSource;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

/**
 * 结果格式化器。
 * <p>
 * 负责将聚合状态格式化为用户可读的消息并发送。
 * 支持 summary 和 verbose 两种详细级别。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class ResultFormatter {

    private final ProxyConfig config;
    private final LangManager lang;

    /**
     * 创建结果格式化器。
     *
     * @param config 配置管理器
     * @param lang   语言管理器
     */
    public ResultFormatter(@NotNull ProxyConfig config, @NotNull LangManager lang) {
        this.config = config;
        this.lang = lang;
    }

    /**
     * 发送执行结果到命令源。
     *
     * @param source 命令源
     * @param state  聚合状态
     */
    public void sendResult(@NotNull CommandSource source, @NotNull AggregationState state) {
        // 发送汇总行
        Component summary = lang.getWithPrefix("result.summary",
                "id", state.getRequestId(),
                "success", state.countSuccess(),
                "failed", state.countFailed(),
                "disconnected", state.countNotConnected(),
                "timeout", state.countTimeout()
        );
        source.sendMessage(summary);

        // 详细模式下显示每个服务器的结果
        if (config.isVerboseMode()) {
            sendVerboseResult(source, state);
        } else {
            // summary 模式下只显示失败的服务器
            sendFailedServers(source, state);
        }
    }

    /**
     * 发送详细结果。
     *
     * @param source 命令源
     * @param state  聚合状态
     */
    private void sendVerboseResult(@NotNull CommandSource source, @NotNull AggregationState state) {
        for (Map.Entry<String, ResultItem> entry : state.getResults().entrySet()) {
            ResultItem item = entry.getValue();
            Component line = formatResultLine(item);
            source.sendMessage(line);
        }
    }

    /**
     * 发送失败服务器信息。
     *
     * @param source 命令源
     * @param state  聚合状态
     */
    private void sendFailedServers(@NotNull CommandSource source, @NotNull AggregationState state) {
        for (Map.Entry<String, ResultItem> entry : state.getResults().entrySet()) {
            ResultItem item = entry.getValue();
            if (!item.isSuccess()) {
                Component line = formatResultLine(item);
                source.sendMessage(line);
            }
        }
    }

    /**
     * 格式化单个结果行。
     *
     * @param item 结果项
     * @return 格式化的组件
     */
    private Component formatResultLine(@NotNull ResultItem item) {
        switch (item.getStatus()) {
            case SUCCESS:
                return lang.get("result.server_success", "server", item.getServerName());
            case FAILED:
                String error = item.getErrorMessage() != null ? item.getErrorMessage() : item.getErrorCode();
                return lang.get("result.server_failed", "server", item.getServerName(), "error", error);
            case NOT_CONNECTED:
                return lang.get("result.server_disconnected", "server", item.getServerName());
            case TIMEOUT:
                return lang.get("result.server_timeout", "server", item.getServerName());
            default:
                return Component.text("[" + item.getServerName() + "] Unknown status");
        }
    }

    /**
     * 格式化分发提示消息。
     *
     * @param targetCount 目标数量
     * @return 提示组件
     */
    public Component formatDispatching(int targetCount) {
        return lang.getWithPrefix("result.dispatching", "count", targetCount);
    }

    /**
     * 格式化确认提示消息。
     *
     * @param targetCount    目标数量
     * @param targetsSummary 目标摘要
     * @param commandPreview 命令预览
     * @param commandCount   命令总数
     * @param confirmCode    确认码
     * @param timeoutSeconds 超时秒数
     * @return 提示组件列表
     */
    public void sendConfirmPrompt(@NotNull CommandSource source,
                                  int targetCount,
                                  @NotNull String targetsSummary,
                                  @NotNull String commandPreview,
                                  int commandCount,
                                  @NotNull String confirmCode,
                                  int timeoutSeconds) {
        // 目标提示
        source.sendMessage(lang.getWithPrefix("confirm.prompt",
                "count", targetCount,
                "servers", targetsSummary));

        // 命令预览
        source.sendMessage(lang.get("confirm.command_preview",
                "command", commandPreview,
                "total", commandCount));

        // 确认指令提示
        source.sendMessage(lang.get("confirm.instruction",
                "code", confirmCode,
                "timeout", timeoutSeconds));
    }
}
