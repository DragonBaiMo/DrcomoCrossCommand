package cn.drcomo.crosscommand.proxy.command.subcommand;

import cn.drcomo.crosscommand.proxy.config.ProxyConfig;
import cn.drcomo.crosscommand.proxy.confirm.ConfirmationManager;
import cn.drcomo.crosscommand.proxy.dispatch.Dispatcher;
import cn.drcomo.crosscommand.proxy.format.ResultFormatter;
import cn.drcomo.crosscommand.proxy.lang.LangManager;
import cn.drcomo.crosscommand.proxy.macro.MacroManager;
import cn.drcomo.crosscommand.proxy.plan.ExecutionPlan;
import cn.drcomo.crosscommand.proxy.security.RateLimiter;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.proxy.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Run 子命令处理器。
 * <p>
 * 处理 /drcmd run {@code <macroName>} [args...] 命令，
 * 用于执行预设的宏命令。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class RunSubCommand {

    private static final String PERMISSION = "drcomo.crosscommand.run";
    private static final String PERMISSION_PREFIX = "drcomo.crosscommand.run.";

    private final ProxyConfig config;
    private final LangManager lang;
    private final MacroManager macroManager;
    private final ConfirmationManager confirmationManager;
    private final Dispatcher dispatcher;
    private final ResultFormatter formatter;
    private final RateLimiter rateLimiter;

    /**
     * 创建 Run 子命令处理器。
     *
     * @param config              配置管理器
     * @param lang                语言管理器
     * @param macroManager        宏命令管理器
     * @param confirmationManager 确认管理器
     * @param dispatcher          分发器
     * @param formatter           格式化器
     * @param rateLimiter         频率限制器
     */
    public RunSubCommand(@NotNull ProxyConfig config,
                         @NotNull LangManager lang,
                         @NotNull MacroManager macroManager,
                         @NotNull ConfirmationManager confirmationManager,
                         @NotNull Dispatcher dispatcher,
                         @NotNull ResultFormatter formatter,
                         @NotNull RateLimiter rateLimiter) {
        this.config = config;
        this.lang = lang;
        this.macroManager = macroManager;
        this.confirmationManager = confirmationManager;
        this.dispatcher = dispatcher;
        this.formatter = formatter;
        this.rateLimiter = rateLimiter;
    }

    /**
     * 执行命令。
     *
     * @param source 命令源
     * @param args   参数（不包含 "run"）
     */
    public void execute(@NotNull CommandSource source, @NotNull String[] args) {
        // 权限检查
        if (!source.hasPermission(PERMISSION)) {
            source.sendMessage(lang.getWithPrefix("no_permission"));
            return;
        }

        // 参数检查
        if (args.length < 1) {
            source.sendMessage(lang.getWithPrefix("cmd.run.usage"));
            return;
        }

        String macroName = args[0];

        // 宏级别权限检查
        if (!source.hasPermission(PERMISSION_PREFIX + macroName)) {
            source.sendMessage(lang.getWithPrefix("no_permission"));
            return;
        }

        // 频率限制
        String issuerId = getIssuerId(source);
        if (!rateLimiter.tryAcquire(issuerId)) {
            source.sendMessage(lang.getWithPrefix("rate_limit.exceeded"));
            return;
        }

        // 提取宏参数
        String[] macroArgs = args.length > 1 ? Arrays.copyOfRange(args, 1, args.length) : new String[0];

        // 获取执行者名称
        String senderName = getSenderName(source);

        // 构建宏执行结果
        MacroManager.MacroBuildResult buildResult = macroManager.build(macroName, macroArgs, senderName, issuerId);
        if (!buildResult.isSuccess()) {
            source.sendMessage(lang.getWithPrefix(buildResult.getErrorKey(), buildResult.getErrorArgs()));
            return;
        }

        ExecutionPlan plan = buildResult.getPlan();

        // 需要确认则进入确认流程
        if (plan.isRequireConfirm()) {
            String code = confirmationManager.create(issuerId, plan);
            formatter.sendConfirmPrompt(
                    source,
                    plan.getTargetCount(),
                    plan.getTargetsSummary(5),
                    plan.getFirstCommand(),
                    plan.getCommandCount(),
                    code,
                    confirmationManager.getTimeoutSeconds()
            );
            return;
        }

        // 直接分发
        source.sendMessage(formatter.formatDispatching(plan.getTargetCount()));
        dispatcher.dispatch(plan);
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
            // 补全宏名称
            List<String> result = new ArrayList<>();
            for (String macroName : config.getMacros().keySet()) {
                if (source.hasPermission(PERMISSION_PREFIX + macroName)) {
                    result.add(macroName);
                }
            }
            return result;
        }

        return List.of();
    }

    /**
     * 获取执行者 ID。
     *
     * @param source 命令源
     * @return 执行者 ID
     */
    private String getIssuerId(CommandSource source) {
        if (source instanceof Player) {
            return ((Player) source).getUniqueId().toString();
        }
        return "CONSOLE";
    }

    /**
     * 获取执行者名称。
     *
     * @param source 命令源
     * @return 执行者名称
     */
    private String getSenderName(CommandSource source) {
        if (source instanceof Player) {
            return ((Player) source).getUsername();
        }
        return "CONSOLE";
    }
}
