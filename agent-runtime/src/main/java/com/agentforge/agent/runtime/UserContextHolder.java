package com.agentforge.agent.runtime;

import java.util.Optional;

/**
 * 当前请求用户身份上下文。
 *
 * <p>由 {@code UserContextFilter} 从 {@code X-User-Id} 请求头注入（生产环境应由网关/JWT
 * 校验后透传，禁止客户端任意伪造）。业务工具据此做数据归属校验：
 * 只能查询/操作当前用户自己的订单、工单等数据。
 */
public final class UserContextHolder {

    private static final ThreadLocal<String> CURRENT_USER = new ThreadLocal<>();

    private UserContextHolder() {
    }

    public static void set(String userId) {
        CURRENT_USER.set(userId);
    }

    public static void clear() {
        CURRENT_USER.remove();
    }

    public static Optional<String> currentUserId() {
        return Optional.ofNullable(CURRENT_USER.get());
    }

    /**
     * 校验资源归属：已登录用户只能访问自己的资源。
     * 未携带身份时（本地演示/内部调用）不拦截，但生产环境应在网关层强制登录。
     *
     * @param ownerId 资源所属用户 ID
     * @throws SecurityException 当前用户与资源归属不一致
     */
    public static void assertOwns(String ownerId) {
        String userId = CURRENT_USER.get();
        if (userId != null && ownerId != null && !userId.equals(ownerId)) {
            throw new SecurityException("无权访问其他用户的数据");
        }
    }
}
