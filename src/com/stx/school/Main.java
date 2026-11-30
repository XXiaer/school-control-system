package com.stx.school;

import com.stx.school.config.AppConfig;
import com.stx.school.console.ConsoleApp;
import com.stx.school.db.Db;
import com.stx.school.service.AuthService;
import com.stx.school.web.WebServer;

/**
 * 唯一入口。
 *
 * 用法：
 *   java -cp ... com.stx.school.Main            交互选择
 *   java -cp ... com.stx.school.Main web        直接起网页版
 *   java -cp ... com.stx.school.Main console    直接起控制台版
 *
 * 原来学生和学院各有一个 main，得开两个窗口，现在合并成一个。
 */
public class Main {

    public static void main(String[] args) throws Exception {
        String mode = args.length > 0 ? args[0].toLowerCase() : "";

        System.out.println("==================================================");
        System.out.println(" 校园信息统一管理系统（学生 + 学院）");
        System.out.println(" 配置：" + AppConfig.get().describe());
        System.out.println("==================================================");

        Db.init();
        System.out.println("数据库连接成功：" + Db.health());
        new AuthService().ensureAdmin();

        if (mode.isEmpty()) {
            mode = askMode();
        }

        if ("web".equals(mode)) {
            WebServer server = new WebServer();
            server.start();
            System.out.println();
            StringBuilder urls = new StringBuilder();
            for (int p : AppConfig.get().webPorts()) {
                if (urls.length() > 0) {
                    urls.append("  或  ");
                }
                urls.append("http://127.0.0.1:").append(p);
            }
            System.out.println("浏览器打开 " + urls);
            System.out.println("管理员账号 admin / admin123；学生用学号 + 手机号注册登录。");
            System.out.println("按 Ctrl+C 结束服务。");
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                server.stop();
                Db.shutdown();
            }));
            Thread.currentThread().join();
        } else {
            new ConsoleApp().run();
            Db.shutdown();
        }
    }

    private static String askMode() {
        System.out.println("请选择运行方式：");
        System.out.println("  1. 控制台版（本机菜单操作）");
        System.out.println("  2. 网页版（浏览器里操作，推荐）");
        System.out.print("请输入 1 或 2，直接回车默认网页版：");
        java.util.Scanner sc = new java.util.Scanner(System.in);
        if (!sc.hasNextLine()) {
            return "web";
        }
        String v = sc.nextLine().trim();
        return "1".equals(v) ? "console" : "web";
    }
}
