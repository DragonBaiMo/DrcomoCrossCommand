package cn.drcomo.crosscommand.bridge.util;

import cn.drcomo.corelib.util.DebugUtil;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Properties;

/**
 * 服务器名称解析器
 * <p>
 * 负责自动识别当前子服的名称，用于向 Proxy 注册。
 * </p>
 * <p>
 * 识别策略（按优先级）：
 * <ol>
 *   <li>配置文件中显式指定的 server_name</li>
 *   <li>系统属性 drcomo.server.name</li>
 *   <li>环境变量 DRCOMO_SERVER_NAME</li>
 *   <li>从 server.properties 读取 server-name（如果存在且非默认值）</li>
 *   <li>从服务器目录名推断</li>
 * </ol>
 * </p>
 *
 * @author DrComo
 * @version 1.0.0
 */
public class ServerNameResolver {

    private static final String SYSTEM_PROPERTY = "drcomo.server.name";
    private static final String ENV_VARIABLE = "DRCOMO_SERVER_NAME";
    private static final String SERVER_PROPERTIES_FILE = "server.properties";
    private static final String SERVER_NAME_KEY = "server-name";
    private static final String DEFAULT_SERVER_NAME = "A Minecraft Server";

    private final Plugin plugin;
    private final DebugUtil logger;

    /**
     * 创建服务器名称解析器
     *
     * @param plugin 插件实例
     * @param logger 日志工具
     */
    public ServerNameResolver(@NotNull Plugin plugin, @NotNull DebugUtil logger) {
        this.plugin = plugin;
        this.logger = logger;
    }

    /**
     * 解析服务器名称
     * <p>
     * 如果配置中已指定 server_name（非空），则直接返回；
     * 否则尝试自动识别。
     * </p>
     *
     * @param configuredName 配置文件中指定的名称
     * @return 解析后的服务器名称
     */
    @NotNull
    public String resolve(@Nullable String configuredName) {
        // 1. 配置文件显式指定
        if (configuredName != null && !configuredName.isEmpty()) {
            logger.info("使用配置文件中指定的服务器名称: " + configuredName);
            return configuredName;
        }

        // 2. 系统属性
        String sysProp = System.getProperty(SYSTEM_PROPERTY);
        if (sysProp != null && !sysProp.isEmpty()) {
            logger.info("使用系统属性中的服务器名称: " + sysProp);
            return sysProp;
        }

        // 3. 环境变量
        String envVar = System.getenv(ENV_VARIABLE);
        if (envVar != null && !envVar.isEmpty()) {
            logger.info("使用环境变量中的服务器名称: " + envVar);
            return envVar;
        }

        // 4. server.properties
        String fromProperties = readFromServerProperties();
        if (fromProperties != null) {
            logger.info("使用 server.properties 中的服务器名称: " + fromProperties);
            return fromProperties;
        }

        // 5. 从服务器目录名推断
        String fromDirectory = inferFromDirectory();
        if (fromDirectory != null) {
            logger.info("使用服务器目录名作为服务器名称: " + fromDirectory);
            return fromDirectory;
        }

        // 6. 使用插件名作为最后的备选
        String fallback = plugin.getName() + "-server";
        logger.warn("无法自动识别服务器名称，使用备选名称: " + fallback);
        logger.warn("建议在 config.yml 中手动设置 server_name");
        return fallback;
    }

    /**
     * 从 server.properties 读取服务器名称
     *
     * @return 服务器名称，如果无法读取或为默认值则返回 null
     */
    @Nullable
    private String readFromServerProperties() {
        File serverDir = plugin.getDataFolder().getParentFile().getParentFile();
        File propertiesFile = new File(serverDir, SERVER_PROPERTIES_FILE);

        if (!propertiesFile.exists()) {
            logger.debug("server.properties 文件不存在");
            return null;
        }

        Properties properties = new Properties();
        try (FileInputStream fis = new FileInputStream(propertiesFile)) {
            properties.load(fis);
            String serverName = properties.getProperty(SERVER_NAME_KEY);

            if (serverName == null || serverName.isEmpty()) {
                logger.debug("server.properties 中未设置 server-name");
                return null;
            }

            // 忽略默认值
            if (serverName.equals(DEFAULT_SERVER_NAME)) {
                logger.debug("server.properties 中的 server-name 为默认值，忽略");
                return null;
            }

            return serverName.trim();

        } catch (IOException e) {
            logger.debug("读取 server.properties 失败: " + e.getMessage());
            return null;
        }
    }

    /**
     * 从服务器目录名推断服务器名称
     *
     * @return 推断的服务器名称，如果无法推断则返回 null
     */
    @Nullable
    private String inferFromDirectory() {
        try {
            // 服务器根目录（plugins 的父目录）
            File serverDir = plugin.getDataFolder().getParentFile().getParentFile();
            String dirName = serverDir.getName();

            // 忽略常见的无意义目录名
            if (isGenericDirectoryName(dirName)) {
                logger.debug("目录名过于通用，不适合作为服务器名称: " + dirName);
                return null;
            }

            // 清理目录名，去除版本号等后缀
            return cleanDirectoryName(dirName);

        } catch (Exception e) {
            logger.debug("从目录名推断服务器名称失败: " + e.getMessage());
            return null;
        }
    }

    /**
     * 检查目录名是否过于通用
     *
     * @param name 目录名
     * @return true 表示过于通用
     */
    private boolean isGenericDirectoryName(@NotNull String name) {
        String lower = name.toLowerCase();
        return lower.equals("server")
                || lower.equals("minecraft")
                || lower.equals("paper")
                || lower.equals("spigot")
                || lower.equals("bukkit")
                || lower.equals(".")
                || lower.equals("..")
                || lower.isEmpty();
    }

    /**
     * 清理目录名，去除版本号等后缀
     *
     * @param name 原始目录名
     * @return 清理后的名称
     */
    @NotNull
    private String cleanDirectoryName(@NotNull String name) {
        // 去除常见的版本号后缀
        String cleaned = name.replaceAll("-?\\d+\\.\\d+.*$", "");
        // 去除前后空白
        cleaned = cleaned.trim();
        // 如果清理后为空，返回原名
        return cleaned.isEmpty() ? name : cleaned;
    }
}
