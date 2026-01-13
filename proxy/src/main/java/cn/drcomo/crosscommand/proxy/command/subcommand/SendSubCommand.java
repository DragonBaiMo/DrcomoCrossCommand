package cn.drcomo.crosscommand.proxy.command.subcommand;

import cn.drcomo.crosscommand.proxy.config.ProxyConfig;
import cn.drcomo.crosscommand.proxy.confirm.ConfirmationManager;
import cn.drcomo.crosscommand.proxy.dispatch.Dispatcher;
import cn.drcomo.crosscommand.proxy.format.ResultFormatter;
import cn.drcomo.crosscommand.proxy.lang.LangManager;
import cn.drcomo.crosscommand.proxy.plan.ExecutionPlan;
import cn.drcomo.crosscommand.proxy.resolve.TargetResolver;
import cn.drcomo.crosscommand.proxy.security.RateLimiter;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.proxy.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Send 子命令处理器。
 * <p>
 * 处理 /drcmd send {@code <target>} {@code <rawCommand...>} 命令，
 * 用于临时跨服执行命令。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class SendSubCommand {

    private static final String PERMISSION = "drcomo.crosscommand.send";

    private final ProxyConfig config;
    private final LangManager lang;
    private final TargetResolver targetResolver;
    private final ConfirmationManager confirmationManager;
    private final Dispatcher dispatcher;
    private final ResultFormatter formatter;
    private final RateLimiter rateLimiter;

    /**
     * 创建 Send 子命令处理器。
     *
     * @param config              配置管理器
     * @param lang                语言管理器
     * @param targetResolver      目标解析器
     * @param confirmationManager 确认管理器
     * @param dispatcher          分发器
     * @param formatter           格式化器
     * @param rateLimiter         频率限制器
     */
    public SendSubCommand(@NotNull ProxyConfig config,
                          @NotNull LangManager lang,
                          @NotNull TargetResolver targetResolver,
                          @NotNull ConfirmationManager confirmationManager,
                          @NotNull Dispatcher dispatcher,
                          @NotNull ResultFormatter formatter,
                          @NotNull RateLimiter rateLimiter) {
        this.config = config;
        this.lang = lang;
        this.targetResolver = targetResolver;
        this.confirmationManager = confirmationManager;
        this.dispatcher = dispatcher;
        this.formatter = formatter;
        this.rateLimiter = rateLimiter;
    }

    /**
     * 执行命令。
     *
     * @param source 命令源
     * @param args   参数（不包含 "send"）
     */
    public void execute(@NotNull CommandSource source, @NotNull String[] args) {
        // 权限检查
        if (!source.hasPermission(PERMISSION)) {
            source.sendMessage(lang.getWithPrefix("no_permission"));
            return;
        }

        // 检查 Raw Send 开关
        if (!config.isAllowRawSend()) {
            source.sendMessage(lang.getWithPrefix("cmd.send.raw_disabled"));
            return;
        }

        // 参数检查
        if (args.length < 2) {
            source.sendMessage(lang.getWithPrefix("cmd.send.usage"));
            return;
        }

        // 频率限制
        String issuerId = getIssuerId(source);
        if (!rateLimiter.tryAcquire(issuerId)) {
            source.sendMessage(lang.getWithPrefix("rate_limit.exceeded"));
            return;
        }

        // 解析参数
        String targetExpr = args[0];
        String rawCommand = String.join(" ", Arrays.copyOfRange(args, 1, args.length));

        if (rawCommand.isEmpty()) {
            source.sendMessage(lang.getWithPrefix("cmd.send.empty_command"));
            return;
        }

        // 解析目标
        TargetResolver.ResolveResult resolveResult = targetResolver.resolve(targetExpr);
        if (!resolveResult.isSuccess()) {
            source.sendMessage(lang.getWithPrefix(resolveResult.getErrorKey(), resolveResult.getErrorArgs()));
            return;
        }

        // 判断是否需要确认
        boolean requireConfirm = determineRequireConfirm(resolveResult, rawCommand);

        // 构建执行计划
        ExecutionPlan plan = new ExecutionPlan(
                issuerId,
                targetExpr,
                resolveResult.getTargets(),
                new ArrayList<>(List.of(rawCommand)),
                requireConfirm,
                ExecutionPlan.Mode.RAW_SEND,
                null
        );

        // 需要确认则进入确认流程
        if (requireConfirm) {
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
            // 补全目标
            return List.of("all", "server:", "group:", "player:");
        }

        return List.of();
    }

    /**
     * 判断是否需要确认。
     *
     * @param resolveResult 解析结果
     * @param command       命令
     * @return true 需要确认
     */
    private boolean determineRequireConfirm(TargetResolver.ResolveResult resolveResult, String command) {
        // 多目标确认
        if (config.isConfirmForMultiTarget() && resolveResult.hasMultipleTargets()) {
            return true;
        }

        // 关键字确认
        return config.containsConfirmKeyword(command);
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
}
