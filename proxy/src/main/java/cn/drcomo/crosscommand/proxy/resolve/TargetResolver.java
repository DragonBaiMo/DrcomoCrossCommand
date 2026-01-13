package cn.drcomo.crosscommand.proxy.resolve;

import cn.drcomo.crosscommand.proxy.config.ProxyConfig;
import cn.drcomo.crosscommand.proxy.transport.ConnectionRegistry;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import org.jetbrains.annotations.NotNull;

import java.util.*;

/**
 * 目标解析器。
 * <p>
 * 负责将用户输入的目标表达式解析为具体的服务器列表。
 * 支持以下目标语法：
 * <ul>
 *     <li>{@code all} - 全部已连接子服</li>
 *     <li>{@code server:<name>} 或 {@code <name>} - 指定服务器</li>
 *     <li>{@code group:<name>} - 指定分组</li>
 *     <li>{@code player:<name>} - 玩家所在服务器</li>
 * </ul>
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class TargetResolver {

    private final ProxyServer proxyServer;
    private final ProxyConfig config;
    private final ConnectionRegistry registry;

    /**
     * 创建目标解析器。
     *
     * @param proxyServer Velocity 代理服务器
     * @param config      配置管理器
     * @param registry    连接注册表
     */
    public TargetResolver(@NotNull ProxyServer proxyServer,
                          @NotNull ProxyConfig config,
                          @NotNull ConnectionRegistry registry) {
        this.proxyServer = proxyServer;
        this.config = config;
        this.registry = registry;
    }

    /**
     * 解析目标表达式。
     *
     * @param targetExpr 目标表达式
     * @return 解析结果
     */
    @NotNull
    public ResolveResult resolve(@NotNull String targetExpr) {
        String expr = targetExpr.trim();

        if (expr.isEmpty()) {
            return ResolveResult.failure("target.invalid", "target", expr);
        }

        // 解析 all
        if (expr.equalsIgnoreCase("all")) {
            return resolveAll();
        }

        // 解析 server:<name>
        if (expr.toLowerCase().startsWith("server:")) {
            String serverName = expr.substring(7).trim();
            return resolveServer(serverName);
        }

        // 解析 group:<name>
        if (expr.toLowerCase().startsWith("group:")) {
            String groupName = expr.substring(6).trim();
            return resolveGroup(groupName);
        }

        // 解析 player:<name>
        if (expr.toLowerCase().startsWith("player:")) {
            String playerName = expr.substring(7).trim();
            return resolvePlayer(playerName);
        }

        // 其他情况当作服务器名
        return resolveServer(expr);
    }

    /**
     * 解析 all 目标。
     *
     * @return 解析结果
     */
    private ResolveResult resolveAll() {
        Set<String> readyServers = registry.getReadyServerNames();
        if (readyServers.isEmpty()) {
            return ResolveResult.failure("target.no_targets");
        }
        return ResolveResult.success(new ArrayList<>(readyServers));
    }

    /**
     * 解析服务器目标。
     *
     * @param serverName 服务器名称
     * @return 解析结果
     */
    private ResolveResult resolveServer(String serverName) {
        if (serverName.isEmpty()) {
            return ResolveResult.failure("target.invalid", "target", "server:");
        }

        // 检查服务器是否在 Velocity 注册
        Optional<RegisteredServer> serverOpt = proxyServer.getServer(serverName);
        if (serverOpt.isEmpty()) {
            return ResolveResult.failure("target.server_not_found", "server", serverName);
        }

        // 检查是否已连接
        if (!registry.isReady(serverName)) {
            // 服务器存在但未连接，仍然返回成功（会在执行时标记为 NOT_CONNECTED）
            return ResolveResult.success(Collections.singletonList(serverName),
                    Collections.singletonList(serverName));
        }

        return ResolveResult.success(Collections.singletonList(serverName));
    }

    /**
     * 解析分组目标。
     *
     * @param groupName 分组名称
     * @return 解析结果
     */
    private ResolveResult resolveGroup(String groupName) {
        if (groupName.isEmpty()) {
            return ResolveResult.failure("target.invalid", "target", "group:");
        }

        List<String> servers = config.getGroup(groupName);
        if (servers == null || servers.isEmpty()) {
            return ResolveResult.failure("target.group_not_found", "group", groupName);
        }

        // 过滤出已连接的服务器
        List<String> connectedServers = new ArrayList<>();
        List<String> disconnectedServers = new ArrayList<>();

        for (String serverName : servers) {
            if (registry.isReady(serverName)) {
                connectedServers.add(serverName);
            } else {
                disconnectedServers.add(serverName);
            }
        }

        if (connectedServers.isEmpty()) {
            return ResolveResult.failure("target.no_targets");
        }

        return ResolveResult.success(connectedServers, disconnectedServers);
    }

    /**
     * 解析玩家目标。
     *
     * @param playerName 玩家名称
     * @return 解析结果
     */
    private ResolveResult resolvePlayer(String playerName) {
        if (playerName.isEmpty()) {
            return ResolveResult.failure("target.invalid", "target", "player:");
        }

        Optional<Player> playerOpt = proxyServer.getPlayer(playerName);
        if (playerOpt.isEmpty()) {
            return ResolveResult.failure("target.player_offline", "player", playerName);
        }

        Player player = playerOpt.get();
        Optional<ServerConnection> connectionOpt = player.getCurrentServer();
        if (connectionOpt.isEmpty()) {
            return ResolveResult.failure("target.player_offline", "player", playerName);
        }

        String serverName = connectionOpt.get().getServerInfo().getName();

        // 检查是否已连接
        if (!registry.isReady(serverName)) {
            return ResolveResult.success(Collections.singletonList(serverName),
                    Collections.singletonList(serverName));
        }

        return ResolveResult.success(Collections.singletonList(serverName));
    }

    /**
     * 目标解析结果。
     */
    public static class ResolveResult {

        private final boolean success;
        private final List<String> targets;
        private final List<String> disconnectedTargets;
        private final String errorKey;
        private final Object[] errorArgs;

        private ResolveResult(boolean success,
                              List<String> targets,
                              List<String> disconnectedTargets,
                              String errorKey,
                              Object[] errorArgs) {
            this.success = success;
            this.targets = targets != null ? targets : Collections.emptyList();
            this.disconnectedTargets = disconnectedTargets != null ? disconnectedTargets : Collections.emptyList();
            this.errorKey = errorKey;
            this.errorArgs = errorArgs;
        }

        /**
         * 创建成功结果。
         *
         * @param targets 目标服务器列表
         * @return 成功结果
         */
        public static ResolveResult success(@NotNull List<String> targets) {
            return new ResolveResult(true, targets, null, null, null);
        }

        /**
         * 创建成功结果（包含未连接的目标）。
         *
         * @param targets             已连接的目标
         * @param disconnectedTargets 未连接的目标
         * @return 成功结果
         */
        public static ResolveResult success(@NotNull List<String> targets,
                                            @NotNull List<String> disconnectedTargets) {
            return new ResolveResult(true, targets, disconnectedTargets, null, null);
        }

        /**
         * 创建失败结果。
         *
         * @param errorKey  错误消息键
         * @param errorArgs 错误参数
         * @return 失败结果
         */
        public static ResolveResult failure(@NotNull String errorKey, Object... errorArgs) {
            return new ResolveResult(false, null, null, errorKey, errorArgs);
        }

        /**
         * 是否解析成功。
         *
         * @return true 成功
         */
        public boolean isSuccess() {
            return success;
        }

        /**
         * 获取目标服务器列表。
         *
         * @return 服务器列表
         */
        @NotNull
        public List<String> getTargets() {
            return targets;
        }

        /**
         * 获取未连接的目标服务器列表。
         *
         * @return 未连接服务器列表
         */
        @NotNull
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

        /**
         * 获取目标数量。
         *
         * @return 目标数量
         */
        public int getTargetCount() {
            return targets.size();
        }

        /**
         * 是否有多个目标。
         *
         * @return true 有多个目标
         */
        public boolean hasMultipleTargets() {
            return targets.size() > 1;
        }
    }
}
