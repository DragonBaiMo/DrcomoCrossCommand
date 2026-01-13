package cn.drcomo.crosscommand.proxy.lang;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * 多语言管理器。
 * <p>
 * 负责加载和管理国际化文本，支持 MiniMessage 格式。
 * 所有面向用户的提示文本都通过此管理器获取。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class LangManager {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY_SERIALIZER = LegacyComponentSerializer.legacySection();

    /**
     * 内置的英文默认文本（兜底）。
     */
    private static final Map<String, String> DEFAULT_MESSAGES = new HashMap<>();

    static {
        // 通用
        DEFAULT_MESSAGES.put("prefix", "<gray>[<gold>DrcomoCrossCommand</gold>]</gray> ");
        DEFAULT_MESSAGES.put("no_permission", "<red>You don't have permission to execute this command.</red>");
        DEFAULT_MESSAGES.put("player_only", "<red>This command can only be used by players.</red>");
        DEFAULT_MESSAGES.put("unknown_error", "<red>An unknown error occurred.</red>");
        DEFAULT_MESSAGES.put("reload_success", "<green>Configuration reloaded successfully.</green>");
        DEFAULT_MESSAGES.put("reload_failed", "<red>Configuration reload failed. Previous config retained.</red>");

        // 命令帮助
        DEFAULT_MESSAGES.put("help.header", "<gold>===== DrcomoCrossCommand Help =====</gold>");
        DEFAULT_MESSAGES.put("help.send", "<yellow>/drcmd send <target> <command></yellow> - Send command to target server(s)");
        DEFAULT_MESSAGES.put("help.run", "<yellow>/drcmd run <macro> [args...]</yellow> - Execute a macro command");
        DEFAULT_MESSAGES.put("help.confirm", "<yellow>/drcmd confirm <code></yellow> - Confirm pending operation");
        DEFAULT_MESSAGES.put("help.status", "<yellow>/drcmd status</yellow> - View connection status");
        DEFAULT_MESSAGES.put("help.list", "<yellow>/drcmd list <servers|groups|macros></yellow> - List resources");
        DEFAULT_MESSAGES.put("help.reload", "<yellow>/drcmd reload</yellow> - Reload configuration");

        // Send 命令
        DEFAULT_MESSAGES.put("cmd.send.raw_disabled", "<red>Raw command sending is disabled. Please use macro commands.</red>");
        DEFAULT_MESSAGES.put("cmd.send.empty_command", "<red>Command cannot be empty.</red>");
        DEFAULT_MESSAGES.put("cmd.send.usage", "<yellow>Usage: /drcmd send <target> <command></yellow>");

        // Run 命令
        DEFAULT_MESSAGES.put("cmd.run.macro_not_found", "<red>Macro '{macro}' not found. Use /drcmd list macros to view available macros.</red>");
        DEFAULT_MESSAGES.put("cmd.run.arg_missing", "<red>Missing argument: {arg}. This macro requires {count} argument(s).</red>");
        DEFAULT_MESSAGES.put("cmd.run.usage", "<yellow>Usage: /drcmd run <macro> [args...]</yellow>");

        // Confirm 命令
        DEFAULT_MESSAGES.put("cmd.confirm.invalid_code", "<red>Invalid confirmation code. Please initiate a new operation.</red>");
        DEFAULT_MESSAGES.put("cmd.confirm.issuer_mismatch", "<red>This confirmation code belongs to another user.</red>");
        DEFAULT_MESSAGES.put("cmd.confirm.expired", "<red>Confirmation code has expired. Please initiate a new operation.</red>");
        DEFAULT_MESSAGES.put("cmd.confirm.usage", "<yellow>Usage: /drcmd confirm <code></yellow>");

        // 目标解析
        DEFAULT_MESSAGES.put("target.invalid", "<red>Invalid target format: {target}</red>");
        DEFAULT_MESSAGES.put("target.server_not_found", "<red>Server '{server}' not found or not connected.</red>");
        DEFAULT_MESSAGES.put("target.group_not_found", "<red>Group '{group}' not found.</red>");
        DEFAULT_MESSAGES.put("target.player_offline", "<red>Player '{player}' is not online or location unknown.</red>");
        DEFAULT_MESSAGES.put("target.no_targets", "<red>No valid targets found.</red>");

        // 确认流程
        DEFAULT_MESSAGES.put("confirm.prompt", "<yellow>This operation will affect <gold>{count}</gold> server(s): {servers}</yellow>");
        DEFAULT_MESSAGES.put("confirm.command_preview", "<gray>Command(s): {command} ({total} total)</gray>");
        DEFAULT_MESSAGES.put("confirm.instruction", "<yellow>Enter <gold>/drcmd confirm {code}</gold> within {timeout} seconds to confirm.</yellow>");
        DEFAULT_MESSAGES.put("confirm.cancelled", "<gray>Operation cancelled or expired.</gray>");

        // 执行结果
        DEFAULT_MESSAGES.put("result.dispatching", "<gray>Dispatching commands to {count} server(s)...</gray>");
        DEFAULT_MESSAGES.put("result.summary", "<gold>Results [{id}]:</gold> <green>{success} success</green>, <red>{failed} failed</red>, <gray>{disconnected} disconnected</gray>, <yellow>{timeout} timeout</yellow>");
        DEFAULT_MESSAGES.put("result.server_success", "<green>[{server}] Success</green>");
        DEFAULT_MESSAGES.put("result.server_failed", "<red>[{server}] Failed: {error}</red>");
        DEFAULT_MESSAGES.put("result.server_disconnected", "<gray>[{server}] Not connected</gray>");
        DEFAULT_MESSAGES.put("result.server_timeout", "<yellow>[{server}] Timeout</yellow>");

        // Status 命令
        DEFAULT_MESSAGES.put("status.header", "<gold>===== DrcomoCrossCommand Status =====</gold>");
        DEFAULT_MESSAGES.put("status.connected", "<green>Connected servers ({count}):</green> {servers}");
        DEFAULT_MESSAGES.put("status.no_connected", "<gray>No servers connected.</gray>");
        DEFAULT_MESSAGES.put("status.config", "<gray>Config: allow_raw_send={raw}, confirm_multi={confirm}, timeout={timeout}ms</gray>");

        // List 命令
        DEFAULT_MESSAGES.put("list.servers.header", "<gold>===== Connected Servers =====</gold>");
        DEFAULT_MESSAGES.put("list.servers.item", "<yellow>{name}</yellow> - <gray>{state}</gray> (last seen: {lastSeen})");
        DEFAULT_MESSAGES.put("list.servers.empty", "<gray>No servers connected.</gray>");
        DEFAULT_MESSAGES.put("list.groups.header", "<gold>===== Server Groups =====</gold>");
        DEFAULT_MESSAGES.put("list.groups.item", "<yellow>{name}</yellow>: {servers}");
        DEFAULT_MESSAGES.put("list.groups.empty", "<gray>No groups configured.</gray>");
        DEFAULT_MESSAGES.put("list.macros.header", "<gold>===== Macro Commands =====</gold>");
        DEFAULT_MESSAGES.put("list.macros.item", "<yellow>{name}</yellow> - {description} <gray>(target: {target}, confirm: {confirm})</gray>");
        DEFAULT_MESSAGES.put("list.macros.empty", "<gray>No macros configured.</gray>");
        DEFAULT_MESSAGES.put("list.usage", "<yellow>Usage: /drcmd list <servers|groups|macros></yellow>");

        // 频率限制
        DEFAULT_MESSAGES.put("rate_limit.exceeded", "<red>Too many requests. Please wait before trying again.</red>");
    }

    private final Map<String, String> messages = new HashMap<>();
    private final Path langDirectory;
    private final Logger logger;
    private String currentLang = "zh_CN";

    /**
     * 创建语言管理器。
     *
     * @param dataDirectory 插件数据目录
     * @param logger        日志记录器
     */
    public LangManager(@NotNull Path dataDirectory, @NotNull Logger logger) {
        this.langDirectory = dataDirectory.resolve("lang");
        this.logger = logger;
    }

    /**
     * 加载语言文件。
     *
     * @param lang 语言代码（如 zh_CN, en_US）
     * @return 是否加载成功
     */
    public boolean load(String lang) {
        this.currentLang = lang;
        try {
            // 确保目录存在
            Files.createDirectories(langDirectory);

            // 确保语言文件存在
            Path langFile = langDirectory.resolve(lang + ".yml");
            if (!Files.exists(langFile)) {
                saveDefaultLang(lang);
            }

            // 加载语言文件
            Map<String, Object> langMap;
            try (InputStream is = Files.newInputStream(langFile)) {
                Yaml yaml = new Yaml();
                langMap = yaml.load(is);
            }

            if (langMap == null) {
                logger.warn("[Lang] 语言文件为空，使用默认值");
                messages.clear();
                return true;
            }

            // 解析语言文件
            messages.clear();
            flattenMap("", langMap);

            logger.info("[Lang] 语言 {} 加载成功，共 {} 条消息", lang, messages.size());
            return true;

        } catch (IOException e) {
            logger.error("[Lang] 加载语言文件失败: {}", e.getMessage());
            return false;
        }
    }

    /**
     * 递归展平嵌套的 Map。
     *
     * @param prefix 前缀
     * @param map    嵌套的 Map
     */
    @SuppressWarnings("unchecked")
    private void flattenMap(String prefix, Map<String, Object> map) {
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            String key = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
            Object value = entry.getValue();
            if (value instanceof Map) {
                flattenMap(key, (Map<String, Object>) value);
            } else if (value != null) {
                messages.put(key, value.toString());
            }
        }
    }

    /**
     * 保存默认语言文件。
     *
     * @param lang 语言代码
     */
    private void saveDefaultLang(String lang) throws IOException {
        String resourceName = "lang/" + lang + ".yml";
        try (InputStream is = getClass().getClassLoader().getResourceAsStream(resourceName)) {
            if (is != null) {
                Path langFile = langDirectory.resolve(lang + ".yml");
                try (OutputStream os = Files.newOutputStream(langFile)) {
                    byte[] buffer = new byte[1024];
                    int len;
                    while ((len = is.read(buffer)) != -1) {
                        os.write(buffer, 0, len);
                    }
                }
            } else {
                logger.warn("[Lang] 未找到内置语言文件: {}", resourceName);
            }
        }
    }

    /**
     * 获取原始消息文本。
     *
     * @param key 消息键
     * @return 消息文本
     */
    @NotNull
    public String getRaw(@NotNull String key) {
        String message = messages.get(key);
        if (message == null) {
            message = DEFAULT_MESSAGES.get(key);
        }
        if (message == null) {
            logger.warn("[Lang] 缺少消息键: {}", key);
            return key;
        }
        return message;
    }

    /**
     * 获取消息文本并替换占位符。
     *
     * @param key          消息键
     * @param replacements 占位符替换（键值对形式）
     * @return 消息文本
     */
    @NotNull
    public String getRaw(@NotNull String key, Object... replacements) {
        String message = getRaw(key);
        if (replacements.length % 2 == 0) {
            for (int i = 0; i < replacements.length; i += 2) {
                String placeholder = "{" + replacements[i] + "}";
                String value = String.valueOf(replacements[i + 1]);
                message = message.replace(placeholder, value);
            }
        }
        return message;
    }

    /**
     * 获取消息组件（MiniMessage 格式）。
     *
     * @param key 消息键
     * @return 组件
     */
    @NotNull
    public Component get(@NotNull String key) {
        return MINI_MESSAGE.deserialize(getRaw(key));
    }

    /**
     * 获取消息组件并替换占位符。
     *
     * @param key          消息键
     * @param replacements 占位符替换（键值对形式）
     * @return 组件
     */
    @NotNull
    public Component get(@NotNull String key, Object... replacements) {
        return MINI_MESSAGE.deserialize(getRaw(key, replacements));
    }

    /**
     * 获取带前缀的消息组件。
     *
     * @param key 消息键
     * @return 带前缀的组件
     */
    @NotNull
    public Component getWithPrefix(@NotNull String key) {
        return MINI_MESSAGE.deserialize(getRaw("prefix") + getRaw(key));
    }

    /**
     * 获取带前缀的消息组件并替换占位符。
     *
     * @param key          消息键
     * @param replacements 占位符替换
     * @return 带前缀的组件
     */
    @NotNull
    public Component getWithPrefix(@NotNull String key, Object... replacements) {
        return MINI_MESSAGE.deserialize(getRaw("prefix") + getRaw(key, replacements));
    }

    /**
     * 获取当前语言代码。
     *
     * @return 语言代码
     */
    @NotNull
    public String getCurrentLang() {
        return currentLang;
    }
}
