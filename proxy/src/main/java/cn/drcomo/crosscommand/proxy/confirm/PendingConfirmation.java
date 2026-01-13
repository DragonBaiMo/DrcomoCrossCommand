package cn.drcomo.crosscommand.proxy.confirm;

import cn.drcomo.crosscommand.proxy.plan.ExecutionPlan;
import org.jetbrains.annotations.NotNull;

/**
 * 待确认记录。
 * <p>
 * 存储等待用户确认的执行计划信息。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class PendingConfirmation {

    private final String code;
    private final String issuerId;
    private final ExecutionPlan plan;
    private final long expireAt;

    /**
     * 创建待确认记录。
     *
     * @param code     确认码
     * @param issuerId 执行者 ID
     * @param plan     执行计划
     * @param expireAt 过期时间戳（毫秒）
     */
    public PendingConfirmation(@NotNull String code,
                               @NotNull String issuerId,
                               @NotNull ExecutionPlan plan,
                               long expireAt) {
        this.code = code;
        this.issuerId = issuerId;
        this.plan = plan;
        this.expireAt = expireAt;
    }

    /**
     * 获取确认码。
     *
     * @return 确认码
     */
    @NotNull
    public String getCode() {
        return code;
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
     * 获取执行计划。
     *
     * @return 执行计划
     */
    @NotNull
    public ExecutionPlan getPlan() {
        return plan;
    }

    /**
     * 获取过期时间戳。
     *
     * @return 过期时间（毫秒）
     */
    public long getExpireAt() {
        return expireAt;
    }

    /**
     * 检查是否已过期。
     *
     * @return true 已过期
     */
    public boolean isExpired() {
        return System.currentTimeMillis() > expireAt;
    }

    /**
     * 检查执行者是否匹配。
     *
     * @param issuerId 要检查的执行者 ID
     * @return true 匹配
     */
    public boolean matchesIssuer(@NotNull String issuerId) {
        return this.issuerId.equals(issuerId);
    }

    @Override
    public String toString() {
        return "PendingConfirmation{" +
                "code='" + code + '\'' +
                ", issuerId='" + issuerId + '\'' +
                ", planId='" + plan.getPlanId() + '\'' +
                ", expireAt=" + expireAt +
                '}';
    }
}
