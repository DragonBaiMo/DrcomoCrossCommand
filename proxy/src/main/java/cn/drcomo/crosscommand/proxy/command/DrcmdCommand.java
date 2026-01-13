package cn.drcomo.crosscommand.proxy.command;

import cn.drcomo.crosscommand.proxy.command.subcommand.*;
import cn.drcomo.crosscommand.proxy.lang.LangManager;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Drcmd 主命令处理器。
 * <p>
 * 处理 /drcmd 命令及其所有子命令的路由。
 * 实现 Velocity 的 SimpleCommand 接口。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class DrcmdCommand implements SimpleCommand {

    private static final String PERMISSION = "drcomo.crosscommand.use";

    private final LangManager lang;
    private final SendSubCommand sendCommand;
    private final RunSubCommand runCommand;
    private final ConfirmSubCommand confirmCommand;
    private final StatusSubCommand statusCommand;
    private final ListSubCommand listCommand;
    private final ReloadSubCommand reloadCommand;

    /**
     * 创建 Drcmd 命令处理器。
     *
     * @param lang           语言管理器
     * @param sendCommand    Send 子命令
     * @param runCommand     Run 子命令
     * @param confirmCommand Confirm 子命令
     * @param statusCommand  Status 子命令
     * @param listCommand    List 子命令
     * @param reloadCommand  Reload 子命令
     */
    public DrcmdCommand(@NotNull LangManager lang,
                        @NotNull SendSubCommand sendCommand,
                        @NotNull RunSubCommand runCommand,
                        @NotNull ConfirmSubCommand confirmCommand,
                        @NotNull StatusSubCommand statusCommand,
                        @NotNull ListSubCommand listCommand,
                        @NotNull ReloadSubCommand reloadCommand) {
        this.lang = lang;
        this.sendCommand = sendCommand;
        this.runCommand = runCommand;
        this.confirmCommand = confirmCommand;
        this.statusCommand = statusCommand;
        this.listCommand = listCommand;
        this.reloadCommand = reloadCommand;
    }

    @Override
    public void execute(Invocation invocation) {
        CommandSource source = invocation.source();
        String[] args = invocation.arguments();

        // 基础权限检查
        if (!source.hasPermission(PERMISSION)) {
            source.sendMessage(lang.getWithPrefix("no_permission"));
            return;
        }

        // 无参数时显示帮助
        if (args.length == 0) {
            showHelp(source);
            return;
        }

        // 路由子命令
        String subCommand = args[0].toLowerCase();
        String[] subArgs = args.length > 1 ? Arrays.copyOfRange(args, 1, args.length) : new String[0];

        switch (subCommand) {
            case "send":
                sendCommand.execute(source, subArgs);
                break;
            case "run":
                runCommand.execute(source, subArgs);
                break;
            case "confirm":
                confirmCommand.execute(source, subArgs);
                break;
            case "status":
                statusCommand.execute(source, subArgs);
                break;
            case "list":
                listCommand.execute(source, subArgs);
                break;
            case "reload":
                reloadCommand.execute(source, subArgs);
                break;
            case "help":
                showHelp(source);
                break;
            default:
                source.sendMessage(lang.getWithPrefix("unknown_error"));
                showHelp(source);
                break;
        }
    }

    @Override
    public CompletableFuture<List<String>> suggestAsync(Invocation invocation) {
        return CompletableFuture.supplyAsync(() -> getSuggestions(invocation));
    }

    /**
     * 提供 Tab 补全。
     *
     * @param invocation 调用信息
     * @return 补全列表
     */
    private List<String> getSuggestions(Invocation invocation) {
        CommandSource source = invocation.source();
        String[] args = invocation.arguments();

        if (!source.hasPermission(PERMISSION)) {
            return List.of();
        }

        if (args.length <= 1) {
            // 补全子命令
            List<String> subCommands = new ArrayList<>();
            subCommands.add("send");
            subCommands.add("run");
            subCommands.add("confirm");
            subCommands.add("status");
            subCommands.add("list");
            subCommands.add("reload");
            subCommands.add("help");

            if (args.length == 0) {
                return subCommands;
            }

            String prefix = args[0].toLowerCase();
            List<String> filtered = new ArrayList<>();
            for (String cmd : subCommands) {
                if (cmd.startsWith(prefix)) {
                    filtered.add(cmd);
                }
            }
            return filtered;
        }

        // 子命令补全
        String subCommand = args[0].toLowerCase();
        String[] subArgs = Arrays.copyOfRange(args, 1, args.length);

        switch (subCommand) {
            case "send":
                return filterSuggestions(sendCommand.suggest(source, subArgs), subArgs);
            case "run":
                return filterSuggestions(runCommand.suggest(source, subArgs), subArgs);
            case "confirm":
                return filterSuggestions(confirmCommand.suggest(source, subArgs), subArgs);
            case "status":
                return filterSuggestions(statusCommand.suggest(source, subArgs), subArgs);
            case "list":
                return filterSuggestions(listCommand.suggest(source, subArgs), subArgs);
            case "reload":
                return filterSuggestions(reloadCommand.suggest(source, subArgs), subArgs);
            default:
                return List.of();
        }
    }

    /**
     * 根据当前输入过滤补全建议。
     *
     * @param suggestions 原始建议
     * @param args        当前参数
     * @return 过滤后的建议
     */
    private List<String> filterSuggestions(List<String> suggestions, String[] args) {
        if (args.length == 0 || suggestions.isEmpty()) {
            return suggestions;
        }

        String prefix = args[args.length - 1].toLowerCase();
        List<String> filtered = new ArrayList<>();
        for (String suggestion : suggestions) {
            if (suggestion.toLowerCase().startsWith(prefix)) {
                filtered.add(suggestion);
            }
        }
        return filtered;
    }

    /**
     * 显示帮助信息。
     *
     * @param source 命令源
     */
    private void showHelp(CommandSource source) {
        source.sendMessage(lang.get("help.header"));
        source.sendMessage(lang.get("help.send"));
        source.sendMessage(lang.get("help.run"));
        source.sendMessage(lang.get("help.confirm"));
        source.sendMessage(lang.get("help.status"));
        source.sendMessage(lang.get("help.list"));
        source.sendMessage(lang.get("help.reload"));
    }

    @Override
    public boolean hasPermission(Invocation invocation) {
        return invocation.source().hasPermission(PERMISSION);
    }
}
