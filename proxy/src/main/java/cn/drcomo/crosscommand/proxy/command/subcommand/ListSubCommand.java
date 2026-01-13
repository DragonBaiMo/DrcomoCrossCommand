package cn.drcomo.crosscommand.proxy.command.subcommand;

import cn.drcomo.crosscommand.proxy.config.MacroDefinition;
import cn.drcomo.crosscommand.proxy.config.ProxyConfig;
import cn.drcomo.crosscommand.proxy.lang.LangManager;
import cn.drcomo.crosscommand.proxy.transport.BridgeSession;
import cn.drcomo.crosscommand.proxy.transport.ConnectionRegistry;
import com.velocitypowered.api.command.CommandSource;
import org.jetbrains.annotations.NotNull;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * List 子命令处理器。
 * <p>
 * 处理 /drcmd list {@code <servers|groups|macros>} 命令，
 * 用于列出资源信息。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class ListSubCommand {

    private static final String PERMISSION = "drcomo.crosscommand.list";
    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("HH:mm:ss");

    private final ProxyConfig config;
    private final LangManager lang;
    private final ConnectionRegistry registry;

    /**
     * 创建 List 子命令处理器。
     *
     * @param config   配置管理器
     * @param lang     语言管理器
     * @param registry 连接注册表
     */
    public ListSubCommand(@NotNull ProxyConfig config,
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
     * @param args   参数（不包含 "list"）
     */
    public void execute(@NotNull CommandSource source, @NotNull String[] args) {
        // 权限检查
        if (!source.hasPermission(PERMISSION)) {
            source.sendMessage(lang.getWithPrefix("no_permission"));
            return;
        }

        // 参数检查
        if (args.length < 1) {
            source.sendMessage(lang.getWithPrefix("list.usage"));
            return;
        }

        String type = args[0].toLowerCase();

        switch (type) {
            case "servers":
                listServers(source);
                break;
            case "groups":
                listGroups(source);
                break;
            case "macros":
                listMacros(source);
                break;
            default:
                source.sendMessage(lang.getWithPrefix("list.usage"));
                break;
        }
    }

    /**
     * 列出服务器。
     *
     * @param source 命令源
     */
    private void listServers(@NotNull CommandSource source) {
        source.sendMessage(lang.get("list.servers.header"));

        List<BridgeSession> sessions = registry.getAllSessions();
        if (sessions.isEmpty()) {
            source.sendMessage(lang.get("list.servers.empty"));
            return;
        }

        for (BridgeSession session : sessions) {
            String name = session.getServerName() != null ? session.getServerName() : session.getSessionId();
            String state = session.getState().name();
            String lastSeen = DATE_FORMAT.format(new Date(session.getLastSeenAt()));

            source.sendMessage(lang.get("list.servers.item",
                    "name", name,
                    "state", state,
                    "lastSeen", lastSeen));
        }
    }

    /**
     * 列出分组。
     *
     * @param source 命令源
     */
    private void listGroups(@NotNull CommandSource source) {
        source.sendMessage(lang.get("list.groups.header"));

        Map<String, List<String>> groups = config.getGroups();
        if (groups.isEmpty()) {
            source.sendMessage(lang.get("list.groups.empty"));
            return;
        }

        for (Map.Entry<String, List<String>> entry : groups.entrySet()) {
            String servers = String.join(", ", entry.getValue());
            source.sendMessage(lang.get("list.groups.item",
                    "name", entry.getKey(),
                    "servers", servers));
        }
    }

    /**
     * 列出宏命令。
     *
     * @param source 命令源
     */
    private void listMacros(@NotNull CommandSource source) {
        source.sendMessage(lang.get("list.macros.header"));

        Map<String, MacroDefinition> macros = config.getMacros();
        if (macros.isEmpty()) {
            source.sendMessage(lang.get("list.macros.empty"));
            return;
        }

        for (Map.Entry<String, MacroDefinition> entry : macros.entrySet()) {
            MacroDefinition macro = entry.getValue();
            String confirm = macro.getAskConfirm() != null && macro.getAskConfirm() ? "yes" : "no";

            source.sendMessage(lang.get("list.macros.item",
                    "name", entry.getKey(),
                    "description", macro.getDescription(),
                    "target", macro.getTarget(),
                    "confirm", confirm));
        }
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
        if (!source.hasPermission(PERMISSION)) {
            return List.of();
        }

        if (args.length == 1) {
            return List.of("servers", "groups", "macros");
        }

        return List.of();
    }
}
