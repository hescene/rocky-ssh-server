package cn.syo.domain.user.context;

/**
 * @author syo
 * @description 用于记录当前线程认证的用户信息上下文（当前只存user_id）
 * @date 2026-11-08 16:22
 */
public final class AuthContext {
    private static final ThreadLocal<Long> USER_ID = new ThreadLocal<>();

    private AuthContext() {

    }

    public static void set(Long userId) {
        USER_ID.set(userId);
    }

    public static Long userId() {
        return USER_ID.get();
    }

    public static void clear() {
        USER_ID.remove();
    }
}