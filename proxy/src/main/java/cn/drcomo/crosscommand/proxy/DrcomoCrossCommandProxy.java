package cn.drcomo.crosscommand.proxy;

import cn.drcomo.crosscommand.proxy.command.BrigadierDrcmdCommand;
import cn.drcomo.crosscommand.proxy.command.subcommand.*;
import cn.drcomo.crosscommand.proxy.config.ProxyConfig;
import cn.drcomo.crosscommand.proxy.confirm.ConfirmationManager;
import cn.drcomo.crosscommand.proxy.dispatch.Aggregator;
import cn.drcomo.crosscommand.proxy.dispatch.Dispatcher;
import cn.drcomo.crosscommand.proxy.format.ResultFormatter;
import cn.drcomo.crosscommand.proxy.lang.LangManager;
import cn.drcomo.crosscommand.proxy.macro.MacroManager;
import cn.drcomo.crosscommand.proxy.resolve.TargetResolver;
import cn.drcomo.crosscommand.proxy.security.RateLimiter;
import cn.drcomo.crosscommand.proxy.transport.ConnectionRegistry;
import cn.drcomo.crosscommand.proxy.transport.ProxyWebSocketServer;
import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import org.slf4j.Logger;

import java.net.BindException;
import java.nio.file.Path;

/**
 * DrcomoCrossCommand Velocity 代理端主类。
 * <p>
 * 提供跨服命令执行功能，作为中枢管理多个子服的命令分发与结果聚合。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
@Plugin(
        id = "drcomocrosscommand",
        name = "DrcomoCrossCommand",
        version = "1.0.0",
        description = "跨服命令执行插件 - Velocity 代理端",
        authors = {"Drcomo"}
)
public class DrcomoCrossCommandProxy {

    private final ProxyServer proxyServer;
    private final Logger logger;
    private final Path dataDirectory;

    // 模块实例
    private ProxyConfig config;
    private LangManager lang;
    private ConnectionRegistry registry;
    private TargetResolver targetResolver;
    private MacroManager macroManager;
    private ConfirmationManager confirmationManager;
    private ResultFormatter formatter;
    private Aggregator aggregator;
    private Dispatcher dispatcher;
    private RateLimiter rateLimiter;
    private ProxyWebSocketServer wsServer;

    /**
     * 构造函数（由 Velocity 注入）。
     *
     * @param proxyServer   代理服务器实例
     * @param logger        日志记录器
     * @param dataDirectory 数据目录
     */
    @Inject
    public DrcomoCrossCommandProxy(ProxyServer proxyServer,
                                   Logger logger,
                                   @DataDirectory Path dataDirectory) {
        this.proxyServer = proxyServer;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
    }

    /**
     * 插件初始化事件处理。
     *
     * @param event 初始化事件
     */
    @Subscribe
    public void onProxyInitialize(ProxyInitializeEvent event) {
        logger.info("========================================");
        logger.info(" DrcomoCrossCommand v1.0.0");
        logger.info(" Velocity Proxy Plugin");
        logger.info("========================================");

        // 初始化配置
        config = new ProxyConfig(dataDirectory, logger);
        if (!config.load()) {
            logger.error("[Init] 配置加载失败，插件禁用");
            return;
        }

        // 初始化语言管理器
        lang = new LangManager(dataDirectory, logger);
        lang.load("zh_CN");

        // 初始化连接注册表
        registry = new ConnectionRegistry(logger);

        // 初始化目标解析器
        targetResolver = new TargetResolver(proxyServer, config, registry);

        // 初始化宏命令管理器
        macroManager = new MacroManager(config, targetResolver);

        // 初始化确认管理器
        confirmationManager = new ConfirmationManager(config, logger);

        // 初始化结果格式化器
        formatter = new ResultFormatter(config, lang);

        // 初始化聚合器
        aggregator = new Aggregator(proxyServer, formatter, logger);

        // 初始化分发器
        dispatcher = new Dispatcher(config, registry, macroManager, aggregator, logger);

        // 初始化频率限制器
        rateLimiter = new RateLimiter(config);

        // 初始化 WebSocket 服务器
        wsServer = new ProxyWebSocketServer(config, registry, aggregator, logger);
        wsServer.setTargetResolver(targetResolver);
        dispatcher.setWsServer(wsServer);
        aggregator.setRegistry(registry);

        // 启动 WebSocket 服务器
        try {
            wsServer.start();
            logger.info("[Init] WebSocket 服务器已启动: {}:{}",
                    config.getListenHost(), config.getListenPort());
        } catch (Exception e) {
            if (e.getCause() instanceof BindException) {
                logger.error("[Init] 端口 {} 已被占用，插件禁用", config.getListenPort());
            } else {
                logger.error("[Init] WebSocket 服务器启动失败: {}", e.getMessage(), e);
            }
            shutdown();
            return;
        }

        // 注册命令
        registerCommands();

        logger.info("[Init] DrcomoCrossCommand 初始化完成");
    }

    /**
     * 注册命令。
     */
    private void registerCommands() {
        // 创建子命令处理器
        SendSubCommand sendCommand = new SendSubCommand(
                config, lang, targetResolver, confirmationManager,
                dispatcher, formatter, rateLimiter);

        RunSubCommand runCommand = new RunSubCommand(
                config, lang, macroManager, confirmationManager,
                dispatcher, formatter, rateLimiter);

        ConfirmSubCommand confirmCommand = new ConfirmSubCommand(
                lang, confirmationManager, dispatcher, formatter);

        StatusSubCommand statusCommand = new StatusSubCommand(
                config, lang, registry);

        ListSubCommand listCommand = new ListSubCommand(
                config, lang, registry);

        ReloadSubCommand reloadCommand = new ReloadSubCommand(
                config, lang, rateLimiter);

        // 创建 Brigadier 命令（正确声明参数节点，避免客户端校验报错）
        BrigadierDrcmdCommand brigadierCommand = new BrigadierDrcmdCommand(
                lang, sendCommand, runCommand, confirmCommand,
                statusCommand, listCommand, reloadCommand);

        // 注册命令
        CommandManager commandManager = proxyServer.getCommandManager();
        CommandMeta meta = commandManager.metaBuilder("drcmd")
                .aliases("crosscmd", "xcmd")
                .plugin(this)
                .build();
        commandManager.register(meta, brigadierCommand.build());

        logger.info("[Init] 命令已注册: /drcmd");
    }

    /**
     * 插件关闭事件处理。
     *
     * @param event 关闭事件
     */
    @Subscribe
    public void onProxyShutdown(ProxyShutdownEvent event) {
        shutdown();
    }

    /**
     * 关闭插件。
     */
    private void shutdown() {
        logger.info("[Shutdown] 正在关闭 DrcomoCrossCommand...");

        // 关闭 WebSocket 服务器
        if (wsServer != null) {
            try {
                wsServer.shutdown(3000);
            } catch (InterruptedException e) {
                logger.warn("[Shutdown] WebSocket 服务器关闭被中断");
                Thread.currentThread().interrupt();
            }
        }

        // 关闭连接注册表
        if (registry != null) {
            registry.shutdown();
        }

        // 关闭确认管理器
        if (confirmationManager != null) {
            confirmationManager.shutdown();
        }

        // 关闭聚合器
        if (aggregator != null) {
            aggregator.shutdown();
        }

        // 关闭频率限制器
        if (rateLimiter != null) {
            rateLimiter.shutdown();
        }

        logger.info("[Shutdown] DrcomoCrossCommand 已关闭");
    }

    /**
     * 获取代理服务器实例。
     *
     * @return 代理服务器
     */
    public ProxyServer getProxyServer() {
        return proxyServer;
    }

    /**
     * 获取日志记录器。
     *
     * @return 日志记录器
     */
    public Logger getLogger() {
        return logger;
    }

    /**
     * 获取数据目录。
     *
     * @return 数据目录路径
     */
    public Path getDataDirectory() {
        return dataDirectory;
    }

    /**
     * 获取配置管理器。
     *
     * @return 配置管理器
     */
    public ProxyConfig getConfig() {
        return config;
    }

    /**
     * 获取语言管理器。
     *
     * @return 语言管理器
     */
    public LangManager getLang() {
        return lang;
    }

    /**
     * 获取连接注册表。
     *
     * @return 连接注册表
     */
    public ConnectionRegistry getRegistry() {
        return registry;
    }
}
