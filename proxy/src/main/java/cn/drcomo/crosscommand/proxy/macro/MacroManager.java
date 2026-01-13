package cn.drcomo.crosscommand.proxy.macro;

import cn.drcomo.crosscommand.proxy.config.MacroDefinition;
import cn.drcomo.crosscommand.proxy.config.ProxyConfig;
import cn.drcomo.crosscommand.proxy.plan.ExecutionPlan;
import cn.drcomo.crosscommand.proxy.resolve.TargetResolver;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 宏命令管理器。
 * <p>
 * 负责管理和执行预设的宏命令，支持参数占位符替换。
 * 占位符支持：
 * <ul>
 *     <li>{@code {arg1}, {arg2}, ...} - 用户传入的参数</li>
 *     <li>{@code {sender}} - 执行者名称</li>
 *     <li>{@code {server}} - 目标服务器名称（分发时替换）</li>
 * </ul>
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class MacroManager {

    private final ProxyConfig config;
    private final TargetResolver targetResolver;

    /**
     * 创建宏命令管理器。
     *
     * @param config         配置管理器
     * @param targetResolver 目标解析器
     */
    public MacroManager(@NotNull ProxyConfig config, @NotNull TargetResolver targetResolver) {
        this.config = config;
        this.targetResolver = targetResolver;
    }

    /**
     * 获取宏命令定义。
     *
     * @param macroName 宏名称
     * @return 宏定义，不存在返回 null
     */
    @Nullable
    public MacroDefinition getMacro(@NotNull String macroName) {
        return config.getMacro(macroName);
    }

    /**
     * 检查宏命令是否存在。
     *
     * @param macroName 宏名称
     * @return true 存在
     */
    public boolean exists(@NotNull String macroName) {
        return config.getMacro(macroName) != null;
    }

    /**
     * 构建宏命令执行结果。
     *
     * @param macroName  宏名称
     * @param args       用户传入参数
     * @param senderName 执行者名称
     * @param issuerId   执行者 ID
     * @return 构建结果
     */
    @NotNull
    public MacroBuildResult build(@NotNull String macroName,
                                  @NotNull String[] args,
                                  @NotNull String senderName,
                                  @NotNull String issuerId) {
        // 获取宏定义
        MacroDefinition macro = getMacro(macroName);
        if (macro == null) {
            return MacroBuildResult.failure("cmd.run.macro_not_found", "macro", macroName);
        }

        // 校验参数数量
        int requiredArgs = macro.getMaxArgIndex();
        if (args.length < requiredArgs) {
            return MacroBuildResult.failure("cmd.run.arg_missing",
                    "arg", "arg" + (args.length + 1),
                    "count", requiredArgs);
        }

        // 替换目标表达式中的占位符
        String targetExpr = replacePlaceholders(macro.getTarget(), args, senderName, null);

        // 解析目标
        TargetResolver.ResolveResult resolveResult = targetResolver.resolve(targetExpr);
        if (!resolveResult.isSuccess()) {
            return MacroBuildResult.failure(resolveResult.getErrorKey(), resolveResult.getErrorArgs());
        }

        // 替换命令中的占位符（{server} 在分发时替换）
        List<String> commands = new ArrayList<>();
        for (String cmd : macro.getCommands()) {
            commands.add(replacePlaceholders(cmd, args, senderName, null));
        }

        // 判断是否需要确认
        boolean requireConfirm = determineRequireConfirm(macro, resolveResult, commands);

        // 构建执行计划
        ExecutionPlan plan = new ExecutionPlan(
                issuerId,
                targetExpr,
                resolveResult.getTargets(),
                commands,
                requireConfirm,
                ExecutionPlan.Mode.MACRO,
                macroName
        );

        return MacroBuildResult.success(plan, resolveResult.getDisconnectedTargets());
    }

    /**
     * 替换占位符。
     *
     * @param text       原始文本
     * @param args       用户参数
     * @param senderName 执行者名称
     * @param serverName 服务器名称（可为 null）
     * @return 替换后的文本
     */
    @NotNull
    public String replacePlaceholders(@NotNull String text,
                                      @NotNull String[] args,
                                      @NotNull String senderName,
                                      @Nullable String serverName) {
        String result = text;

        // 替换 {argN}
        for (int i = 0; i < args.length; i++) {
            result = result.replace("{arg" + (i + 1) + "}", args[i]);
        }

        // 替换 {sender}
        result = result.replace("{sender}", senderName);

        // 替换 {server}
        if (serverName != null) {
            result = result.replace("{server}", serverName);
        }

        return result;
    }

    /**
     * 为指定服务器替换命令中的 {server} 占位符。
     *
     * @param commands   原始命令列表
     * @param serverName 服务器名称
     * @return 替换后的命令列表
     */
    @NotNull
    public List<String> expandServerPlaceholder(@NotNull List<String> commands,
                                                @NotNull String serverName) {
        List<String> result = new ArrayList<>(commands.size());
        for (String cmd : commands) {
            result.add(cmd.replace("{server}", serverName));
        }
        return result;
    }

    /**
     * 判断是否需要确认。
     *
     * @param macro         宏定义
     * @param resolveResult 解析结果
     * @param commands      命令列表
     * @return true 需要确认
     */
    private boolean determineRequireConfirm(MacroDefinition macro,
                                            TargetResolver.ResolveResult resolveResult,
                                            List<String> commands) {
        // 宏强制确认
        if (macro.getAskConfirm() != null && macro.getAskConfirm()) {
            return true;
        }

        // 多目标确认
        if (config.isConfirmForMultiTarget() && resolveResult.hasMultipleTargets()) {
            return true;
        }

        // 关键字确认
        for (String cmd : commands) {
            if (config.containsConfirmKeyword(cmd)) {
                return true;
            }
        }

        return false;
    }

    /**
     * 宏命令构建结果。
     */
    public static class MacroBuildResult {

        private final boolean success;
        private final ExecutionPlan plan;
        private final List<String> disconnectedTargets;
        private final String errorKey;
        private final Object[] errorArgs;

        private MacroBuildResult(boolean success,
                                 ExecutionPlan plan,
                                 List<String> disconnectedTargets,
                                 String errorKey,
                                 Object[] errorArgs) {
            this.success = success;
            this.plan = plan;
            this.disconnectedTargets = disconnectedTargets;
            this.errorKey = errorKey;
            this.errorArgs = errorArgs;
        }

        /**
         * 创建成功结果。
         *
         * @param plan                执行计划
         * @param disconnectedTargets 未连接的目标
         * @return 成功结果
         */
        public static MacroBuildResult success(@NotNull ExecutionPlan plan,
                                               @Nullable List<String> disconnectedTargets) {
            return new MacroBuildResult(true, plan, disconnectedTargets, null, null);
        }

        /**
         * 创建失败结果。
         *
         * @param errorKey  错误消息键
         * @param errorArgs 错误参数
         * @return 失败结果
         */
        public static MacroBuildResult failure(@NotNull String errorKey, Object... errorArgs) {
            return new MacroBuildResult(false, null, null, errorKey, errorArgs);
        }

        /**
         * 是否构建成功。
         *
         * @return true 成功
         */
        public boolean isSuccess() {
            return success;
        }

        /**
         * 获取执行计划。
         *
         * @return 执行计划
         */
        @Nullable
        public ExecutionPlan getPlan() {
            return plan;
        }

        /**
         * 获取未连接的目标列表。
         *
         * @return 未连接目标列表
         */
        @Nullable
        public List<String> getDisconnectedTargets() {
            return disconnectedTargets;
        }

        /**
         * 获取错误消息键。
         *
         * @return 错误键
         */
        public String getErrorKey() {
            return errorKey;
        }

        /**
         * 获取错误参数。
         *
         * @return 参数数组
         */
        public Object[] getErrorArgs() {
            return errorArgs;
        }
    }
}
