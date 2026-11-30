package com.stx.school.db;

import com.stx.school.config.AppConfig;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * 连接管理。
 *
 * 原来两套系统各写各的连接、各写各的关闭，谁也管不了事务。
 * 现在统一到这里：取连接、归还连接、开事务、回滚都由它负责。
 * 用的是轻量连接池（够小项目用，不引第三方依赖）。
 */
public final class Db {

    // 连接池空闲队列
    private static final Deque<Connection> IDLE = new ArrayDeque<>();
    private static final Object LOCK = new Object();
    private static int created = 0;
    private static boolean ready = false;

    // 事务使用 ThreadLocal，同一个线程里拿到的永远是同一个连接
    private static final ThreadLocal<Connection> TX = new ThreadLocal<>();

    private Db() {
    }

    public static void init() throws SQLException {
        synchronized (LOCK) {
            if (ready) {
                return;
            }
            try {
                Class.forName("com.mysql.cj.jdbc.Driver");
            } catch (ClassNotFoundException e) {
                throw new SQLException("找不到 MySQL 驱动，确认 lib/mysql-connector-j-*.jar 在 classpath 上", e);
            }
            // 开局先实连一次，配置错了当场就报，别等到用户点按钮才炸
            Connection probe = openRaw();
            probe.close();
            ready = true;
        }
    }

    private static Connection openRaw() throws SQLException {
        AppConfig c = AppConfig.get();
        Connection conn = DriverManager.getConnection(c.jdbcUrl(), c.user(), c.password());
        conn.setAutoCommit(true);
        return conn;
    }

    /** 借一个连接。如果当前线程在事务里，直接给事务连接。 */
    public static Connection borrow() throws SQLException {
        Connection txConn = TX.get();
        if (txConn != null) {
            return txConn;
        }
        synchronized (LOCK) {
            while (!IDLE.isEmpty()) {
                Connection c = IDLE.pollFirst();
                try {
                    if (c != null && c.isValid(2)) {
                        return c;
                    }
                } catch (SQLException ignore) {
                    // 失效连接直接丢掉，重新开
                }
                if (c != null) {
                    try {
                        c.close();
                    } catch (SQLException ignore) {
                    }
                }
                created--;
            }
            if (created < AppConfig.get().poolSize()) {
                created++;
                try {
                    return openRaw();
                } catch (SQLException e) {
                    // 开失败要把计数还回去，否则池子会被假账占死
                    created--;
                    throw e;
                }
            }
        }
        // 池子满了还都占着，允许临时多开一个，保证请求不饿死
        return openRaw();
    }

    /** 归还连接。事务连接不归还，等事务结束。 */
    public static void release(Connection conn) {
        if (conn == null) {
            return;
        }
        if (conn == TX.get()) {
            return;
        }
        synchronized (LOCK) {
            if (IDLE.size() < AppConfig.get().poolSize()) {
                IDLE.addLast(conn);
                return;
            }
        }
        try {
            conn.close();
        } catch (SQLException ignore) {
        }
        synchronized (LOCK) {
            created--;
        }
    }

    /** 开事务。嵌套调用时复用外层事务，不重复开。 */
    public static void begin() throws SQLException {
        if (TX.get() != null) {
            return;
        }
        Connection conn = borrow();
        conn.setAutoCommit(false);
        TX.set(conn);
    }

    public static void commit() throws SQLException {
        Connection conn = TX.get();
        if (conn == null) {
            return;
        }
        try {
            conn.commit();
        } finally {
            conn.setAutoCommit(true);
            TX.remove();
            release(conn);
        }
    }

    public static void rollback() {
        Connection conn = TX.get();
        if (conn == null) {
            return;
        }
        try {
            conn.rollback();
        } catch (SQLException ignore) {
        } finally {
            try {
                conn.setAutoCommit(true);
            } catch (SQLException ignore) {
            }
            TX.remove();
            release(conn);
        }
    }

    /** 连通性自检，给健康检查接口和启动日志用。 */
    public static String health() {
        try (Connection conn = borrow()) {
            try (java.sql.Statement st = conn.createStatement();
                 java.sql.ResultSet rs = st.executeQuery(
                         "select version(), database(), @@character_set_database")) {
                if (rs.next()) {
                    return "ok | MySQL " + rs.getString(1)
                            + " | db=" + rs.getString(2)
                            + " | charset=" + rs.getString(3);
                }
            }
            return "ok";
        } catch (SQLException e) {
            return "fail | " + e.getMessage();
        }
    }

    public static void shutdown() {
        synchronized (LOCK) {
            for (Connection c : IDLE) {
                try {
                    c.close();
                } catch (SQLException ignore) {
                }
            }
            IDLE.clear();
            created = 0;
            ready = false;
        }
    }
}
