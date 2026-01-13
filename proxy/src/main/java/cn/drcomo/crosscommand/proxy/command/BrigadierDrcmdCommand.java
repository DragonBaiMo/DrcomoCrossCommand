package cn.drcomo.crosscommand.proxy.command;

import cn.drcomo.crosscommand.proxy.command.subcommand.*;
import cn.drcomo.crosscommand.proxy.lang.LangManager;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.velocitypowered.api.command.BrigadierCommand;
import com.velocitypowered.api.command.CommandSource;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;

/**
 * Drcmd 主命令处理器（Brigadier 版本）。
 * <p>
 * 使用 Brigadier 正确声明命令参数节点，避免客户端 Brigadier 校验报错。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public final class BrigadierDrcmdCommand {

    private static final String PERMISSION = "drcomo.crosscommand.use";

    private final LangManager lang;
    private final SendSubCommand sendCommand;
    private final RunSubCommand runCommand;
    private final ConfirmSubCommand confirmCommand;
    private final StatusSubCommand statusCommand;
    private final ListSubCommand listCommand;
    private final ReloadSubCommand reloadCommand;

    /**
     * 创建 Brigadier Drcmd 命令处理器。
     *
     * @param lang           语言管理器
     * @param sendCommand    Send 子命令
     * @param runCommand     Run 子命令
     * @param confirmCommand Confirm 子命令
     * @param statusCommand  Status 子命令
     * @param listCommand    List 子命令
     * @param reloadCommand  Reload 子命令
     */
    public BrigadierDrcmdCommand(@NotNull LangManager lang,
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

    /**
     * 构建 BrigadierCommand。
     *
     * @return BrigadierCommand 实例
     */
    public BrigadierCommand build() {
        LiteralCommandNode<CommandSource> node = LiteralArgumentBuilder
                .<CommandSource>literal("drcmd")
                .requires(source -> source.hasPermission(PERMISSION))
                // /drcmd (无参数) -> 显示帮助
                .executes(ctx -> {
                    showHelp(ctx.getSource());
                    return 1;
                })
                // /drcmd send <target> <command...>
                .then(LiteralArgumentBuilder.<CommandSource>literal("send")
                        .then(RequiredArgumentBuilder.<CommandSource, String>argument("target", StringArgumentType.word())
                                .then(RequiredArgumentBuilder.<CommandSource, String>argument("command", StringArgumentType.greedyString())
                                        .executes(ctx -> {
                                            String target = StringArgumentType.getString(ctx, "target");
                                            String command = StringArgumentType.getString(ctx, "command");
                                            sendCommand.execute(ctx.getSource(), new String[]{target, command});
                                            return 1;
                                        })
                                )
                                // /drcmd send <target> (无命令) -> 用法提示
                                .executes(ctx -> {
                                    sendCommand.execute(ctx.getSource(), new String[]{StringArgumentType.getString(ctx, "target")});
                                    return 1;
                                })
                        )
                        // /drcmd send (无参数) -> 用法提示
                        .executes(ctx -> {
                            sendCommand.execute(ctx.getSource(), new String[0]);
                            return 1;
                        })
                )
                // /drcmd run <macro> [args...]
                .then(LiteralArgumentBuilder.<CommandSource>literal("run")
                        .then(RequiredArgumentBuilder.<CommandSource, String>argument("macro", StringArgumentType.word())
                                .then(RequiredArgumentBuilder.<CommandSource, String>argument("args", StringArgumentType.greedyString())
                                        .executes(ctx -> {
                                            String macro = StringArgumentType.getString(ctx, "macro");
                                            String argsStr = StringArgumentType.getString(ctx, "args");
                                            String[] macroArgs = argsStr.isEmpty() ? new String[0] : argsStr.split(" ");
                                            String[] fullArgs = new String[macroArgs.length + 1];
                                            fullArgs[0] = macro;
                                            System.arraycopy(macroArgs, 0, fullArgs, 1, macroArgs.length);
                                            runCommand.execute(ctx.getSource(), fullArgs);
                                            return 1;
                                        })
                                )
                                // /drcmd run <macro> (无额外参数)
                                .executes(ctx -> {
                                    String macro = StringArgumentType.getString(ctx, "macro");
                                    runCommand.execute(ctx.getSource(), new String[]{macro});
                                    return 1;
                                })
                        )
                        // /drcmd run (无参数) -> 用法提示
                        .executes(ctx -> {
                            runCommand.execute(ctx.getSource(), new String[0]);
                            return 1;
                        })
                )
                // /drcmd confirm <code>
                .then(LiteralArgumentBuilder.<CommandSource>literal("confirm")
                        .then(RequiredArgumentBuilder.<CommandSource, String>argument("code", StringArgumentType.word())
                                .executes(ctx -> {
                                    String code = StringArgumentType.getString(ctx, "code");
                                    confirmCommand.execute(ctx.getSource(), new String[]{code});
                                    return 1;
                                })
                        )
                        .executes(ctx -> {
                            confirmCommand.execute(ctx.getSource(), new String[0]);
                            return 1;
                        })
                )
                // /drcmd status
                .then(LiteralArgumentBuilder.<CommandSource>literal("status")
                        .executes(ctx -> {
                            statusCommand.execute(ctx.getSource(), new String[0]);
                            return 1;
                        })
                )
                // /drcmd list <type>
                .then(LiteralArgumentBuilder.<CommandSource>literal("list")
                        .then(RequiredArgumentBuilder.<CommandSource, String>argument("type", StringArgumentType.word())
                                .executes(ctx -> {
                                    String type = StringArgumentType.getString(ctx, "type");
                                    listCommand.execute(ctx.getSource(), new String[]{type});
                                    return 1;
                                })
                        )
                        .executes(ctx -> {
                            listCommand.execute(ctx.getSource(), new String[0]);
                            return 1;
                        })
                )
                // /drcmd reload
                .then(LiteralArgumentBuilder.<CommandSource>literal("reload")
                        .executes(ctx -> {
                            reloadCommand.execute(ctx.getSource(), new String[0]);
                            return 1;
                        })
                )
                // /drcmd help
                .then(LiteralArgumentBuilder.<CommandSource>literal("help")
                        .executes(ctx -> {
                            showHelp(ctx.getSource());
                            return 1;
                        })
                )
                .build();

        return new BrigadierCommand(node);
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
}
