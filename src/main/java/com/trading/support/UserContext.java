package com.trading.support;

/**
 * 用户上下文
 * 使用 ThreadLocal 存储当前登录用户信息，整个请求链路可直接获取
 *
 * 注意：异步线程中无法直接获取，需要手动传递
 */
public final class UserContext {

    private static final ThreadLocal<UserInfo> USER_HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(Long userId, String role) {
        USER_HOLDER.set(new UserInfo(userId, role));
    }

    public static UserInfo get() {
        return USER_HOLDER.get();
    }

    public static Long getUserId() {
        UserInfo info = USER_HOLDER.get();
        return info != null ? info.userId() : null;
    }

    public static String getRole() {
        UserInfo info = USER_HOLDER.get();
        return info != null ? info.role() : null;
    }

    public static boolean isAdmin() {
        return "ADMIN".equals(getRole());
    }

    public static void clear() {
        USER_HOLDER.remove();
    }

    /**
     * 用户信息记录
     */
    public record UserInfo(Long userId, String role) {
    }
}
