package com.stx.school.service;

import com.stx.school.model.Account;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 登录会话。
 *
 * 存在内存里，进程重启就全部失效 —— 小系统够用，也省得再建一张表。
 * 过期时间 8 小时，每次访问顺延。
 */
public class SessionStore {

    private static final long TTL_MS = 8L * 60 * 60 * 1000;

    public static class Session {
        public final String token;
        public final String account;
        public final String role;
        public final String stuId;
        public final String displayName;
        public volatile long expireAt;

        Session(String token, String account, String role, String stuId, String displayName) {
            this.token = token;
            this.account = account;
            this.role = role;
            this.stuId = stuId;
            this.displayName = displayName;
            this.expireAt = System.currentTimeMillis() + TTL_MS;
        }

        public boolean isAdmin() {
            return Account.ROLE_ADMIN.equals(role);
        }
    }

    private static final Map<String, Session> SESSIONS = new ConcurrentHashMap<>();

    public static Session create(String token, Account a, String displayName) {
        Session s = new Session(token, a.getAccount(), a.getRole(), a.getStuId(), displayName);
        SESSIONS.put(token, s);
        cleanup();
        return s;
    }

    public static Session get(String token) {
        if (token == null) {
            return null;
        }
        Session s = SESSIONS.get(token);
        if (s == null) {
            return null;
        }
        if (s.expireAt < System.currentTimeMillis()) {
            SESSIONS.remove(token);
            return null;
        }
        s.expireAt = System.currentTimeMillis() + TTL_MS;
        return s;
    }

    public static void remove(String token) {
        if (token != null) {
            SESSIONS.remove(token);
        }
    }

    public static int online() {
        return SESSIONS.size();
    }

    private static void cleanup() {
        long now = System.currentTimeMillis();
        SESSIONS.entrySet().removeIf(e -> e.getValue().expireAt < now);
    }
}
