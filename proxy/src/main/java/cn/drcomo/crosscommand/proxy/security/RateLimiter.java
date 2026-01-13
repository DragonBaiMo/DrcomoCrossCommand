package cn.drcomo.crosscommand.proxy.security;

import cn.drcomo.crosscommand.proxy.config.ProxyConfig;
import org.jetbrains.annotations.NotNull;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 频率限制器。
 * <p>
 * 实现令牌桶算法，限制每个执行者的请求频率。
 * 防止刷屏和误操作连发。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class RateLimiter {

    /**
     * 令牌桶。
     */
    private static class TokenBucket {
        private final int capacity;
        private final AtomicInteger tokens;
        private volatile long lastRefillTime;

        TokenBucket(int capacity) {
            this.capacity = capacity;
            this.tokens = new AtomicInteger(capacity);
            this.lastRefillTime = System.currentTimeMillis();
        }

        /**
         * 尝试消费一个令牌。
         *
         * @return true 消费成功
         */
        boolean tryConsume() {
            int current;
            do {
                current = tokens.get();
                if (current <= 0) {
                    return false;
                }
            } while (!tokens.compareAndSet(current, current - 1));
            return true;
        }

        /**
         * 补充令牌。
         *
         * @param refillRate 每分钟补充速率
         */
        void refill(int refillRate) {
            long now = System.currentTimeMillis();
            long elapsed = now - lastRefillTime;
            if (elapsed < 1000) {
                return;
            }

            // 计算应补充的令牌数（每秒补充 refillRate/60 个）
            int toAdd = (int) (elapsed * refillRate / 60000);
            if (toAdd > 0) {
                int current;
                int newValue;
                do {
                    current = tokens.get();
                    newValue = Math.min(capacity, current + toAdd);
                } while (!tokens.compareAndSet(current, newValue));
                lastRefillTime = now;
            }
        }

        int getTokens() {
            return tokens.get();
        }
    }

    private final Map<String, TokenBucket> buckets = new ConcurrentHashMap<>();
    private final ProxyConfig config;
    private final ScheduledExecutorService refillExecutor;
    private volatile boolean enabled;

    /**
     * 创建频率限制器。
     *
     * @param config 配置管理器
     */
    public RateLimiter(@NotNull ProxyConfig config) {
        this.config = config;
        this.enabled = config.isRateLimitEnabled();

        this.refillExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "DrcomoCrossCommand-RateLimiter");
            t.setDaemon(true);
            return t;
        });

        // 每秒补充一次令牌
        if (enabled) {
            refillExecutor.scheduleAtFixedRate(this::refillAll, 1, 1, TimeUnit.SECONDS);
        }
    }

    /**
     * 检查是否允许请求。
     *
     * @param issuerId 执行者 ID
     * @return true 允许
     */
    public boolean tryAcquire(@NotNull String issuerId) {
        if (!enabled) {
            return true;
        }

        TokenBucket bucket = buckets.computeIfAbsent(issuerId, k -> {
            Integer burst = config.getRateLimitBurst();
            return new TokenBucket(burst != null ? burst : 5);
        });

        return bucket.tryConsume();
    }

    /**
     * 补充所有桶的令牌。
     */
    private void refillAll() {
        Integer rate = config.getRateLimitMaxRequestsPerMinute();
        if (rate == null || rate <= 0) {
            return;
        }

        for (TokenBucket bucket : buckets.values()) {
            bucket.refill(rate);
        }

        // 清理长时间未使用的桶
        long now = System.currentTimeMillis();
        buckets.entrySet().removeIf(entry -> {
            TokenBucket bucket = entry.getValue();
            // 如果令牌满了且超过 5 分钟没活动，移除
            Integer burst = config.getRateLimitBurst();
            int capacity = burst != null ? burst : 5;
            return bucket.getTokens() >= capacity &&
                    (now - bucket.lastRefillTime) > 300000;
        });
    }

    /**
     * 重新加载配置。
     */
    public void reload() {
        this.enabled = config.isRateLimitEnabled();
        buckets.clear();
    }

    /**
     * 是否启用频率限制。
     *
     * @return true 启用
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * 关闭限制器。
     */
    public void shutdown() {
        refillExecutor.shutdown();
        try {
            if (!refillExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                refillExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            refillExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        buckets.clear();
    }
}
