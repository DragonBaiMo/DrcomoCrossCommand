package cn.drcomo.crosscommand.bridge.command;

import cn.drcomo.corelib.util.DebugUtil;
import cn.drcomo.crosscommand.bridge.config.BridgeConfig;
import cn.drcomo.crosscommand.bridge.protocol.ExecRequestMessage;
import cn.drcomo.crosscommand.bridge.protocol.ExecResponseMessage;
import cn.drcomo.crosscommand.bridge.transport.ConnectionManager;
import cn.drcomo.crosscommand.bridge.transport.BridgeWebSocketClient;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.CommandDispatcher;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bukkit 端 /drcmd 命令处理器
 * <p>
 * 支持格式：
 * /drcmd <command...>          - 在当前服执行
 * /drcmd <target> <command...> - 在指定目标执行
 * </p>
 * <p>
 * 注意：此命令处理器会尝试修复 Paper 服务器的 Brigadier 同步问题。
 * 如果仍有问题，可在 paper.yml 中设置 send-full-pos-for-hard-colliding-entities: false
 * 或在 spigot.yml 中禁用 Brigadier 同步。
 * </p>
 */
public class BukkitDrcmdCommand implements CommandExecutor, TabCompleter {

    private static final String PREFIX = ChatColor.GOLD + "[DrCMD] " + ChatColor.RESET;
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final AtomicInteger requestCounter = new AtomicInteger(0);
    private static volatile String lastDate = "";

    private final JavaPlugin plugin;
    private final BridgeConfig config;
    private final DebugUtil logger;
    private final ConnectionManager connectionManager;

    /** 等待响应的请求 */
    private final Map<String, PendingRequest> pendingRequests = new ConcurrentHashMap<>();

    public BukkitDrcmdCommand(@NotNull JavaPlugin plugin,
                               @NotNull BridgeConfig config,
                               @NotNull DebugUtil logger,
                               @NotNull ConnectionManager connectionManager) {
        this.plugin = plugin;
        this.config = config;
        this.logger = logger;
        this.connectionManager = connectionManager;
    }

    /**
     * 注册命令并修复 Brigadier 同步问题。
     *
     * @param command 命令对象
     */
    public void register(PluginCommand command) {
        if (command == null) {
            logger.error("无法注册命令：命令对象为空");
            return;
        }

        command.setExecutor(this);
        command.setTabCompleter(this);

        // 延迟 20 ticks（1秒）后注册 Brigadier 节点，确保服务器完全启动
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            try {
                registerBrigadierNode(command.getName());
                for (String alias : command.getAliases()) {
                    registerBrigadierNode(alias);
                }
                logger.info("Brigadier 命令节点注册完成");

                // 强制同步命令树到所有在线玩家
                syncCommandsToOnlinePlayers();
            } catch (Exception e) {
                logger.warn("Brigadier 注册失败: " + e.getMessage());
            }
        }, 20L);
    }

    /**
     * 强制同步命令树到所有在线玩家。
     */
    private void syncCommandsToOnlinePlayers() {
        try {
            for (Player player : Bukkit.getOnlinePlayers()) {
                player.updateCommands();
            }
            logger.debug("已同步命令树到 " + Bukkit.getOnlinePlayers().size() + " 个在线玩家");
        } catch (Exception e) {
            logger.debug("命令树同步失败: " + e.getMessage());
        }
    }

    /**
     * 玩家加入时同步命令树。
     * 需要在插件主类中注册此监听器。
     *
     * @param player 加入的玩家
     */
    public void onPlayerJoin(Player player) {
        // 延迟 5 ticks 确保玩家完全加入
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            try {
                player.updateCommands();
            } catch (Exception ignored) {
            }
        }, 5L);
    }

    /**
     * 为命令注册 Brigadier 节点：/name <greedy>
     */
    private void registerBrigadierNode(String name) {
        try {
            Object craftServer = Bukkit.getServer();
            // Paper 提供 getServer().getCommandDispatcher() -> getDispatcher()
            Method getCommandDispatcher;
            Object commandDispatcher;
            try {
                getCommandDispatcher = craftServer.getClass().getMethod("getCommandDispatcher");
                commandDispatcher = getCommandDispatcher.invoke(craftServer);
            } catch (NoSuchMethodException e) {
                return; // 非 Paper
            }

            if (commandDispatcher == null) return;

            Method getDispatcher;
            Object brigadier;
            try {
                getDispatcher = commandDispatcher.getClass().getMethod("getDispatcher");
                brigadier = getDispatcher.invoke(commandDispatcher);
            } catch (NoSuchMethodException e) {
                return;
            }
            if (brigadier == null) return;

            @SuppressWarnings("unchecked")
            CommandDispatcher<Object> dispatcher = (CommandDispatcher<Object>) brigadier;

            // 先移除旧节点（Paper 自动创建的无参数节点）
            dispatcher.getRoot().getChildren().removeIf(node -> node.getName().equals(name));

            // 构建新节点：literal name -> greedy string
            LiteralArgumentBuilder<Object> root = LiteralArgumentBuilder.literal(name)
                    .then(RequiredArgumentBuilder.argument("args", StringArgumentType.greedyString())
                            .executes(ctx -> 0))
                    .executes(ctx -> 0);

            dispatcher.getRoot().addChild(root.build());
            logger.debug("Brigadier 节点已注册: /" + name + " <...>");
        } catch (Exception e) {
            logger.debug("Brigadier 节点注册失败: " + e.getMessage());
        }
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        // 始终返回 true，避免 Bukkit 显示 usage
        try {
            executeCommand(sender, args);
        } catch (Exception e) {
            sender.sendMessage(PREFIX + ChatColor.RED + "命令执行出错: " + e.getMessage());
            logger.error("命令执行异常", e);
        }
        return true;
    }

    /**
     * 实际执行命令逻辑。
     */
    private void executeCommand(CommandSender sender, String[] args) {
        if (args.length == 0) {
            showHelp(sender);
            return;
        }

        // 检查连接状态
        if (!connectionManager.isReady()) {
            sender.sendMessage(PREFIX + ChatColor.RED + "未连接到 Proxy，无法执行跨服命令");
            return;
        }

        // 解析参数：判断第一个参数是否为目标表达式
        String targetExpr;
        String[] cmdParts;

        if (isTargetExpression(args[0])) {
            // 第一个参数是目标
            if (args.length < 2) {
                sender.sendMessage(PREFIX + ChatColor.RED + "请指定要执行的命令");
                return;
            }
            targetExpr = args[0];
            cmdParts = Arrays.copyOfRange(args, 1, args.length);
        } else {
            // 默认目标为当前服
            targetExpr = config.getServerName();
            cmdParts = args;
        }

        // 拼接命令
        String commandStr = String.join(" ", cmdParts);

        // 生成请求 ID
        String requestId = generateRequestId();

        // 获取执行者信息
        String issuerId;
        String issuerName;
        if (sender instanceof Player) {
            Player player = (Player) sender;
            issuerId = player.getUniqueId().toString();
            issuerName = player.getName();
        } else {
            issuerId = "CONSOLE";
            issuerName = "Console";
        }

        // 构造请求
        ExecRequestMessage request = new ExecRequestMessage(
                requestId,
                issuerId,
                issuerName,
                targetExpr,
                Collections.singletonList(commandStr)
        );

        // 注册等待响应
        PendingRequest pending = new PendingRequest(sender, System.currentTimeMillis());
        pendingRequests.put(requestId, pending);

        // 发送请求
        BridgeWebSocketClient client = connectionManager.getClient();
        if (client != null && client.isOpen()) {
            client.sendExecRequest(request);
            sender.sendMessage(PREFIX + ChatColor.YELLOW + "正在执行: " + ChatColor.WHITE + commandStr);
            sender.sendMessage(PREFIX + ChatColor.GRAY + "目标: " + targetExpr + " | ID: " + requestId);

            // 设置超时清理
            plugin.getServer().getScheduler().runTaskLaterAsynchronously(plugin, () -> {
                PendingRequest removed = pendingRequests.remove(requestId);
                if (removed != null) {
                    plugin.getServer().getScheduler().runTask(plugin, () -> {
                        removed.sender.sendMessage(PREFIX + ChatColor.RED + "请求超时: " + requestId);
                    });
                }
            }, 20L * 30); // 30 秒超时
        } else {
            pendingRequests.remove(requestId);
            sender.sendMessage(PREFIX + ChatColor.RED + "连接已断开，无法发送请求");
        }
    }

    /**
     * 处理 exec_response 回调。
     */
    public void onExecResponse(ExecResponseMessage response) {
        PendingRequest pending = pendingRequests.remove(response.getRequestId());
        if (pending == null) {
            logger.debug("收到未知 requestId 的 exec_response: " + response.getRequestId());
            return;
        }

        // 在主线程发送消息
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            CommandSender sender = pending.sender;

            if (response.isOk()) {
                sender.sendMessage(PREFIX + ChatColor.GREEN + "执行成功 [" + response.getRequestId() + "]");
            } else {
                sender.sendMessage(PREFIX + ChatColor.RED + "执行失败: " + response.getErrorMessage());
            }

            // 显示每个目标的结果
            if (response.getResults() != null && !response.getResults().isEmpty()) {
                for (ExecResponseMessage.ResultItem item : response.getResults()) {
                    String status = item.isOk() ? ChatColor.GREEN + "✓" : ChatColor.RED + "✗";
                    sender.sendMessage(PREFIX + ChatColor.GRAY + "  " + item.getServerName() + ": " + status);

                    // 显示输出
                    if (item.getOutputTail() != null && !item.getOutputTail().isEmpty()) {
                        for (String line : item.getOutputTail()) {
                            sender.sendMessage(ChatColor.GRAY + "    " + line);
                        }
                    }

                    // 显示错误
                    if (!item.isOk() && item.getErrorMessage() != null && !item.getErrorMessage().isEmpty()) {
                        sender.sendMessage(ChatColor.RED + "    错误: " + item.getErrorMessage());
                    }
                }
            }
        });
    }

    /**
     * 判断是否为目标表达式。
     */
    private boolean isTargetExpression(String arg) {
        String lower = arg.toLowerCase();
        return lower.equals("all")
                || lower.startsWith("server:")
                || lower.startsWith("group:")
                || lower.startsWith("player:");
    }

    /**
     * 生成请求 ID。
     */
    private static synchronized String generateRequestId() {
        String today = LocalDate.now().format(DATE_FORMATTER);
        if (!today.equals(lastDate)) {
            lastDate = today;
            requestCounter.set(0);
        }
        int seq = requestCounter.incrementAndGet();
        return String.format("BRG-%s-%06d", today, seq);
    }

    /**
     * 显示帮助。
     */
    private void showHelp(CommandSender sender) {
        sender.sendMessage(PREFIX + ChatColor.YELLOW + "跨服命令执行");
        sender.sendMessage(ChatColor.GRAY + "用法:");
        sender.sendMessage(ChatColor.WHITE + "  /drcmd <命令>" + ChatColor.GRAY + " - 在当前服执行");
        sender.sendMessage(ChatColor.WHITE + "  /drcmd <目标> <命令>" + ChatColor.GRAY + " - 在指定目标执行");
        sender.sendMessage(ChatColor.GRAY + "目标格式:");
        sender.sendMessage(ChatColor.WHITE + "  all" + ChatColor.GRAY + " - 全部已连接服务器");
        sender.sendMessage(ChatColor.WHITE + "  server:<名称>" + ChatColor.GRAY + " - 指定服务器");
        sender.sendMessage(ChatColor.WHITE + "  group:<名称>" + ChatColor.GRAY + " - 指定分组");
        sender.sendMessage(ChatColor.WHITE + "  player:<名称>" + ChatColor.GRAY + " - 玩家所在服务器");
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                 @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1) {
            // 第一个参数：目标表达式或命令
            List<String> suggestions = new ArrayList<>();
            String prefix = args[0].toLowerCase();

            // 目标建议
            if ("all".startsWith(prefix)) suggestions.add("all");
            if ("server:".startsWith(prefix)) suggestions.add("server:");
            if ("group:".startsWith(prefix)) suggestions.add("group:");
            if ("player:".startsWith(prefix)) suggestions.add("player:");

            return suggestions;
        }

        return Collections.emptyList();
    }

    /**
     * 等待中的请求。
     */
    private static class PendingRequest {
        final CommandSender sender;
        final long createdAt;

        PendingRequest(CommandSender sender, long createdAt) {
            this.sender = sender;
            this.createdAt = createdAt;
        }
    }
}
