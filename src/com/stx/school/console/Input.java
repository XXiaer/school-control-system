package com.stx.school.console;

import java.util.Scanner;
import java.util.function.Function;

/**
 * 控制台输入助手。
 *
 * 原来 StudentManager 和 CollegeManager 里各有一份 readLine / askYesNo /
 * askNonEmpty / askIntValue，逻辑差不多但又不太一样。现在合成一份。
 */
class Input {

    private final Scanner sc = new Scanner(System.in);
    private static final int MAX_RETRY = 3;

    /** 读一行。输入流结束（管道喂完了）就直接退出程序。 */
    String line(String tip) {
        System.out.println(tip);
        if (!sc.hasNextLine()) {
            System.out.println("输入已结束，程序退出。");
            System.exit(0);
        }
        return sc.nextLine().trim();
    }

    /** 必填字符串。current 不为空时，直接回车表示保持不变。 */
    String value(String label, String current, int maxLen) {
        for (int i = 0; i < MAX_RETRY; i++) {
            String tip = current == null
                    ? label
                    : label + "（当前：" + current + "，直接回车保持不变）";
            String v = line(tip);
            if (v.isEmpty()) {
                if (current != null) {
                    return current;
                }
                System.out.println("不能为空（还剩 " + (MAX_RETRY - 1 - i) + " 次）。");
                continue;
            }
            if (v.length() > maxLen) {
                System.out.println("最多 " + maxLen + " 个字，你输了 " + v.length()
                        + " 个（还剩 " + (MAX_RETRY - 1 - i) + " 次）。");
                continue;
            }
            return v;
        }
        return null;
    }

    /** 带校验的字符串，校验器返回 null 表示通过，否则返回错误提示。 */
    String value(String label, String current, int maxLen, Function<String, String> rule) {
        for (int i = 0; i < MAX_RETRY; i++) {
            String v = value(label, current, maxLen);
            if (v == null) {
                return null;
            }
            if (current != null && v.equals(current)) {
                return v;
            }
            String err = rule == null ? null : rule.apply(v);
            if (err == null) {
                return v;
            }
            System.out.println(err + "（还剩 " + (MAX_RETRY - 1 - i) + " 次）。");
        }
        return null;
    }

    Integer number(String label, Integer current, int min, int max) {
        for (int i = 0; i < MAX_RETRY; i++) {
            String tip = current == null
                    ? label + "（" + min + "-" + max + "）"
                    : label + "（当前：" + current + "，直接回车保持不变）";
            String v = line(tip);
            if (v.isEmpty()) {
                if (current != null) {
                    return current;
                }
                System.out.println("不能为空（还剩 " + (MAX_RETRY - 1 - i) + " 次）。");
                continue;
            }
            try {
                int n = Integer.parseInt(v);
                if (n < min || n > max) {
                    System.out.println("要在 " + min + " 到 " + max + " 之间（还剩 "
                            + (MAX_RETRY - 1 - i) + " 次）。");
                    continue;
                }
                return n;
            } catch (NumberFormatException e) {
                System.out.println("请输入整数（还剩 " + (MAX_RETRY - 1 - i) + " 次）。");
            }
        }
        return null;
    }

    boolean yesNo(String tip) {
        for (int i = 0; i < MAX_RETRY; i++) {
            String v = line(tip + "（y 确认 / n 取消）");
            if ("y".equalsIgnoreCase(v)) {
                return true;
            }
            if ("n".equalsIgnoreCase(v)) {
                return false;
            }
            System.out.println("只能填 y 或 n（还剩 " + (MAX_RETRY - 1 - i) + " 次）。");
        }
        System.out.println("没看懂，按取消处理。");
        return false;
    }
}
