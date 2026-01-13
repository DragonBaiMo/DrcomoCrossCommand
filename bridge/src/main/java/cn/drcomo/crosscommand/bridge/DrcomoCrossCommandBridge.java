package cn.drcomo.crosscommand.bridge;

import cn.drcomo.corelib.async.AsyncTaskManager;
import cn.drcomo.corelib.config.YamlUtil;
import cn.drcomo.corelib.json.JsonUtil;
import cn.drcomo.corelib.util.DebugUtil;
import cn.drcomo.crosscommand.bridge.command.BukkitDrcmdCommand;
import cn.drcomo.crosscommand.bridge.config.BridgeConfig;
import cn.drcomo.crosscommand.bridge.execute.CommandExecutor;
import cn.drcomo.crosscommand.bridge.transport.ConnectionManager;
import cn.drcomo.crosscommand.bridge.util.ServerNameResolver;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * DrcomoCrossCommand Bridge 插件主类
 * <p>
 * 这是 Bukkit/Paper 子服端的跨服指令执行插件。
 * 负责：
 * <ul>
 *   <li>连接 Proxy 端的 WebSocket 服务</li>
 *   <li>接收并执行 Proxy 发送的命令</li>
 *   <li>回传执行结果</li>
 * </ul>
 * </p>
 *
 * @author DrComo
 * @version 1.0.0
 */
public class DrcomoCrossCommandBridge extends JavaPlugin implements Listener {

    private DebugUtil logger;
    private YamlUtil yamlUtil;
    private JsonUtil jsonUtil;
    private AsyncTaskManager asyncManager;
    private BridgeConfig config;
    private CommandExecutor commandExecutor;
    private ConnectionManager connectionManager;
    private BukkitDrcmdCommand drcmdCommand;

    @Override
    public void onEnable() {
        long startTime = System.currentTimeMillis();

        // 1. 初始化日志工具
        logger = new DebugUtil(this, DebugUtil.LogLevel.INFO);
        logger.info("============================================");
        logger.info(" DrcomoCrossCommand Bridge v" + getDescription().getVersion());
        logger.info(" 正在启动...");
        logger.info("============================================");

        // 2. 初始化 YAML 配置工具
        yamlUtil = new YamlUtil(this, logger);

        // 3. 加载并验证配置
        config = new BridgeConfig(this, yamlUtil, logger);
        String configError = config.loadAndValidate();
        if (configError != null) {
            logger.error("配置错误: " + configError);
            logger.error("插件无法启动，请检查配置文件并修正后重启服务器");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        // 4. 解析服务器名称
        ServerNameResolver nameResolver = new ServerNameResolver(this, logger);
        String serverName = nameResolver.resolve(config.getServerName());
        config.setServerName(serverName);
        logger.info("服务器名称: " + serverName);

        // 5. 初始化 JSON 工具
        jsonUtil = new JsonUtil(logger);

        // 6. 初始化异步任务管理器
        asyncManager = new AsyncTaskManager(this, logger);

        // 7. 初始化命令执行器
        commandExecutor = new CommandExecutor(this, config, logger, asyncManager);

        // 8. 初始化连接管理器
        connectionManager = new ConnectionManager(
                config,
                jsonUtil,
                logger,
                asyncManager,
                commandExecutor,
                getDescription().getVersion()
        );

        // 9. 启动连接
        connectionManager.start();

        // 10. 注册命令
        drcmdCommand = new BukkitDrcmdCommand(this, config, logger, connectionManager);
        drcmdCommand.register(getCommand("drcmd"));

        // 11. 注册玩家加入监听器（用于同步命令树）
        getServer().getPluginManager().registerEvents(this, this);

        // 12. 设置 exec_response 回调（连接建立后生效）
        connectionManager.setExecResponseCallback(drcmdCommand::onExecResponse);

        long elapsed = System.currentTimeMillis() - startTime;
        logger.info("============================================");
        logger.info(" 插件启动完成，耗时 " + elapsed + " ms");
        logger.info(" 目标 Proxy: " + config.getProxyUrl());
        logger.info(" 最大并发执行: " + config.getMaxConcurrentExec());
        logger.info("============================================");
    }

    @Override
    public void onDisable() {
        logger.info("正在关闭 DrcomoCrossCommand Bridge...");

        // 1. 停止连接管理器
        if (connectionManager != null) {
            connectionManager.stop();
        }

        // 2. 关闭命令执行器
        if (commandExecutor != null) {
            commandExecutor.shutdown();
        }

        // 3. 关闭异步任务管理器
        if (asyncManager != null) {
            asyncManager.shutdown();
        }

        // 4. 关闭配置管理器（保存脏配置）
        if (config != null) {
            config.close();
        }

        // 5. 关闭 YAML 工具
        if (yamlUtil != null) {
            yamlUtil.close();
        }

        logger.info("DrcomoCrossCommand Bridge 已关闭");
    }

    /**
     * 获取日志工具
     *
     * @return 日志工具实例
     */
    public DebugUtil getDebugUtil() {
        return logger;
    }

    /**
     * 获取配置管理器
     *
     * @return 配置管理器实例
     */
    public BridgeConfig getBridgeConfig() {
        return config;
    }

    /**
     * 获取连接管理器
     *
     * @return 连接管理器实例
     */
    public ConnectionManager getConnectionManager() {
        return connectionManager;
    }

    /**
     * 获取命令执行器
     *
     * @return 命令执行器实例
     */
    public CommandExecutor getCommandExecutor() {
        return commandExecutor;
    }

    /**
     * 玩家加入事件处理 - 同步命令树
     *
     * @param event 玩家加入事件
     */
    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (drcmdCommand != null) {
            drcmdCommand.onPlayerJoin(event.getPlayer());
        }
    }
}
