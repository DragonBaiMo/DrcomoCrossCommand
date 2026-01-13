package cn.drcomo.crosscommand.proxy.confirm;

import cn.drcomo.crosscommand.proxy.config.ProxyConfig;
import cn.drcomo.crosscommand.proxy.plan.ExecutionPlan;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.security.SecureRandom;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 二次确认管理器。
 * <p>
 * 负责管理待确认的操作，生成确认码，处理确认请求。
 * 使用定时任务清理过期的确认记录。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class ConfirmationManager {

    private static final String CONFIRM_CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CONFIRM_CODE_LENGTH = 4;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Map<String, PendingConfirmation> pendingConfirmations = new ConcurrentHashMap<>();
    private final ProxyConfig config;
    private final Logger logger;
    private final ScheduledExecutorService cleanupExecutor;

    /**
     * 创建确认管理器。
     *
     * @param config 配置管理器
     * @param logger 日志记录器
     */
    public ConfirmationManager(@NotNull ProxyConfig config, @NotNull Logger logger) {
        this.config = config;
        this.logger = logger;
        this.cleanupExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "DrcomoCrossCommand-ConfirmCleanup");
            t.setDaemon(true);
            return t;
        });

        // 启动定时清理任务
        cleanupExecutor.scheduleAtFixedRate(this::cleanupExpired, 5, 5, TimeUnit.SECONDS);
    }

    /**
     * 创建确认请求。
     *
     * @param issuerId 执行者 ID
     * @param plan     执行计划
     * @return 确认码
     */
    @NotNull
    public String create(@NotNull String issuerId, @NotNull ExecutionPlan plan) {
        // 生成唯一确认码
        String code;
        do {
            code = generateCode();
        } while (pendingConfirmations.containsKey(code));

        // 计算过期时间
        long expireAt = System.currentTimeMillis() + (config.getConfirmTimeoutSeconds() * 1000L);

        // 创建待确认记录
        PendingConfirmation pending = new PendingConfirmation(code, issuerId, plan, expireAt);
        pendingConfirmations.put(code, pending);

        logger.debug("[Confirm] 创建确认请求: code={}, issuer={}, planId={}",
                code, issuerId, plan.getPlanId());

        return code;
    }

    /**
     * 消费确认码。
     * <p>
     * 验证确认码有效性，成功后删除记录并返回执行计划。
     * </p>
     *
     * @param issuerId 执行者 ID
     * @param code     确认码
     * @return 消费结果
     */
    @NotNull
    public ConsumeResult consume(@NotNull String issuerId, @NotNull String code) {
        PendingConfirmation pending = pendingConfirmations.get(code.toUpperCase());

        if (pending == null) {
            return ConsumeResult.failure("cmd.confirm.invalid_code");
        }

        if (!pending.matchesIssuer(issuerId)) {
            return ConsumeResult.failure("cmd.confirm.issuer_mismatch");
        }

        if (pending.isExpired()) {
            pendingConfirmations.remove(code.toUpperCase());
            return ConsumeResult.failure("cmd.confirm.expired");
        }

        // 消费成功，删除记录
        pendingConfirmations.remove(code.toUpperCase());
        logger.debug("[Confirm] 确认成功: code={}, issuer={}", code, issuerId);

        return ConsumeResult.success(pending.getPlan());
    }

    /**
     * 取消指定执行者的所有待确认请求。
     *
     * @param issuerId 执行者 ID
     * @return 取消的数量
     */
    public int cancelByIssuer(@NotNull String issuerId) {
        int count = 0;
        Iterator<Map.Entry<String, PendingConfirmation>> iterator =
                pendingConfirmations.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, PendingConfirmation> entry = iterator.next();
            if (entry.getValue().matchesIssuer(issuerId)) {
                iterator.remove();
                count++;
            }
        }
        return count;
    }

    /**
     * 清理过期的确认记录。
     */
    private void cleanupExpired() {
        int count = 0;
        Iterator<Map.Entry<String, PendingConfirmation>> iterator =
                pendingConfirmations.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, PendingConfirmation> entry = iterator.next();
            if (entry.getValue().isExpired()) {
                iterator.remove();
                count++;
            }
        }
        if (count > 0) {
            logger.debug("[Confirm] 清理了 {} 条过期确认请求", count);
        }
    }

    /**
     * 生成确认码。
     *
     * @return 确认码
     */
    private String generateCode() {
        StringBuilder sb = new StringBuilder(CONFIRM_CODE_LENGTH);
        for (int i = 0; i < CONFIRM_CODE_LENGTH; i++) {
            sb.append(CONFIRM_CODE_CHARS.charAt(RANDOM.nextInt(CONFIRM_CODE_CHARS.length())));
        }
        return sb.toString();
    }

    /**
     * 获取待确认数量。
     *
     * @return 数量
     */
    public int getPendingCount() {
        return pendingConfirmations.size();
    }

    /**
     * 关闭确认管理器。
     */
    public void shutdown() {
        cleanupExecutor.shutdown();
        try {
            if (!cleanupExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                cleanupExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            cleanupExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        pendingConfirmations.clear();
    }

    /**
     * 获取确认超时时间（秒）。
     *
     * @return 超时秒数
     */
    public int getTimeoutSeconds() {
        return config.getConfirmTimeoutSeconds();
    }

    /**
     * 确认消费结果。
     */
    public static class ConsumeResult {

        private final boolean success;
        private final ExecutionPlan plan;
        private final String errorKey;

        private ConsumeResult(boolean success, ExecutionPlan plan, String errorKey) {
            this.success = success;
            this.plan = plan;
            this.errorKey = errorKey;
        }

        /**
         * 创建成功结果。
         *
         * @param plan 执行计划
         * @return 成功结果
         */
        public static ConsumeResult success(@NotNull ExecutionPlan plan) {
            return new ConsumeResult(true, plan, null);
        }

        /**
         * 创建失败结果。
         *
         * @param errorKey 错误消息键
         * @return 失败结果
         */
        public static ConsumeResult failure(@NotNull String errorKey) {
            return new ConsumeResult(false, null, errorKey);
        }

        /**
         * 是否成功。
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
         * 获取错误消息键。
         *
         * @return 错误键
         */
        public String getErrorKey() {
            return errorKey;
        }
    }
}
