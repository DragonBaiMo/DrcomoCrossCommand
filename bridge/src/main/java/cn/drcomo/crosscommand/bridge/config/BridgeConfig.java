package cn.drcomo.crosscommand.bridge.config;

import cn.drcomo.corelib.config.YamlUtil;
import cn.drcomo.corelib.util.DebugUtil;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.URI;
import java.net.URISyntaxException;

/**
 * Bridge 端配置管理器
 * <p>
 * 负责加载、验证和提供 Bridge 端的所有配置项。
 * 使用 DrcomoCoreLib 的 YamlUtil 进行配置文件操作。
 * </p>
 *
 * @author DrComo
 * @version 1.0.0
 */
public class BridgeConfig {

    private static final String CONFIG_FILE = "config";

    // 配置键常量
    private static final String KEY_TOKEN = "token";
    private static final String KEY_PROXY_URL = "proxy.url";
    private static final String KEY_SERVER_NAME = "server_name";
    private static final String KEY_AUTO_RECONNECT = "auto_reconnect";
    private static final String KEY_RECONNECT_INTERVAL = "reconnect_interval_seconds";
    private static final String KEY_OUTPUT_TAIL_LINES = "execution_output_tail_lines";
    private static final String KEY_MAX_CONCURRENT = "max_concurrent_exec";

    // 默认值常量
    private static final String DEFAULT_PROXY_URL = "ws://127.0.0.1:3363";
    private static final boolean DEFAULT_AUTO_RECONNECT = true;
    private static final int DEFAULT_RECONNECT_INTERVAL = 5;
    private static final int DEFAULT_OUTPUT_TAIL_LINES = 8;
    private static final int DEFAULT_MAX_CONCURRENT = 1;

    // 验证约束常量
    private static final int MIN_TOKEN_LENGTH = 16;
    private static final int MIN_RECONNECT_INTERVAL = 1;
    private static final int MAX_RECONNECT_INTERVAL = 600;
    private static final int MIN_OUTPUT_TAIL_LINES = 0;
    private static final int MAX_OUTPUT_TAIL_LINES = 50;
    private static final int MIN_MAX_CONCURRENT = 1;
    private static final int MAX_MAX_CONCURRENT = 10;

    private final YamlUtil yamlUtil;
    private final DebugUtil logger;

    // 缓存的配置值
    private String token;
    private String proxyUrl;
    private String serverName;
    private boolean autoReconnect;
    private int reconnectIntervalSeconds;
    private int outputTailLines;
    private int maxConcurrentExec;

    /**
     * 创建配置管理器
     *
     * @param plugin   插件实例
     * @param yamlUtil YAML 工具实例
     * @param logger   日志工具实例
     */
    public BridgeConfig(@NotNull Plugin plugin, @NotNull YamlUtil yamlUtil, @NotNull DebugUtil logger) {
        this.yamlUtil = yamlUtil;
        this.logger = logger;
    }

    /**
     * 加载并验证配置
     *
     * @return 配置验证结果，null 表示验证通过
     */
    @Nullable
    public String loadAndValidate() {
        // 复制默认配置并加载
        yamlUtil.copyDefaults("", "");
        yamlUtil.loadConfig(CONFIG_FILE);

        // 读取配置值
        token = yamlUtil.getString(CONFIG_FILE, KEY_TOKEN, "");
        proxyUrl = yamlUtil.getString(CONFIG_FILE, KEY_PROXY_URL, DEFAULT_PROXY_URL);
        serverName = yamlUtil.getString(CONFIG_FILE, KEY_SERVER_NAME, "");
        autoReconnect = yamlUtil.getBoolean(CONFIG_FILE, KEY_AUTO_RECONNECT, DEFAULT_AUTO_RECONNECT);
        reconnectIntervalSeconds = yamlUtil.getInt(CONFIG_FILE, KEY_RECONNECT_INTERVAL, DEFAULT_RECONNECT_INTERVAL);
        outputTailLines = yamlUtil.getInt(CONFIG_FILE, KEY_OUTPUT_TAIL_LINES, DEFAULT_OUTPUT_TAIL_LINES);
        maxConcurrentExec = yamlUtil.getInt(CONFIG_FILE, KEY_MAX_CONCURRENT, DEFAULT_MAX_CONCURRENT);

        // 验证配置
        return validateConfig();
    }

    /**
     * 验证配置值
     *
     * @return 验证错误信息，null 表示验证通过
     */
    @Nullable
    private String validateConfig() {
        // 验证 token
        if (token == null || token.isEmpty()) {
            return "CONFIG_TOKEN_MISSING: token 配置项不能为空";
        }
        if (token.length() < MIN_TOKEN_LENGTH) {
            return "CONFIG_TOKEN_INVALID: token 长度必须至少为 " + MIN_TOKEN_LENGTH + " 个字符";
        }
        if (token.equals("CHANGE_ME_TO_MATCH_PROXY_TOKEN")) {
            return "CONFIG_TOKEN_MISSING: 请修改默认 token 值";
        }

        // 验证 proxy.url
        if (proxyUrl == null || proxyUrl.isEmpty()) {
            return "CONFIG_PROXY_URL_INVALID: proxy.url 配置项不能为空";
        }
        if (!proxyUrl.startsWith("ws://") && !proxyUrl.startsWith("wss://")) {
            return "CONFIG_PROXY_URL_INVALID: proxy.url 必须以 ws:// 或 wss:// 开头";
        }
        try {
            new URI(proxyUrl);
        } catch (URISyntaxException e) {
            return "CONFIG_PROXY_URL_INVALID: proxy.url 格式无效 - " + e.getMessage();
        }

        // 验证 reconnect_interval_seconds
        if (reconnectIntervalSeconds < MIN_RECONNECT_INTERVAL || reconnectIntervalSeconds > MAX_RECONNECT_INTERVAL) {
            return "CONFIG_INVALID: reconnect_interval_seconds 必须在 " + MIN_RECONNECT_INTERVAL
                    + " 到 " + MAX_RECONNECT_INTERVAL + " 之间";
        }

        // 验证 execution_output_tail_lines
        if (outputTailLines < MIN_OUTPUT_TAIL_LINES || outputTailLines > MAX_OUTPUT_TAIL_LINES) {
            return "CONFIG_INVALID: execution_output_tail_lines 必须在 " + MIN_OUTPUT_TAIL_LINES
                    + " 到 " + MAX_OUTPUT_TAIL_LINES + " 之间";
        }

        // 验证 max_concurrent_exec
        if (maxConcurrentExec < MIN_MAX_CONCURRENT || maxConcurrentExec > MAX_MAX_CONCURRENT) {
            return "CONFIG_INVALID: max_concurrent_exec 必须在 " + MIN_MAX_CONCURRENT
                    + " 到 " + MAX_MAX_CONCURRENT + " 之间";
        }

        logger.info("配置验证通过");
        return null;
    }

    /**
     * 获取认证口令
     *
     * @return 认证口令
     */
    @NotNull
    public String getToken() {
        return token;
    }

    /**
     * 获取 Proxy WebSocket URL
     *
     * @return WebSocket URL
     */
    @NotNull
    public String getProxyUrl() {
        return proxyUrl;
    }

    /**
     * 获取 Proxy WebSocket URI
     *
     * @return WebSocket URI
     * @throws IllegalStateException 如果 URL 格式无效
     */
    @NotNull
    public URI getProxyUri() {
        try {
            return new URI(proxyUrl);
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Invalid proxy URL: " + proxyUrl, e);
        }
    }

    /**
     * 获取子服名称（可能为空，需要自动识别）
     *
     * @return 子服名称
     */
    @NotNull
    public String getServerName() {
        return serverName;
    }

    /**
     * 设置子服名称（用于自动识别后设置）
     *
     * @param serverName 子服名称
     */
    public void setServerName(@NotNull String serverName) {
        this.serverName = serverName;
    }

    /**
     * 是否启用自动重连
     *
     * @return true 表示启用自动重连
     */
    public boolean isAutoReconnect() {
        return autoReconnect;
    }

    /**
     * 获取重连间隔（秒）
     *
     * @return 重连间隔秒数
     */
    public int getReconnectIntervalSeconds() {
        return reconnectIntervalSeconds;
    }

    /**
     * 获取输出尾部行数限制
     *
     * @return 输出尾部行数
     */
    public int getOutputTailLines() {
        return outputTailLines;
    }

    /**
     * 获取最大并发执行数
     *
     * @return 最大并发执行数
     */
    public int getMaxConcurrentExec() {
        return maxConcurrentExec;
    }

    /**
     * 关闭配置管理器，保存脏配置
     */
    public void close() {
        yamlUtil.saveAllDirtyConfigs();
    }
}
