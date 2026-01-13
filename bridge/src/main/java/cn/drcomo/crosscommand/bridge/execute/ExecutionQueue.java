package cn.drcomo.crosscommand.bridge.execute;

import cn.drcomo.corelib.util.DebugUtil;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * 执行队列管理器
 * <p>
 * 负责控制命令执行的并发数量，防止同一时间执行过多命令
 * 导致主线程阻塞或性能问题。
 * </p>
 * <p>
 * 当并发执行数量达到上限时，新的执行请求将被拒绝并返回 BUSY 错误。
 * </p>
 *
 * @author DrComo
 * @version 1.0.0
 */
public class ExecutionQueue {

    private final int maxConcurrent;
    private final DebugUtil logger;
    private final AtomicInteger currentCount = new AtomicInteger(0);

    /**
     * 创建执行队列管理器
     *
     * @param maxConcurrent 最大并发执行数
     * @param logger        日志工具
     */
    public ExecutionQueue(int maxConcurrent, @NotNull DebugUtil logger) {
        this.maxConcurrent = maxConcurrent;
        this.logger = logger;
    }

    /**
     * 尝试获取执行许可
     * <p>
     * 如果当前执行数量未达到上限，则增加计数并返回 true；
     * 否则返回 false，表示当前繁忙无法执行新任务。
     * </p>
     *
     * @return true 表示成功获取执行许可，false 表示繁忙
     */
    public boolean tryAcquire() {
        int current = currentCount.get();
        while (current < maxConcurrent) {
            if (currentCount.compareAndSet(current, current + 1)) {
                logger.debug("获取执行许可成功，当前执行数: " + (current + 1) + "/" + maxConcurrent);
                return true;
            }
            current = currentCount.get();
        }
        logger.debug("执行许可获取失败，当前繁忙: " + current + "/" + maxConcurrent);
        return false;
    }

    /**
     * 释放执行许可
     * <p>
     * 命令执行完成后调用，减少当前执行计数。
     * </p>
     */
    public void release() {
        int newCount = currentCount.decrementAndGet();
        logger.debug("释放执行许可，当前执行数: " + newCount + "/" + maxConcurrent);
    }

    /**
     * 获取当前执行数量
     *
     * @return 当前正在执行的任务数
     */
    public int getCurrentCount() {
        return currentCount.get();
    }

    /**
     * 获取最大并发执行数
     *
     * @return 最大并发执行数
     */
    public int getMaxConcurrent() {
        return maxConcurrent;
    }

    /**
     * 判断当前是否繁忙
     *
     * @return true 表示已达到最大并发数
     */
    public boolean isBusy() {
        return currentCount.get() >= maxConcurrent;
    }

    /**
     * 重置执行计数（仅用于关闭时清理）
     */
    public void reset() {
        currentCount.set(0);
    }
}
