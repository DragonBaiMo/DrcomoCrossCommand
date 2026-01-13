package cn.drcomo.crosscommand.bridge.execute;

import cn.drcomo.corelib.async.AsyncTaskManager;
import cn.drcomo.corelib.util.DebugUtil;
import cn.drcomo.crosscommand.bridge.config.BridgeConfig;
import cn.drcomo.crosscommand.bridge.protocol.ExecMessage;
import cn.drcomo.crosscommand.bridge.protocol.ResultMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 命令执行器
 * <p>
 * 负责接收 Proxy 发送的执行请求，在 Bukkit 主线程中执行命令，
 * 并将结果异步回传给 Proxy。
 * </p>
 * <p>
 * 核心特性：
 * <ul>
 *   <li>并发控制：通过 ExecutionQueue 限制同时执行的命令数</li>
 *   <li>主线程执行：使用 Bukkit Scheduler 确保命令在主线程执行</li>
 *   <li>输出收集：收集执行输出的尾部行</li>
 *   <li>异步回传：执行结果异步发送回 Proxy</li>
 * </ul>
 * </p>
 *
 * @author DrComo
 * @version 1.0.0
 */
public class CommandExecutor {

    private final Plugin plugin;
    private final BridgeConfig config;
    private final DebugUtil logger;
    private final AsyncTaskManager asyncManager;
    private final ExecutionQueue executionQueue;

    /**
     * 输出收集器
     * <p>
     * 用于收集命令执行过程中的输出信息。
     * 由于 Bukkit 没有直接的输出捕获 API，这里通过日志记录来间接实现。
     * </p>
     */
    private final ThreadLocal<LinkedList<String>> outputBuffer = ThreadLocal.withInitial(LinkedList::new);

    /**
     * 创建命令执行器
     *
     * @param plugin       插件实例
     * @param config       配置管理器
     * @param logger       日志工具
     * @param asyncManager 异步任务管理器
     */
    public CommandExecutor(@NotNull Plugin plugin,
                           @NotNull BridgeConfig config,
                           @NotNull DebugUtil logger,
                           @NotNull AsyncTaskManager asyncManager) {
        this.plugin = plugin;
        this.config = config;
        this.logger = logger;
        this.asyncManager = asyncManager;
        this.executionQueue = new ExecutionQueue(config.getMaxConcurrentExec(), logger);
    }

    /**
     * 执行命令请求
     * <p>
     * 检查并发限制，然后在主线程中执行命令，最后异步回传结果。
     * </p>
     *
     * @param execMessage    执行请求消息
     * @param resultCallback 结果回调（用于发送结果给 Proxy）
     */
    public void execute(@NotNull ExecMessage execMessage,
                        @NotNull Consumer<ResultMessage> resultCallback) {
        String requestId = execMessage.getRequestId();
        String serverName = config.getServerName();
        List<String> commands = execMessage.getCommands();

        logger.debug("开始处理执行请求: requestId=" + requestId
                + ", commands=" + commands.size() + " 条");

        // 检查并发限制
        if (!executionQueue.tryAcquire()) {
            logger.warn("执行队列繁忙，拒绝请求: requestId=" + requestId);

            ResultMessage result = ResultMessage.failure(
                    requestId,
                    serverName,
                    "BUSY",
                    "服务器正在执行其他命令，请稍后重试",
                    Collections.emptyList()
            );

            asyncManager.submitAsync(() -> resultCallback.accept(result));
            return;
        }

        // 在主线程中执行命令
        Bukkit.getScheduler().runTask(plugin, () -> {
            try {
                ExecutionResult execResult = executeCommands(commands);

                ResultMessage result;
                if (execResult.success) {
                    result = ResultMessage.success(requestId, serverName, execResult.outputTail);
                    logger.info("命令执行成功: requestId=" + requestId);
                } else {
                    result = ResultMessage.failure(
                            requestId,
                            serverName,
                            execResult.errorCode,
                            execResult.errorMessage,
                            execResult.outputTail
                    );
                    logger.warn("命令执行失败: requestId=" + requestId
                            + ", errorCode=" + execResult.errorCode);
                }

                // 异步回传结果
                asyncManager.submitAsync(() -> resultCallback.accept(result));

            } finally {
                // 释放执行许可
                executionQueue.release();
            }
        });
    }

    /**
     * 在主线程中执行命令列表
     *
     * @param commands 命令列表
     * @return 执行结果
     */
    private ExecutionResult executeCommands(@NotNull List<String> commands) {
        ConsoleCommandSender console = Bukkit.getConsoleSender();
        List<String> outputLines = new ArrayList<>();
        boolean allSuccess = true;
        String errorCode = "OK";
        String errorMessage = "";

        for (int i = 0; i < commands.size(); i++) {
            String command = commands.get(i);
            logger.debug("执行命令 [" + (i + 1) + "/" + commands.size() + "]: " + command);

            try {
                // 记录执行的命令到输出
                outputLines.add("> " + command);

                // 执行命令
                boolean success = Bukkit.dispatchCommand(console, command);

                if (!success) {
                    allSuccess = false;
                    errorCode = "EXEC_FAIL";
                    errorMessage = "命令执行失败: " + command;
                    outputLines.add("[FAIL] dispatchCommand 返回 false");
                    logger.warn("命令执行返回 false: " + command);
                } else {
                    outputLines.add("[OK]");
                }

            } catch (Exception e) {
                allSuccess = false;
                errorCode = "EXCEPTION";
                errorMessage = "命令执行异常: " + e.getClass().getSimpleName() + " - " + e.getMessage();
                outputLines.add("[EXCEPTION] " + e.getMessage());
                logger.error("命令执行异常: " + command, e);
                // 继续执行后续命令，不中断
            }
        }

        // 截取输出尾部
        List<String> outputTail = getOutputTail(outputLines, config.getOutputTailLines());

        return new ExecutionResult(allSuccess, errorCode, errorMessage, outputTail);
    }

    /**
     * 获取输出尾部行
     *
     * @param lines    所有输出行
     * @param maxLines 最大行数
     * @return 尾部行列表
     */
    private List<String> getOutputTail(@NotNull List<String> lines, int maxLines) {
        if (maxLines <= 0 || lines.isEmpty()) {
            return Collections.emptyList();
        }

        int size = lines.size();
        if (size <= maxLines) {
            return new ArrayList<>(lines);
        }

        return new ArrayList<>(lines.subList(size - maxLines, size));
    }

    /**
     * 获取执行队列
     *
     * @return 执行队列
     */
    public ExecutionQueue getExecutionQueue() {
        return executionQueue;
    }

    /**
     * 关闭命令执行器
     */
    public void shutdown() {
        executionQueue.reset();
    }

    /**
     * 执行结果内部类
     */
    private static class ExecutionResult {
        final boolean success;
        final String errorCode;
        final String errorMessage;
        final List<String> outputTail;

        ExecutionResult(boolean success, String errorCode, String errorMessage, List<String> outputTail) {
            this.success = success;
            this.errorCode = errorCode;
            this.errorMessage = errorMessage;
            this.outputTail = outputTail;
        }
    }
}
