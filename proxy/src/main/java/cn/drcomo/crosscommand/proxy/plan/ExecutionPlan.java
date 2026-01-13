package cn.drcomo.crosscommand.proxy.plan;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 执行计划。
 * <p>
 * 表示一次跨服命令执行的完整计划，包含目标服务器列表、
 * 待执行命令、是否需要确认等信息。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class ExecutionPlan {

    /**
     * 执行模式枚举。
     */
    public enum Mode {
        /** 临时命令模式 */
        RAW_SEND,
        /** 宏命令模式 */
        MACRO
    }

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final AtomicInteger dailyCounter = new AtomicInteger(0);
    private static volatile String lastDate = "";

    private final String planId;
    private final String issuerId;
    private final long issuedAt;
    private final String targetExpr;
    private final List<String> targets;
    private final List<String> commands;
    private final boolean requireConfirm;
    private final String displaySummary;
    private final Mode mode;
    private final String macroName;

    /**
     * 创建执行计划。
     *
     * @param issuerId       执行者 ID（玩家 UUID 或 "CONSOLE"）
     * @param targetExpr     原始目标表达式
     * @param targets        解析后的目标服务器列表
     * @param commands       待执行命令列表
     * @param requireConfirm 是否需要二次确认
     * @param mode           执行模式
     * @param macroName      宏名称（仅 MACRO 模式）
     */
    public ExecutionPlan(@NotNull String issuerId,
                         @NotNull String targetExpr,
                         @NotNull List<String> targets,
                         @NotNull List<String> commands,
                         boolean requireConfirm,
                         @NotNull Mode mode,
                         @Nullable String macroName) {
        this.planId = generatePlanId();
        this.issuerId = issuerId;
        this.issuedAt = System.currentTimeMillis();
        this.targetExpr = targetExpr;
        this.targets = targets;
        this.commands = commands;
        this.requireConfirm = requireConfirm;
        this.mode = mode;
        this.macroName = macroName;
        this.displaySummary = buildDisplaySummary();
    }

    /**
     * 生成请求 ID。
     * <p>
     * 格式: REQ-{YYYYMMDD}-{6位序号}
     * </p>
     *
     * @return 请求 ID
     */
    private static synchronized String generatePlanId() {
        String today = LocalDate.now().format(DATE_FORMATTER);
        if (!today.equals(lastDate)) {
            lastDate = today;
            dailyCounter.set(0);
        }
        int seq = dailyCounter.incrementAndGet();
        return String.format("REQ-%s-%06d", today, seq);
    }

    /**
     * 构建显示摘要。
     *
     * @return 摘要文本
     */
    private String buildDisplaySummary() {
        StringBuilder sb = new StringBuilder();
        if (mode == Mode.MACRO && macroName != null) {
            sb.append("[Macro: ").append(macroName).append("] ");
        }
        sb.append("Target: ").append(targetExpr);
        sb.append(" (").append(targets.size()).append(" server(s))");
        if (!commands.isEmpty()) {
            sb.append(", Commands: ").append(commands.get(0));
            if (commands.size() > 1) {
                sb.append(" (+").append(commands.size() - 1).append(" more)");
            }
        }
        return sb.toString();
    }

    /**
     * 获取计划 ID。
     *
     * @return 计划唯一标识
     */
    @NotNull
    public String getPlanId() {
        return planId;
    }

    /**
     * 获取执行者 ID。
     *
     * @return 执行者标识
     */
    @NotNull
    public String getIssuerId() {
        return issuerId;
    }

    /**
     * 获取创建时间戳。
     *
     * @return 时间戳（毫秒）
     */
    public long getIssuedAt() {
        return issuedAt;
    }

    /**
     * 获取原始目标表达式。
     *
     * @return 目标表达式
     */
    @NotNull
    public String getTargetExpr() {
        return targetExpr;
    }

    /**
     * 获取目标服务器列表。
     *
     * @return 服务器名称列表
     */
    @NotNull
    public List<String> getTargets() {
        return targets;
    }

    /**
     * 获取目标数量。
     *
     * @return 目标数量
     */
    public int getTargetCount() {
        return targets.size();
    }

    /**
     * 获取待执行命令列表。
     *
     * @return 命令列表
     */
    @NotNull
    public List<String> getCommands() {
        return commands;
    }

    /**
     * 获取命令数量。
     *
     * @return 命令数量
     */
    public int getCommandCount() {
        return commands.size();
    }

    /**
     * 是否需要二次确认。
     *
     * @return true 需要确认
     */
    public boolean isRequireConfirm() {
        return requireConfirm;
    }

    /**
     * 获取显示摘要。
     *
     * @return 摘要文本
     */
    @NotNull
    public String getDisplaySummary() {
        return displaySummary;
    }

    /**
     * 获取执行模式。
     *
     * @return 执行模式
     */
    @NotNull
    public Mode getMode() {
        return mode;
    }

    /**
     * 获取宏名称（仅 MACRO 模式）。
     *
     * @return 宏名称或 null
     */
    @Nullable
    public String getMacroName() {
        return macroName;
    }

    /**
     * 获取第一条命令（用于预览）。
     *
     * @return 第一条命令或空字符串
     */
    @NotNull
    public String getFirstCommand() {
        return commands.isEmpty() ? "" : commands.get(0);
    }

    /**
     * 获取目标服务器摘要（用于确认提示）。
     *
     * @param maxDisplay 最多显示数量
     * @return 服务器摘要
     */
    @NotNull
    public String getTargetsSummary(int maxDisplay) {
        if (targets.isEmpty()) {
            return "(none)";
        }
        if (targets.size() <= maxDisplay) {
            return String.join(", ", targets);
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < maxDisplay; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(targets.get(i));
        }
        sb.append(" (+").append(targets.size() - maxDisplay).append(" more)");
        return sb.toString();
    }

    @Override
    public String toString() {
        return "ExecutionPlan{" +
                "planId='" + planId + '\'' +
                ", issuerId='" + issuerId + '\'' +
                ", targetExpr='" + targetExpr + '\'' +
                ", targets=" + targets.size() +
                ", commands=" + commands.size() +
                ", requireConfirm=" + requireConfirm +
                ", mode=" + mode +
                ", macroName='" + macroName + '\'' +
                '}';
    }
}
