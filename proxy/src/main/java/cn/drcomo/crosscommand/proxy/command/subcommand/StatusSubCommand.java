package cn.drcomo.crosscommand.proxy.command.subcommand;

import cn.drcomo.crosscommand.proxy.config.ProxyConfig;
import cn.drcomo.crosscommand.proxy.lang.LangManager;
import cn.drcomo.crosscommand.proxy.transport.BridgeSession;
import cn.drcomo.crosscommand.proxy.transport.ConnectionRegistry;
import com.velocitypowered.api.command.CommandSource;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Status 子命令处理器。
 * <p>
 * 处理 /drcmd status 命令，用于查看连接状态和配置摘要。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class StatusSubCommand {

    private static final String PERMISSION = "drcomo.crosscommand.status";

    private final ProxyConfig config;
    private final LangManager lang;
    private final ConnectionRegistry registry;

    /**
     * 创建 Status 子命令处理器。
     *
     * @param config   配置管理器
     * @param lang     语言管理器
     * @param registry 连接注册表
     */
    public StatusSubCommand(@NotNull ProxyConfig config,
                            @NotNull LangManager lang,
                            @NotNull ConnectionRegistry registry) {
        this.config = config;
        this.lang = lang;
        this.registry = registry;
    }

    /**
     * 执行命令。
     *
     * @param source 命令源
     * @param args   参数（不包含 "status"）
     */
    public void execute(@NotNull CommandSource source, @NotNull String[] args) {
        // 权限检查
        if (!source.hasPermission(PERMISSION)) {
            source.sendMessage(lang.getWithPrefix("no_permission"));
            return;
        }

        // 标题
        source.sendMessage(lang.get("status.header"));

        // 已连接服务器
        Set<String> readyServers = registry.getReadyServerNames();
        if (readyServers.isEmpty()) {
            source.sendMessage(lang.get("status.no_connected"));
        } else {
            String serverList = String.join(", ", readyServers);
            source.sendMessage(lang.get("status.connected",
                    "count", readyServers.size(),
                    "servers", serverList));
        }

        // 配置摘要
        source.sendMessage(lang.get("status.config",
                "raw", config.isAllowRawSend(),
                "confirm", config.isConfirmForMultiTarget(),
                "timeout", config.getDispatchTimeoutMs()));
    }

    /**
     * 提供 Tab 补全。
     *
     * @param source 命令源
     * @param args   当前参数
     * @return 补全列表
     */
    @NotNull
    public List<String> suggest(@NotNull CommandSource source, @NotNull String[] args) {
        return List.of();
    }
}
