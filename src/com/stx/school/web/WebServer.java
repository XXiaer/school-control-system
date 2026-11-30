package com.stx.school.web;

import com.stx.school.config.AppConfig;
import com.stx.school.db.Db;
import com.stx.school.model.Account;
import com.stx.school.model.College;
import com.stx.school.model.Student;
import com.stx.school.service.AuthService;
import com.stx.school.service.SchoolService;
import com.stx.school.service.SessionStore;
import com.stx.school.util.ApiException;
import com.stx.school.util.Json;
import com.stx.school.util.PasswordUtil;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * 内置 HTTP 服务。
 *
 * 用 JDK 自带的 com.sun.net.httpserver，不引 Tomcat 也不引 Spring，
 * 一个 java -jar 就能把接口和页面一起跑起来。
 */
public class WebServer {

    private final SchoolService school = new SchoolService();
    private final AuthService auth = new AuthService();
    private final Path webRoot;
    private final List<HttpServer> servers = new ArrayList<>();

    public WebServer() {
        Path p = Paths.get("web");
        this.webRoot = Files.isDirectory(p) ? p : Paths.get(".").toAbsolutePath();
    }

    public void start() throws IOException {
        int[] ports = AppConfig.get().webPorts();
        StringBuilder sb = new StringBuilder();
        for (int port : ports) {
            HttpServer server;
            try {
                server = HttpServer.create(new InetSocketAddress(port), 0);
            } catch (IOException e) {
                // 80 这种低位端口被占用或者没权限时，不要连累其它端口
                System.err.println("[Web] 端口 " + port + " 起不来：" + e.getMessage() + "（跳过）");
                continue;
            }
            server.setExecutor(Executors.newFixedThreadPool(8));
            server.createContext("/", this::handle);
            server.start();
            servers.add(server);
            if (sb.length() > 0) {
                sb.append("、");
            }
            sb.append("http://127.0.0.1:").append(port);
        }
        if (servers.isEmpty()) {
            throw new IOException("所有端口都没起来，检查 web.port 配置和端口占用");
        }
        System.out.println("[Web] 已启动：" + sb);
        System.out.println("[Web] 数据库：" + Db.health());
    }

    public void stop() {
        for (HttpServer s : servers) {
            s.stop(0);
        }
        servers.clear();
    }

    // ==================== 总入口 ====================

    private void handle(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        String method = ex.getRequestMethod();
        try {
            if (path.startsWith("/api/")) {
                Map<String, Object> data = route(ex, path, method);
                ok(ex, data);
            } else {
                serveStatic(ex, path);
            }
        } catch (ApiException e) {
            fail(ex, e.getStatus(), e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            fail(ex, 500, "服务端出错：" + msg);
        } finally {
            ex.close();
        }
    }

    // ==================== 路由 ====================

    private Map<String, Object> route(HttpExchange ex, String path, String method) throws Exception {
        // ---------- 不需要登录 ----------
        if ("/api/health".equals(path)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("db", Db.health());
            m.put("config", AppConfig.get().describe());
            m.put("online", SessionStore.online());
            return m;
        }
        if ("/api/auth/register".equals(path) && "POST".equals(method)) {
            Map<String, Object> body = body(ex);
            auth.register(Json.str(body, "stuId"), Json.str(body, "mobile"), Json.str(body, "confirmMobile"));
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("message", "注册成功，账号是你的学号，密码是手机号");
            return m;
        }
        if ("/api/auth/login".equals(path) && "POST".equals(method)) {
            Map<String, Object> body = body(ex);
            Account a = auth.login(Json.str(body, "account"), Json.str(body, "password"));
            String token = PasswordUtil.newToken();
            String display = a.getAccount();
            if (a.isAdmin()) {
                display = "管理员";
            } else {
                try {
                    display = school.getStudent(a.getStuId()).getStuName();
                } catch (Exception ignore) {
                    // 档案查不到就用学号顶上
                }
            }
            SessionStore.create(token, a, display);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("token", token);
            m.put("account", a.getAccount());
            m.put("role", a.getRole());
            m.put("stuId", a.getStuId());
            m.put("displayName", display);
            return m;
        }

        // ---------- 以下都要登录 ----------
        SessionStore.Session session = requireSession(ex);

        if ("/api/auth/logout".equals(path) && "POST".equals(method)) {
            SessionStore.remove(session.token);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("message", "已退出");
            return m;
        }
        if ("/api/auth/me".equals(path)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("account", session.account);
            m.put("role", session.role);
            m.put("stuId", session.stuId);
            m.put("displayName", session.displayName);
            return m;
        }
        if ("/api/auth/password".equals(path) && "POST".equals(method)) {
            Map<String, Object> body = body(ex);
            auth.changePassword(session.account, Json.str(body, "oldPassword"), Json.str(body, "newPassword"));
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("message", "密码已修改");
            return m;
        }

        // ---------- 学院 ----------
        if ("/api/colleges".equals(path)) {
            if ("GET".equals(method)) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("list", collegesToMaps(school.listColleges()));
                return m;
            }
            if ("POST".equals(method)) {
                requireAdmin(session);
                Map<String, Object> body = body(ex);
                College c = school.createCollege(Json.str(body, "colName"), Json.str(body, "colMaster"));
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("message", "学院已新增");
                m.put("data", collegeToMap(c, 0));
                return m;
            }
        }
        if (path.startsWith("/api/colleges/")) {
            String rest = path.substring("/api/colleges/".length());
            if (rest.endsWith("/move-students") && "POST".equals(method)) {
                requireAdmin(session);
                int id = Integer.parseInt(rest.substring(0, rest.length() - "/move-students".length()));
                Map<String, Object> body = body(ex);
                Integer to = Json.intOrNull(body, "toColId");
                int moved = school.moveStudents(id, to);
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("message", "已转移 " + moved + " 名学生");
                return m;
            }
            int id = parseId(rest);
            if ("PUT".equals(method)) {
                requireAdmin(session);
                Map<String, Object> body = body(ex);
                College c = school.updateCollege(id, Json.str(body, "colName"), Json.str(body, "colMaster"));
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("message", "学院已修改");
                m.put("data", collegeToMap(c, school.getCollege(id).getStudentCount()));
                return m;
            }
            if ("DELETE".equals(method)) {
                requireAdmin(session);
                school.deleteCollege(id);
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("message", "学院已删除");
                return m;
            }
            if ("GET".equals(method)) {
                College c = school.getCollege(id);
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("data", collegeToMap(c, 0));
                return m;
            }
        }

        // ---------- 学生 ----------
        if ("/api/students".equals(path)) {
            if ("GET".equals(method)) {
                Map<String, String> q = query(ex);
                int page = intOf(q.get("page"), 1);
                int size = intOf(q.get("size"), 20);
                Integer colId = q.get("colId") == null ? null : intOf(q.get("colId"), 0);
                Integer minScore = q.get("minScore") == null || q.get("minScore").isEmpty() ? null : intOf(q.get("minScore"), 0);
                Integer maxScore = q.get("maxScore") == null || q.get("maxScore").isEmpty() ? null : intOf(q.get("maxScore"), 100);
                String keyword = q.get("keyword");
                String sortBy = q.get("sortBy");
                boolean desc = "desc".equalsIgnoreCase(q.getOrDefault("order", "asc"));
                if (!session.isAdmin()) {
                    // 学生只能看到自己那条
                    Map<String, Object> m = new LinkedHashMap<>();
                    List<Map<String, Object>> one = new ArrayList<>();
                    if (session.stuId != null) {
                        one.add(studentToMap(school.getStudent(session.stuId)));
                    }
                    m.put("list", one);
                    m.put("total", one.size());
                    m.put("page", 1);
                    m.put("size", one.size());
                    return m;
                }
                com.stx.school.dao.StudentDao.Page p =
                        school.listStudents(keyword, colId, minScore, maxScore, sortBy, desc, page, size);
                Map<String, Object> m = new LinkedHashMap<>();
                List<Map<String, Object>> rows = new ArrayList<>();
                for (Student s : p.rows) {
                    rows.add(studentToMap(s));
                }
                m.put("list", rows);
                m.put("total", p.total);
                m.put("page", page);
                m.put("size", size);
                return m;
            }
            if ("POST".equals(method)) {
                requireAdmin(session);
                Map<String, Object> body = body(ex);
                Student s = school.createStudent(studentFromMap(body));
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("message", "学生已新增");
                m.put("data", studentToMap(s));
                return m;
            }
        }
        if (path.startsWith("/api/students/")) {
            String id = path.substring("/api/students/".length());
            if ("GET".equals(method)) {
                if (!session.isAdmin() && !id.equals(session.stuId)) {
                    throw ApiException.forbidden("只能查看自己的档案");
                }
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("data", studentToMap(school.getStudent(id)));
                return m;
            }
            if ("PUT".equals(method)) {
                Map<String, Object> body = body(ex);
                if (session.isAdmin()) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("message", "学生信息已更新");
                    m.put("data", studentToMap(school.updateStudent(id, studentFromMap(body))));
                    return m;
                }
                if (!id.equals(session.stuId)) {
                    throw ApiException.forbidden("只能修改自己的档案");
                }
                Student s = school.updateSelf(id,
                        Json.str(body, "stuName"), Json.str(body, "mobile"), Json.str(body, "province"));
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("message", "资料已更新");
                m.put("data", studentToMap(s));
                return m;
            }
            if ("DELETE".equals(method)) {
                requireAdmin(session);
                school.deleteStudent(id);
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("message", "学生已删除");
                return m;
            }
        }

        // ---------- 统计 ----------
        if ("/api/stats".equals(path)) {
            requireAdmin(session);
            return school.stats();
        }
        if ("/api/stats/me".equals(path)) {
            if (session.stuId == null) {
                throw ApiException.badRequest("管理员没有个人统计");
            }
            return school.myStats(session.stuId);
        }

        // ---------- 已注册名单 ----------
        if ("/api/accounts".equals(path)) {
            requireAdmin(session);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("list", auth.whoRegistered());
            m.put("total", auth.whoRegistered().size());
            return m;
        }
        if (path.startsWith("/api/accounts/") && path.endsWith("/reset-password") && "POST".equals(method)) {
            requireAdmin(session);
            String id = path.substring("/api/accounts/".length(), path.length() - "/reset-password".length());
            auth.resetToMobile(id);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("message", "已把 " + id + " 的密码重置为他的手机号");
            return m;
        }

        throw ApiException.notFound("没有这个接口：" + method + " " + path);
    }

    // ==================== 权限 ====================

    private SessionStore.Session requireSession(HttpExchange ex) {
        String token = ex.getRequestHeaders().getFirst("X-Auth-Token");
        if (token == null) {
            String cookie = ex.getRequestHeaders().getFirst("Cookie");
            if (cookie != null) {
                for (String part : cookie.split(";")) {
                    String[] kv = part.trim().split("=", 2);
                    if (kv.length == 2 && "scs_token".equals(kv[0])) {
                        token = kv[1];
                    }
                }
            }
        }
        SessionStore.Session s = SessionStore.get(token);
        if (s == null) {
            throw ApiException.unauthorized("请先登录");
        }
        return s;
    }

    private void requireAdmin(SessionStore.Session s) {
        if (!s.isAdmin()) {
            throw ApiException.forbidden("这个操作只有管理员能做");
        }
    }

    // ==================== 序列化 ====================

    private List<Map<String, Object>> collegesToMaps(List<College> list) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (College c : list) {
            out.add(collegeToMap(c, c.getStudentCount()));
        }
        return out;
    }

    private Map<String, Object> collegeToMap(College c, int count) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("colId", c.getColId());
        m.put("colName", c.getColName());
        m.put("colMaster", c.getColMaster());
        m.put("studentCount", count);
        return m;
    }

    private Map<String, Object> studentToMap(Student s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("stuId", s.getStuId());
        m.put("stuName", s.getStuName());
        m.put("gender", s.getGender());
        m.put("major", s.getMajor());
        m.put("mobile", s.getMobile());
        m.put("mentor", s.getMentor());
        m.put("province", s.getProvince());
        m.put("score", s.getScore());
        m.put("colId", s.getColId());
        m.put("colName", s.getColName());
        return m;
    }

    private Student studentFromMap(Map<String, Object> m) {
        Student s = new Student();
        s.setStuId(Json.str(m, "stuId"));
        s.setStuName(Json.str(m, "stuName"));
        s.setGender(Json.str(m, "gender"));
        s.setMajor(Json.str(m, "major"));
        s.setMobile(Json.str(m, "mobile"));
        s.setMentor(Json.str(m, "mentor"));
        s.setProvince(Json.str(m, "province"));
        Integer score = Json.intOrNull(m, "score");
        s.setScore(score == null ? 0 : score);
        s.setColId(Json.intOrNull(m, "colId"));
        return s;
    }

    // ==================== 工具 ====================

    private void ok(HttpExchange ex, Object data) throws IOException {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("success", true);
        m.put("data", data);
        send(ex, 200, Json.stringify(m));
    }

    private void fail(HttpExchange ex, int status, String message) throws IOException {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("success", false);
        m.put("message", message);
        send(ex, status, Json.stringify(m));
    }

    private void send(HttpExchange ex, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private Map<String, Object> body(HttpExchange ex) throws IOException {
        InputStream in = ex.getRequestBody();
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] tmp = new byte[4096];
        int n;
        while ((n = in.read(tmp)) > 0) {
            buf.write(tmp, 0, n);
        }
        String text = new String(buf.toByteArray(), StandardCharsets.UTF_8).trim();
        return Json.parseObject(text);
    }

    private Map<String, String> query(HttpExchange ex) {
        Map<String, String> map = new HashMap<>();
        String q = ex.getRequestURI().getRawQuery();
        if (q == null || q.isEmpty()) {
            return map;
        }
        for (String part : q.split("&")) {
            String[] kv = part.split("=", 2);
            if (kv.length == 2) {
                try {
                    map.put(URLDecoder.decode(kv[0], "UTF-8"), URLDecoder.decode(kv[1], "UTF-8"));
                } catch (Exception ignore) {
                    map.put(kv[0], kv[1]);
                }
            }
        }
        return map;
    }

    private int intOf(String v, int def) {
        try {
            return Integer.parseInt(v);
        } catch (Exception e) {
            return def;
        }
    }

    private int parseId(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            throw ApiException.badRequest("id 必须是数字：" + s);
        }
    }

    // ==================== 静态文件 ====================

    private void serveStatic(HttpExchange ex, String path) throws IOException {
        if ("/".equals(path) || path.isEmpty()) {
            path = "/index.html";
        }
        // 防目录穿越
        if (path.contains("..")) {
            fail(ex, 400, "非法路径");
            return;
        }
        Path file = webRoot.resolve(path.substring(1)).normalize();
        if (!file.startsWith(webRoot.normalize()) || !Files.isRegularFile(file)) {
            // 单页应用：未知路径都回 index.html
            file = webRoot.resolve("index.html");
            if (!Files.isRegularFile(file)) {
                fail(ex, 404, "页面不存在");
                return;
            }
        }
        byte[] bytes = Files.readAllBytes(file);
        ex.getResponseHeaders().set("Content-Type", contentType(file.toString()) + "; charset=utf-8");
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private String contentType(String name) {
        String n = name.toLowerCase();
        if (n.endsWith(".html") || n.endsWith(".htm")) {
            return "text/html";
        }
        if (n.endsWith(".css")) {
            return "text/css";
        }
        if (n.endsWith(".js")) {
            return "application/javascript";
        }
        if (n.endsWith(".json")) {
            return "application/json";
        }
        if (n.endsWith(".svg")) {
            return "image/svg+xml";
        }
        if (n.endsWith(".png")) {
            return "image/png";
        }
        if (n.endsWith(".ico")) {
            return "image/x-icon";
        }
        if (n.endsWith(".woff2")) {
            return "font/woff2";
        }
        if (n.endsWith(".woff")) {
            return "font/woff";
        }
        if (n.endsWith(".ttf")) {
            return "font/ttf";
        }
        return "text/plain";
    }
}
