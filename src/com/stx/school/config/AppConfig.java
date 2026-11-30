package com.stx.school.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * 配置读取器。
 *
 * 优先级：系统环境变量 > config/db.properties > 代码默认值。
 * 这样打包给别人的时候不用改代码，只改配置文件；在 CI 或者临时排障时
 * 直接 set 环境变量就能覆盖，不需要动磁盘上的文件。
 */
public final class AppConfig {

    private static final AppConfig INSTANCE = new AppConfig();

    private final Properties props = new Properties();

    private AppConfig() {
        load();
    }

    public static AppConfig get() {
        return INSTANCE;
    }

    private void load() {
        // 配置文件按顺序找，先找到先用。允许把配置放在启动目录或 classpath 上。
        Path[] candidates = {
                Paths.get("config", "db.properties"),
                Paths.get("db.properties")
        };
        for (Path p : candidates) {
            if (Files.isRegularFile(p)) {
                try (InputStream in = Files.newInputStream(p)) {
                    props.load(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
                    return;
                } catch (IOException e) {
                    System.err.println("[配置] 读取失败：" + p.toAbsolutePath() + " -> " + e.getMessage());
                }
            }
        }
        try (InputStream in = AppConfig.class.getClassLoader().getResourceAsStream("db.properties")) {
            if (in != null) {
                props.load(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
                return;
            }
        } catch (IOException e) {
            System.err.println("[配置] classpath 配置读取失败：" + e.getMessage());
        }
        System.err.println("[配置] 没找到 db.properties，全部走代码默认值。");
    }

    private String raw(String key) {
        String env = System.getenv(envNameOf(key));
        if (env != null && !env.trim().isEmpty()) {
            return env.trim();
        }
        String v = props.getProperty(key);
        if (v != null) {
            v = v.trim();
            // 允许配置文件里写注释行遗留的空格，空串当作未配置
            if (!v.isEmpty()) {
                return v;
            }
        }
        return null;
    }

    /** db.host -> DB_HOST，web.port -> WEB_PORT */
    private String envNameOf(String key) {
        return key.replace('.', '_').toUpperCase();
    }

    private String get(String key, String def) {
        String v = raw(key);
        return v == null ? def : v;
    }

    private int getInt(String key, int def) {
        String v = raw(key);
        if (v == null) {
            return def;
        }
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            System.err.println("[配置] " + key + " 不是整数，用默认值 " + def);
            return def;
        }
    }

    public String profile() {
        return get("db.profile", "tunnel");
    }

    public String host() {
        return get("db.host", "127.0.0.1");
    }

    public int port() {
        return getInt("db.port", 13306);
    }

    public String database() {
        return get("db.name", "xh");
    }

    public String user() {
        return get("db.user", "XXiaer");
    }

    public String password() {
        return get("db.password", "0000");
    }

    public int poolSize() {
        return getInt("db.poolSize", 4);
    }

    public int webPort() {
        return getInt("web.port", 8080);
    }

    /**
     * 支持同时监听多个端口，用逗号分隔，例如 web.port=80,8080。
     *
     * 云端服务器上安全组放行哪个端口不好确定，两个一起听最省事：
     * 用户开 80 能进，开 8080 也能进。
     */
    public int[] webPorts() {
        String raw = raw("web.port");
        if (raw == null) {
            return new int[]{8080};
        }
        java.util.LinkedHashSet<Integer> ports = new java.util.LinkedHashSet<>();
        for (String part : raw.split("[,，\\s]+")) {
            if (part.isEmpty()) {
                continue;
            }
            try {
                ports.add(Integer.parseInt(part));
            } catch (NumberFormatException e) {
                System.err.println("[配置] web.port 里的 " + part + " 不是整数，跳过");
            }
        }
        if (ports.isEmpty()) {
            ports.add(8080);
        }
        int[] out = new int[ports.size()];
        int i = 0;
        for (int p : ports) {
            out[i++] = p;
        }
        return out;
    }

    public String jdbcUrl() {
        return "jdbc:mysql://" + host() + ":" + port() + "/" + database()
                + "?useSSL=false"
                + "&allowPublicKeyRetrieval=true"
                + "&characterEncoding=utf8"
                + "&useUnicode=true"
                + "&serverTimezone=Asia/Shanghai"
                + "&connectTimeout=5000"
                + "&socketTimeout=15000";
    }

    /** 打个不会泄露密码的诊断串，启动时打一次，方便确认到底连的哪个库。 */
    public String describe() {
        return "profile=" + profile()
                + ", target=" + host() + ":" + port() + "/" + database()
                + ", user=" + user();
    }
}
