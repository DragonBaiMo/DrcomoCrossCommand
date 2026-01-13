package cn.drcomo.crosscommand.proxy.transport;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 连接注册表。
 * <p>
 * 维护所有已连接 Bridge 会话的状态，提供按服务器名称查询的能力。
 * 同一服务器名称只允许一个 READY 会话，新会话会覆盖旧会话。
 * </p>
 *
 * @author Drcomo
 * @since 1.0.0
 */
public class ConnectionRegistry {

    /** 按会话 ID 索引 */
    private final Map<String, BridgeSession> sessionsById = new ConcurrentHashMap<>();

    /** 按服务器名称索引（仅 READY 状态） */
    private final Map<String, BridgeSession> sessionsByServerName = new ConcurrentHashMap<>();

    private final Logger logger;

    /**
     * 创建连接注册表。
     *
     * @param logger 日志记录器
     */
    public ConnectionRegistry(@NotNull Logger logger) {
        this.logger = logger;
    }

    /**
     * 注册新会话。
     *
     * @param session 会话对象
     */
    public void register(@NotNull BridgeSession session) {
        sessionsById.put(session.getSessionId(), session);
        logger.debug("[Registry] 新会话注册: {}", session.getSessionId());
    }

    /**
     * 将会话标记为就绪状态。
     * <p>
     * 如果同名服务器已存在，会覆盖旧会话并关闭旧连接。
     * </p>
     *
     * @param session    会话对象
     * @param serverName 服务器名称
     */
    public void markReady(@NotNull BridgeSession session, @NotNull String serverName) {
        // 检查是否有同名会话
        BridgeSession existing = sessionsByServerName.get(serverName);
        if (existing != null && !existing.getSessionId().equals(session.getSessionId())) {
            // 覆盖旧会话
            logger.warn("[Registry] 服务器 {} 的旧连接被覆盖 (旧: {}, 新: {})",
                    serverName, existing.getRemoteAddress(), session.getRemoteAddress());
            existing.close(1000, "SERVER_NAME_CONFLICT");
            unregister(existing);
        }

        // 更新会话状态
        session.setServerName(serverName);
        session.setState(BridgeSession.State.READY);
        sessionsByServerName.put(serverName, session);

        logger.info("[Registry] 服务器 {} 已就绪 (来自 {})", serverName, session.getRemoteAddress());
    }

    /**
     * 注销会话。
     *
     * @param session 会话对象
     */
    public void unregister(@NotNull BridgeSession session) {
        sessionsById.remove(session.getSessionId());

        String serverName = session.getServerName();
        if (serverName != null) {
            BridgeSession current = sessionsByServerName.get(serverName);
            if (current != null && current.getSessionId().equals(session.getSessionId())) {
                sessionsByServerName.remove(serverName);
            }
        }

        session.setState(BridgeSession.State.DISCONNECTED);
        logger.debug("[Registry] 会话注销: {}", session.getSessionId());
    }

    /**
     * 通过会话 ID 获取会话。
     *
     * @param sessionId 会话 ID
     * @return 会话对象，不存在返回 null
     */
    @Nullable
    public BridgeSession getBySessionId(@NotNull String sessionId) {
        return sessionsById.get(sessionId);
    }

    /**
     * 通过服务器名称获取 READY 状态的会话。
     *
     * @param serverName 服务器名称
     * @return 会话对象，不存在或非 READY 返回 null
     */
    @Nullable
    public BridgeSession getByServerName(@NotNull String serverName) {
        BridgeSession session = sessionsByServerName.get(serverName);
        if (session != null && session.isReady()) {
            return session;
        }
        return null;
    }

    /**
     * 检查服务器是否就绪。
     *
     * @param serverName 服务器名称
     * @return true 就绪
     */
    public boolean isReady(@NotNull String serverName) {
        BridgeSession session = sessionsByServerName.get(serverName);
        return session != null && session.isReady();
    }

    /**
     * 获取所有 READY 状态的服务器名称。
     *
     * @return 服务器名称集合
     */
    @NotNull
    public Set<String> getReadyServerNames() {
        Set<String> result = new HashSet<>();
        for (Map.Entry<String, BridgeSession> entry : sessionsByServerName.entrySet()) {
            if (entry.getValue().isReady()) {
                result.add(entry.getKey());
            }
        }
        return result;
    }

    /**
     * 获取所有 READY 状态的会话。
     *
     * @return 会话列表
     */
    @NotNull
    public List<BridgeSession> getReadySessions() {
        List<BridgeSession> result = new ArrayList<>();
        for (BridgeSession session : sessionsByServerName.values()) {
            if (session.isReady()) {
                result.add(session);
            }
        }
        return result;
    }

    /**
     * 获取所有会话。
     *
     * @return 会话列表
     */
    @NotNull
    public List<BridgeSession> getAllSessions() {
        return new ArrayList<>(sessionsById.values());
    }

    /**
     * 获取 READY 状态的服务器数量。
     *
     * @return 数量
     */
    public int getReadyCount() {
        int count = 0;
        for (BridgeSession session : sessionsByServerName.values()) {
            if (session.isReady()) {
                count++;
            }
        }
        return count;
    }

    /**
     * 获取总会话数量。
     *
     * @return 数量
     */
    public int getTotalCount() {
        return sessionsById.size();
    }

    /**
     * 关闭所有连接并清空注册表。
     */
    public void shutdown() {
        for (BridgeSession session : sessionsById.values()) {
            try {
                session.close(1001, "PROXY_SHUTDOWN");
            } catch (Exception e) {
                logger.warn("[Registry] 关闭会话时出错: {}", e.getMessage());
            }
        }
        sessionsById.clear();
        sessionsByServerName.clear();
        logger.info("[Registry] 注册表已清空");
    }
}
