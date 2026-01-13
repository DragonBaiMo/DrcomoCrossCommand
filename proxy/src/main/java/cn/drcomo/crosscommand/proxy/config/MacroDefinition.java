package cn.drcomo.crosscommand.proxy.config;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * 宏命令定义。
 * <p>
 * 从配置文件中读取的宏命令定义，包含描述、目标表达式、
 * 是否需要确认以及待执行的命令列表。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class MacroDefinition {

    private final String name;
    private final String description;
    private final String target;
    private final Boolean askConfirm;
    private final List<String> commands;

    /**
     * 创建宏命令定义。
     *
     * @param name        宏名称
     * @param description 描述（用于 list 展示）
     * @param target      目标表达式
     * @param askConfirm  是否强制确认（null 表示继承全局策略）
     * @param commands    待执行命令列表
     */
    public MacroDefinition(@NotNull String name,
                           @Nullable String description,
                           @NotNull String target,
                           @Nullable Boolean askConfirm,
                           @NotNull List<String> commands) {
        this.name = Objects.requireNonNull(name, "name cannot be null");
        this.description = description != null ? description : "";
        this.target = Objects.requireNonNull(target, "target cannot be null");
        this.askConfirm = askConfirm;
        this.commands = Objects.requireNonNull(commands, "commands cannot be null");
    }

    /**
     * 获取宏名称。
     *
     * @return 宏名称
     */
    @NotNull
    public String getName() {
        return name;
    }

    /**
     * 获取描述。
     *
     * @return 描述文本
     */
    @NotNull
    public String getDescription() {
        return description;
    }

    /**
     * 获取目标表达式。
     *
     * @return 目标表达式
     */
    @NotNull
    public String getTarget() {
        return target;
    }

    /**
     * 是否强制确认。
     *
     * @return true 强制确认，false 不确认，null 继承全局策略
     */
    @Nullable
    public Boolean getAskConfirm() {
        return askConfirm;
    }

    /**
     * 获取命令列表。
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
     * 计算宏定义中使用的最大参数序号。
     * <p>
     * 扫描 target 和 commands 中的 {argN} 占位符，
     * 返回最大的 N 值。如果没有参数占位符，返回 0。
     * </p>
     *
     * @return 最大参数序号
     */
    public int getMaxArgIndex() {
        int maxIndex = 0;
        // 检查 target
        maxIndex = Math.max(maxIndex, findMaxArgIndex(target));
        // 检查所有命令
        for (String cmd : commands) {
            maxIndex = Math.max(maxIndex, findMaxArgIndex(cmd));
        }
        return maxIndex;
    }

    /**
     * 在字符串中查找最大参数序号。
     *
     * @param text 待检查的文本
     * @return 最大参数序号
     */
    private int findMaxArgIndex(String text) {
        int maxIndex = 0;
        int index = 0;
        while ((index = text.indexOf("{arg", index)) != -1) {
            int endIndex = text.indexOf("}", index);
            if (endIndex > index + 4) {
                try {
                    String numStr = text.substring(index + 4, endIndex);
                    int argNum = Integer.parseInt(numStr);
                    maxIndex = Math.max(maxIndex, argNum);
                } catch (NumberFormatException ignored) {
                    // 忽略非法格式
                }
            }
            index++;
        }
        return maxIndex;
    }

    @Override
    public String toString() {
        return "MacroDefinition{" +
                "name='" + name + '\'' +
                ", description='" + description + '\'' +
                ", target='" + target + '\'' +
                ", askConfirm=" + askConfirm +
                ", commands=" + commands +
                '}';
    }
}
