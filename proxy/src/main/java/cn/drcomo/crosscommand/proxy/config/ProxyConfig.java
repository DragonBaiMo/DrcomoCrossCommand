package cn.drcomo.crosscommand.proxy.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Proxy 端配置管理器。
 * <p>
 * 负责加载、验证和管理 Proxy 端的所有配置项，包括：
 * <ul>
 *     <li>连接认证 Token</li>
 *     <li>WebSocket 监听配置</li>
 *     <li>安全策略（Raw Send 开关、确认策略）</li>
 *     <li>服务器分组</li>
 *     <li>宏命令定义</li>
 * </ul>
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class ProxyConfig {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    // 必填字段
    private String token;

    // 监听配置
    private String listenHost = "0.0.0.0";
    private int listenPort = 3363;

    // 安全开关
    private boolean allowRawSend = false;
    private boolean confirmForMultiTarget = true;
    private int confirmTimeoutSeconds = 30;

    // 分发超时
    private int dispatchTimeoutMs = 10000;

    // 结果显示级别
    private String resultDetailLevel = "summary";

    // 频率限制
    private Integer rateLimitMaxRequestsPerMinute = null;
    private Integer rateLimitBurst = null;

    // 强制确认关键字
    private List<String> confirmKeywords = new ArrayList<>();

    // 服务器分组
    private Map<String, List<String>> groups = new HashMap<>();

    // 宏命令
    private Map<String, MacroDefinition> macros = new HashMap<>();

    // 配置文件路径
    private final Path configPath;
    private final Logger logger;

    /**
     * 创建配置管理器。
     *
     * @param dataDirectory 插件数据目录
     * @param logger        日志记录器
     */
    public ProxyConfig(@NotNull Path dataDirectory, @NotNull Logger logger) {
        this.configPath = dataDirectory.resolve("config.yml");
        this.logger = logger;
    }

    /**
     * 加载配置文件。
     * <p>
     * 如果配置文件不存在，会从资源中复制默认配置。
     * 加载后会进行字段验证。
     * </p>
     *
     * @return 配置是否有效
     */
    public boolean load() {
        try {
            // 确保目录存在
            Files.createDirectories(configPath.getParent());

            // 如果配置文件不存在，复制默认配置
            if (!Files.exists(configPath)) {
                saveDefaultConfig();
            }

            // 加载配置
            Map<String, Object> configMap;
            try (InputStream is = Files.newInputStream(configPath)) {
                Yaml yaml = new Yaml();
                configMap = yaml.load(is);
            }

            if (configMap == null) {
                logger.error("[Config] 配置文件为空或格式错误");
                return false;
            }

            // 解析配置
            return parseConfig(configMap);

        } catch (IOException e) {
            logger.error("[Config] 加载配置文件失败: {}", e.getMessage());
            return false;
        }
    }

    /**
     * 重新加载配置。
     *
     * @return 是否重载成功
     */
    public boolean reload() {
        // 保存旧配置用于回滚
        ProxyConfig backup = new ProxyConfig(configPath.getParent(), logger);
        backup.token = this.token;
        backup.listenHost = this.listenHost;
        backup.listenPort = this.listenPort;
        backup.allowRawSend = this.allowRawSend;
        backup.confirmForMultiTarget = this.confirmForMultiTarget;
        backup.confirmTimeoutSeconds = this.confirmTimeoutSeconds;
        backup.dispatchTimeoutMs = this.dispatchTimeoutMs;
        backup.resultDetailLevel = this.resultDetailLevel;
        backup.rateLimitMaxRequestsPerMinute = this.rateLimitMaxRequestsPerMinute;
        backup.rateLimitBurst = this.rateLimitBurst;
        backup.confirmKeywords = new ArrayList<>(this.confirmKeywords);
        backup.groups = new HashMap<>(this.groups);
        backup.macros = new HashMap<>(this.macros);

        // 尝试加载新配置
        if (!load()) {
            // 加载失败，恢复旧配置
            this.token = backup.token;
            this.listenHost = backup.listenHost;
            this.listenPort = backup.listenPort;
            this.allowRawSend = backup.allowRawSend;
            this.confirmForMultiTarget = backup.confirmForMultiTarget;
            this.confirmTimeoutSeconds = backup.confirmTimeoutSeconds;
            this.dispatchTimeoutMs = backup.dispatchTimeoutMs;
            this.resultDetailLevel = backup.resultDetailLevel;
            this.rateLimitMaxRequestsPerMinute = backup.rateLimitMaxRequestsPerMinute;
            this.rateLimitBurst = backup.rateLimitBurst;
            this.confirmKeywords = backup.confirmKeywords;
            this.groups = backup.groups;
            this.macros = backup.macros;
            return false;
        }

        return true;
    }

    /**
     * 解析配置映射。
     *
     * @param configMap 配置映射
     * @return 是否解析成功
     */
    @SuppressWarnings("unchecked")
    private boolean parseConfig(Map<String, Object> configMap) {
        // 解析 token (必填)
        this.token = getString(configMap, "token", null);
        if (this.token == null || this.token.isEmpty() || this.token.equals("CHANGE_ME_TO_A_LONG_RANDOM_TOKEN")) {
            logger.error("[Config] token 未配置或使用了默认值，请修改 config.yml");
            return false;
        }
        if (this.token.length() < 16) {
            logger.error("[Config] token 长度必须至少 16 个字符");
            return false;
        }

        // 解析 listen 配置
        Map<String, Object> listenMap = getMap(configMap, "listen");
        if (listenMap != null) {
            this.listenHost = getString(listenMap, "host", "0.0.0.0");
            this.listenPort = getInt(listenMap, "port", 3363);
        }

        // 验证端口范围
        if (this.listenPort < 1 || this.listenPort > 65535) {
            logger.error("[Config] listen.port 必须在 1-65535 范围内");
            return false;
        }

        // 解析安全开关
        this.allowRawSend = getBoolean(configMap, "allow_raw_send", false);
        this.confirmForMultiTarget = getBoolean(configMap, "confirm_for_multi_target", true);
        this.confirmTimeoutSeconds = getInt(configMap, "confirm_timeout_seconds", 30);

        // 验证确认超时
        if (this.confirmTimeoutSeconds < 1 || this.confirmTimeoutSeconds > 300) {
            logger.error("[Config] confirm_timeout_seconds 必须在 1-300 范围内");
            return false;
        }

        // 解析分发超时
        this.dispatchTimeoutMs = getInt(configMap, "dispatch_timeout_ms", 10000);
        if (this.dispatchTimeoutMs < 1000 || this.dispatchTimeoutMs > 600000) {
            logger.error("[Config] dispatch_timeout_ms 必须在 1000-600000 范围内");
            return false;
        }

        // 解析结果详细级别
        this.resultDetailLevel = getString(configMap, "result_detail_level", "summary");
        if (!this.resultDetailLevel.equals("summary") && !this.resultDetailLevel.equals("verbose")) {
            logger.error("[Config] result_detail_level 必须为 'summary' 或 'verbose'");
            return false;
        }

        // 解析频率限制
        Map<String, Object> rateLimitMap = getMap(configMap, "rate_limit");
        if (rateLimitMap != null) {
            this.rateLimitMaxRequestsPerMinute = getIntOrNull(rateLimitMap, "max_requests_per_minute");
            this.rateLimitBurst = getIntOrNull(rateLimitMap, "burst");
        }

        // 解析确认关键字
        List<String> keywords = getStringList(configMap, "confirm_keywords");
        this.confirmKeywords = keywords != null ? keywords : new ArrayList<>();

        // 解析分组
        this.groups = new HashMap<>();
        Map<String, Object> groupsMap = getMap(configMap, "groups");
        if (groupsMap != null) {
            for (Map.Entry<String, Object> entry : groupsMap.entrySet()) {
                String groupName = entry.getKey();
                if (groupName == null || groupName.isEmpty()) {
                    logger.warn("[Config] 忽略空分组名");
                    continue;
                }
                Object value = entry.getValue();
                if (value instanceof List) {
                    List<String> servers = new ArrayList<>();
                    for (Object item : (List<?>) value) {
                        if (item != null) {
                            servers.add(item.toString());
                        }
                    }
                    this.groups.put(groupName, servers);
                }
            }
        }

        // 解析宏命令
        this.macros = new HashMap<>();
        Map<String, Object> macrosMap = getMap(configMap, "macros");
        if (macrosMap != null) {
            for (Map.Entry<String, Object> entry : macrosMap.entrySet()) {
                String macroName = entry.getKey();
                if (macroName == null || macroName.isEmpty()) {
                    logger.warn("[Config] 忽略空宏名");
                    continue;
                }
                Object value = entry.getValue();
                if (value instanceof Map) {
                    Map<String, Object> macroMap = (Map<String, Object>) value;
                    MacroDefinition macro = parseMacro(macroName, macroMap);
                    if (macro != null) {
                        this.macros.put(macroName, macro);
                    }
                }
            }
        }

        logger.info("[Config] 配置加载成功: {} 个分组, {} 个宏命令",
                this.groups.size(), this.macros.size());
        return true;
    }

    /**
     * 解析单个宏命令定义。
     *
     * @param name     宏名称
     * @param macroMap 宏配置映射
     * @return 宏定义，解析失败返回 null
     */
    private MacroDefinition parseMacro(String name, Map<String, Object> macroMap) {
        String target = getString(macroMap, "target", null);
        if (target == null || target.isEmpty()) {
            logger.warn("[Config] 宏 {} 缺少 target 配置", name);
            return null;
        }

        List<String> commands = getStringList(macroMap, "commands");
        if (commands == null || commands.isEmpty()) {
            logger.warn("[Config] 宏 {} 缺少 commands 配置", name);
            return null;
        }

        // 验证命令非空
        for (String cmd : commands) {
            if (cmd == null || cmd.isEmpty()) {
                logger.warn("[Config] 宏 {} 包含空命令", name);
                return null;
            }
        }

        String description = getString(macroMap, "description", "");
        Boolean askConfirm = getBooleanOrNull(macroMap, "ask_confirm");

        return new MacroDefinition(name, description, target, askConfirm, commands);
    }

    /**
     * 保存默认配置文件。
     */
    private void saveDefaultConfig() throws IOException {
        try (InputStream is = getClass().getClassLoader().getResourceAsStream("config.yml");
             OutputStream os = Files.newOutputStream(configPath)) {
            if (is != null) {
                byte[] buffer = new byte[1024];
                int len;
                while ((len = is.read(buffer)) != -1) {
                    os.write(buffer, 0, len);
                }
            }
        }
    }

    // ========== 工具方法 ==========

    @SuppressWarnings("unchecked")
    private Map<String, Object> getMap(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (value instanceof Map) {
            return (Map<String, Object>) value;
        }
        return null;
    }

    private String getString(Map<String, Object> map, String key, String defaultValue) {
        Object value = map.get(key);
        if (value != null) {
            return value.toString();
        }
        return defaultValue;
    }

    private int getInt(Map<String, Object> map, String key, int defaultValue) {
        Object value = map.get(key);
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        return defaultValue;
    }

    private Integer getIntOrNull(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        return null;
    }

    private boolean getBoolean(Map<String, Object> map, String key, boolean defaultValue) {
        Object value = map.get(key);
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        return defaultValue;
    }

    private Boolean getBooleanOrNull(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private List<String> getStringList(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (value instanceof List) {
            List<String> result = new ArrayList<>();
            for (Object item : (List<?>) value) {
                if (item != null) {
                    result.add(item.toString());
                }
            }
            return result;
        }
        return null;
    }

    // ========== Getter 方法 ==========

    /**
     * 获取认证 Token。
     *
     * @return Token
     */
    @NotNull
    public String getToken() {
        return token;
    }

    /**
     * 获取 WebSocket 监听地址。
     *
     * @return 监听地址
     */
    @NotNull
    public String getListenHost() {
        return listenHost;
    }

    /**
     * 获取 WebSocket 监听端口。
     *
     * @return 监听端口
     */
    public int getListenPort() {
        return listenPort;
    }

    /**
     * 是否允许 Raw Send。
     *
     * @return true 允许
     */
    public boolean isAllowRawSend() {
        return allowRawSend;
    }

    /**
     * 多目标时是否需要确认。
     *
     * @return true 需要确认
     */
    public boolean isConfirmForMultiTarget() {
        return confirmForMultiTarget;
    }

    /**
     * 获取确认超时时间（秒）。
     *
     * @return 超时秒数
     */
    public int getConfirmTimeoutSeconds() {
        return confirmTimeoutSeconds;
    }

    /**
     * 获取分发超时时间（毫秒）。
     *
     * @return 超时毫秒数
     */
    public int getDispatchTimeoutMs() {
        return dispatchTimeoutMs;
    }

    /**
     * 获取结果详细级别。
     *
     * @return "summary" 或 "verbose"
     */
    @NotNull
    public String getResultDetailLevel() {
        return resultDetailLevel;
    }

    /**
     * 是否为详细模式。
     *
     * @return true 为详细模式
     */
    public boolean isVerboseMode() {
        return "verbose".equals(resultDetailLevel);
    }

    /**
     * 获取每分钟最大请求数限制。
     *
     * @return 限制值，未配置返回 null
     */
    @Nullable
    public Integer getRateLimitMaxRequestsPerMinute() {
        return rateLimitMaxRequestsPerMinute;
    }

    /**
     * 获取突发请求限制。
     *
     * @return 限制值，未配置返回 null
     */
    @Nullable
    public Integer getRateLimitBurst() {
        return rateLimitBurst;
    }

    /**
     * 是否启用频率限制。
     *
     * @return true 启用
     */
    public boolean isRateLimitEnabled() {
        return rateLimitMaxRequestsPerMinute != null && rateLimitMaxRequestsPerMinute > 0;
    }

    /**
     * 获取确认关键字列表。
     *
     * @return 关键字列表
     */
    @NotNull
    public List<String> getConfirmKeywords() {
        return confirmKeywords;
    }

    /**
     * 获取服务器分组。
     *
     * @return 分组映射
     */
    @NotNull
    public Map<String, List<String>> getGroups() {
        return groups;
    }

    /**
     * 获取指定分组的服务器列表。
     *
     * @param groupName 分组名
     * @return 服务器列表，不存在返回 null
     */
    @Nullable
    public List<String> getGroup(String groupName) {
        return groups.get(groupName);
    }

    /**
     * 获取所有宏命令定义。
     *
     * @return 宏命令映射
     */
    @NotNull
    public Map<String, MacroDefinition> getMacros() {
        return macros;
    }

    /**
     * 获取指定宏命令定义。
     *
     * @param macroName 宏名称
     * @return 宏定义，不存在返回 null
     */
    @Nullable
    public MacroDefinition getMacro(String macroName) {
        return macros.get(macroName);
    }

    /**
     * 检查命令是否包含确认关键字。
     *
     * @param command 命令内容
     * @return true 包含关键字
     */
    public boolean containsConfirmKeyword(String command) {
        if (command == null || confirmKeywords.isEmpty()) {
            return false;
        }
        String lowerCommand = command.toLowerCase();
        for (String keyword : confirmKeywords) {
            if (lowerCommand.contains(keyword.toLowerCase())) {
                return true;
            }
        }
        return false;
    }
}
