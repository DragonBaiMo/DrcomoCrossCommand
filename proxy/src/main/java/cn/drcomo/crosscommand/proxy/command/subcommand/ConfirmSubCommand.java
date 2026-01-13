package cn.drcomo.crosscommand.proxy.command.subcommand;

import cn.drcomo.crosscommand.proxy.confirm.ConfirmationManager;
import cn.drcomo.crosscommand.proxy.dispatch.Dispatcher;
import cn.drcomo.crosscommand.proxy.format.ResultFormatter;
import cn.drcomo.crosscommand.proxy.lang.LangManager;
import cn.drcomo.crosscommand.proxy.plan.ExecutionPlan;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.proxy.Player;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Confirm 子命令处理器。
 * <p>
 * 处理 /drcmd confirm {@code <code>} 命令，
 * 用于确认待执行的操作。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class ConfirmSubCommand {

    private static final String PERMISSION = "drcomo.crosscommand.confirm";

    private final LangManager lang;
    private final ConfirmationManager confirmationManager;
    private final Dispatcher dispatcher;
    private final ResultFormatter formatter;

    /**
     * 创建 Confirm 子命令处理器。
     *
     * @param lang                语言管理器
     * @param confirmationManager 确认管理器
     * @param dispatcher          分发器
     * @param formatter           格式化器
     */
    public ConfirmSubCommand(@NotNull LangManager lang,
                             @NotNull ConfirmationManager confirmationManager,
                             @NotNull Dispatcher dispatcher,
                             @NotNull ResultFormatter formatter) {
        this.lang = lang;
        this.confirmationManager = confirmationManager;
        this.dispatcher = dispatcher;
        this.formatter = formatter;
    }

    /**
     * 执行命令。
     *
     * @param source 命令源
     * @param args   参数（不包含 "confirm"）
     */
    public void execute(@NotNull CommandSource source, @NotNull String[] args) {
        // 权限检查
        if (!source.hasPermission(PERMISSION)) {
            source.sendMessage(lang.getWithPrefix("no_permission"));
            return;
        }

        // 参数检查
        if (args.length < 1) {
            source.sendMessage(lang.getWithPrefix("cmd.confirm.usage"));
            return;
        }

        String code = args[0].toUpperCase();
        String issuerId = getIssuerId(source);

        // 消费确认码
        ConfirmationManager.ConsumeResult result = confirmationManager.consume(issuerId, code);
        if (!result.isSuccess()) {
            source.sendMessage(lang.getWithPrefix(result.getErrorKey()));
            return;
        }

        ExecutionPlan plan = result.getPlan();

        // 分发执行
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
        // 确认码不做补全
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
}
