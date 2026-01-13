package cn.drcomo.crosscommand.proxy.dispatch;

import cn.drcomo.crosscommand.proxy.plan.ExecutionPlan;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 聚合状态。
 * <p>
 * 跟踪一次跨服执行请求的所有目标服务器的结果收集状态。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class AggregationState {

    private final String requestId;
    private final String issuerId;
    private final ExecutionPlan plan;
    private final List<String> targets;
    private final Map<String, ResultItem> results;
    private final long deadlineAt;
    private final AtomicInteger completedCount;
    private final AtomicBoolean finalized;
    private final long createdAt;

    /** 来源 Bridge 服务器名（非空表示来自 Bridge 的 exec_request） */
    private volatile String sourceBridgeName;

    /**
     * 创建聚合状态。
     *
     * @param requestId  请求 ID
     * @param issuerId   执行者 ID
     * @param plan       执行计划
     * @param deadlineAt 截止时间
     */
    public AggregationState(@NotNull String requestId,
                            @NotNull String issuerId,
                            @NotNull ExecutionPlan plan,
                            long deadlineAt) {
        this.requestId = requestId;
        this.issuerId = issuerId;
        this.plan = plan;
        this.targets = plan.getTargets();
        this.results = new ConcurrentHashMap<>();
        this.deadlineAt = deadlineAt;
        this.completedCount = new AtomicInteger(0);
        this.finalized = new AtomicBoolean(false);
        this.createdAt = System.currentTimeMillis();
    }

    /**
     * 获取请求 ID。
     *
     * @return 请求 ID
     */
    @NotNull
    public String getRequestId() {
        return requestId;
    }

    /**
     * 获取执行者 ID。
     *
     * @return 执行者 ID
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
     * 获取目标列表。
     *
     * @return 目标服务器列表
     */
    @NotNull
    public List<String> getTargets() {
        return targets;
    }

    /**
     * 获取目标总数。
     *
     * @return 目标数量
     */
    public int getTotalTargets() {
        return targets.size();
    }

    /**
     * 获取结果映射。
     *
     * @return 结果映射
     */
    @NotNull
    public Map<String, ResultItem> getResults() {
        return results;
    }

    /**
     * 设置服务器结果。
     *
     * @param serverName 服务器名称
     * @param result     结果
     * @return 是否是新结果（之前没有该服务器的结果）
     */
    public boolean setResult(@NotNull String serverName, @NotNull ResultItem result) {
        ResultItem previous = results.put(serverName, result);
        if (previous == null) {
            completedCount.incrementAndGet();
            return true;
        }
        return false;
    }

    /**
     * 获取已完成数量。
     *
     * @return 已完成数量
     */
    public int getCompletedCount() {
        return completedCount.get();
    }

    /**
     * 是否全部完成。
     *
     * @return true 全部完成
     */
    public boolean isAllCompleted() {
        return completedCount.get() >= targets.size();
    }

    /**
     * 获取截止时间。
     *
     * @return 截止时间戳
     */
    public long getDeadlineAt() {
        return deadlineAt;
    }

    /**
     * 是否已超时。
     *
     * @return true 已超时
     */
    public boolean isTimeout() {
        return System.currentTimeMillis() > deadlineAt;
    }

    /**
     * 尝试设置为已完成状态（CAS 操作）。
     *
     * @return true 如果成功设置，false 如果已经被其他线程设置
     */
    public boolean tryFinalize() {
        return finalized.compareAndSet(false, true);
    }

    /**
     * 是否已完成。
     *
     * @return true 已完成
     */
    public boolean isFinalized() {
        return finalized.get();
    }

    /**
     * 获取创建时间。
     *
     * @return 创建时间戳
     */
    public long getCreatedAt() {
        return createdAt;
    }

    /**
     * 设置来源 Bridge 服务器名。
     *
     * @param sourceBridgeName 来源 Bridge 名称
     */
    public void setSourceBridgeName(String sourceBridgeName) {
        this.sourceBridgeName = sourceBridgeName;
    }

    /**
     * 获取来源 Bridge 服务器名。
     *
     * @return 来源 Bridge 名称，如果是 Velocity 命令发起则为 null
     */
    public String getSourceBridgeName() {
        return sourceBridgeName;
    }

    /**
     * 是否来自 Bridge 的请求。
     *
     * @return true 表示来自 Bridge
     */
    public boolean isFromBridge() {
        return sourceBridgeName != null && !sourceBridgeName.isEmpty();
    }

    /**
     * 统计成功数量。
     *
     * @return 成功数量
     */
    public int countSuccess() {
        int count = 0;
        for (ResultItem item : results.values()) {
            if (item.getStatus() == ResultItem.Status.SUCCESS) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计失败数量。
     *
     * @return 失败数量
     */
    public int countFailed() {
        int count = 0;
        for (ResultItem item : results.values()) {
            if (item.getStatus() == ResultItem.Status.FAILED) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计未连接数量。
     *
     * @return 未连接数量
     */
    public int countNotConnected() {
        int count = 0;
        for (ResultItem item : results.values()) {
            if (item.getStatus() == ResultItem.Status.NOT_CONNECTED) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计超时数量。
     *
     * @return 超时数量
     */
    public int countTimeout() {
        int count = 0;
        for (ResultItem item : results.values()) {
            if (item.getStatus() == ResultItem.Status.TIMEOUT) {
                count++;
            }
        }
        return count;
    }

    /**
     * 为未响应的服务器填充超时结果。
     */
    public void fillTimeoutResults() {
        for (String serverName : targets) {
            if (!results.containsKey(serverName)) {
                setResult(serverName, ResultItem.timeout(serverName));
            }
        }
    }

    @Override
    public String toString() {
        return "AggregationState{" +
                "requestId='" + requestId + '\'' +
                ", targets=" + targets.size() +
                ", completed=" + completedCount.get() +
                ", finalized=" + finalized.get() +
                '}';
    }
}
