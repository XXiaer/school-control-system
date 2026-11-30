package com.stx.school.service;

import com.stx.school.util.ApiException;

/**
 * 字段校验。
 *
 * 原来 StudentManager 和 CollegeManager 各写一套提示语，说法还不一样。
 * 现在只留一份，控制台和网页提示的都是同一句话。
 */
final class Validation {

    private Validation() {
    }

    static String required(String value, String label, int maxLen) {
        if (value == null || value.trim().isEmpty()) {
            throw ApiException.badRequest(label + "不能为空");
        }
        String v = value.trim();
        if (v.length() > maxLen) {
            throw ApiException.badRequest(label + "最多 " + maxLen + " 个字，你填了 " + v.length() + " 个");
        }
        return v;
    }

    static String gender(String value) {
        String v = required(value, "性别", 3);
        if (!"男".equals(v) && !"女".equals(v)) {
            throw ApiException.badRequest("性别只能填男或女");
        }
        return v;
    }

    static String mobile(String value) {
        String v = required(value, "手机号", 11);
        if (!v.matches("\\d{11}")) {
            throw ApiException.badRequest("手机号必须是 11 位数字");
        }
        return v;
    }

    static int score(Integer value) {
        if (value == null) {
            throw ApiException.badRequest("成绩不能为空");
        }
        if (value < 0 || value > 100) {
            throw ApiException.badRequest("成绩要在 0 到 100 之间");
        }
        return value;
    }

    static String stuId(String value) {
        String v = required(value, "学号", 16);
        if (!v.matches("[0-9A-Za-z]+")) {
            throw ApiException.badRequest("学号只能是数字或字母");
        }
        return v;
    }
}
