package com.stx.school.console;

import com.stx.school.dao.StudentDao;
import com.stx.school.model.College;
import com.stx.school.model.Student;
import com.stx.school.service.SchoolService;
import com.stx.school.util.ApiException;

import java.util.List;
import java.util.Map;

/**
 * 统一控制台界面。
 *
 * 原来的 学生信息管理 和 学院信息管理 是两个独立的 main，各开一个进程。
 * 现在是一个菜单，学院和学生放在一起，切来切去不用重开程序，
 * 也不会出现"这边刚删了学院，那边还不知道"的情况。
 */
public class ConsoleApp {

    private final Input in = new Input();
    private final SchoolService service = new SchoolService();

    public void run() {
        while (true) {
            printMenu();
            String choice = in.line("请选择");
            try {
                switch (choice) {
                    case "1":
                        addCollege();
                        break;
                    case "2":
                        deleteCollege();
                        break;
                    case "3":
                        updateCollege();
                        break;
                    case "4":
                        listColleges();
                        break;
                    case "5":
                        addStudent();
                        break;
                    case "6":
                        deleteStudent();
                        break;
                    case "7":
                        updateStudent();
                        break;
                    case "8":
                        listStudents();
                        break;
                    case "9":
                        findStudent();
                        break;
                    case "10":
                        searchStudents();
                        break;
                    case "11":
                        studentsByCollege();
                        break;
                    case "12":
                        stats();
                        break;
                    case "0":
                        System.out.println("已退出，再见。");
                        return;
                    default:
                        System.out.println("没有这个选项，请重新选择。");
                }
            } catch (ApiException e) {
                System.out.println("[拒绝] " + e.getMessage());
            } catch (Exception e) {
                System.out.println("[错误] " + e.getMessage());
            }
        }
    }

    private void printMenu() {
        System.out.println();
        System.out.println("========== 校园信息统一管理系统 ==========");
        System.out.println("  ------ 学院 ------");
        System.out.println("   1. 新增学院        2. 删除学院");
        System.out.println("   3. 修改学院        4. 学院列表");
        System.out.println("  ------ 学生 ------");
        System.out.println("   5. 新增学生        6. 删除学生");
        System.out.println("   7. 修改学生        8. 学生列表");
        System.out.println("   9. 按学号查询     10. 条件搜索");
        System.out.println("  11. 按学院查学生");
        System.out.println("  ------ 其它 ------");
        System.out.println("  12. 统计概览         0. 退出");
        System.out.println("==========================================");
    }

    // ==================== 学院 ====================

    private void addCollege() throws Exception {
        String name = in.value("请输入学院名称", null, 128);
        if (name == null) {
            return;
        }
        String master = in.value("请输入院长", null, 64);
        if (master == null) {
            return;
        }
        College c = service.createCollege(name, master);
        System.out.println("新增成功，学院 id = " + c.getColId());
    }

    private void deleteCollege() throws Exception {
        Integer id = in.number("请输入要删除的学院 id", null, 1, 999999);
        if (id == null) {
            return;
        }
        College c = service.getCollege(id);
        System.out.println("当前学院：" + c.getColName() + "，院长 " + c.getColMaster()
                + "，名下 " + c.getStudentCount() + " 名学生");
        if (!in.yesNo("确定删除吗")) {
            System.out.println("已取消。");
            return;
        }
        service.deleteCollege(id);
        System.out.println("删除成功。");
    }

    private void updateCollege() throws Exception {
        Integer id = in.number("请输入要修改的学院 id", null, 1, 999999);
        if (id == null) {
            return;
        }
        College old = service.getCollege(id);
        String name = in.value("请输入学院名称", old.getColName(), 128);
        if (name == null) {
            return;
        }
        String master = in.value("请输入院长", old.getColMaster(), 64);
        if (master == null) {
            return;
        }
        service.updateCollege(id, name, master);
        System.out.println("修改成功。");
    }

    private void listColleges() throws Exception {
        List<College> list = service.listColleges();
        if (list.isEmpty()) {
            System.out.println("学院表里一个学院都没有。");
            return;
        }
        System.out.println("col_id\tcol_name\tcol_master\t学生数");
        for (College c : list) {
            System.out.println(c + "\t" + c.getStudentCount());
        }
        System.out.println("共 " + list.size() + " 个学院。");
    }

    // ==================== 学生 ====================

    private void addStudent() throws Exception {
        String stuId = in.value("请输入学号", null, 16);
        if (stuId == null) {
            return;
        }
        Student s = collect(stuId, null);
        if (s == null) {
            return;
        }
        service.createStudent(s);
        System.out.println("新增成功。");
    }

    private void deleteStudent() throws Exception {
        String stuId = in.value("请输入要删除的学号", null, 16);
        if (stuId == null) {
            return;
        }
        Student old = service.getStudent(stuId);
        System.out.println("即将删除：" + old + "（" + safe(old.getColName()) + "）");
        if (!in.yesNo("确定删除吗")) {
            System.out.println("已取消。");
            return;
        }
        service.deleteStudent(stuId);
        System.out.println("删除成功。");
    }

    private void updateStudent() throws Exception {
        String stuId = in.value("请输入要修改的学号", null, 16);
        if (stuId == null) {
            return;
        }
        Student old = service.getStudent(stuId);
        System.out.println("当前信息：" + old);
        System.out.println("（下面每一项都可以直接回车保持不变）");
        Student s = collect(stuId, old);
        if (s == null) {
            return;
        }
        service.updateStudent(stuId, s);
        System.out.println("修改成功。");
    }

    private void findStudent() throws Exception {
        String stuId = in.value("请输入要查询的学号", null, 16);
        if (stuId == null) {
            return;
        }
        printStudents(java.util.Collections.singletonList(service.getStudent(stuId)));
    }

    private void searchStudents() throws Exception {
        String kw = in.value("请输入关键字（姓名 / 学号 / 专业 / 辅导员，留空则看全部）",
                "", 64);
        String keyword = (kw == null || kw.isEmpty()) ? null : kw;
        StudentDao.Page page = service.listStudents(keyword, null, null, null, "stuId", false, 1, 200);
        printStudents(page.rows);
        System.out.println("共 " + page.total + " 条。");
    }

    private void studentsByCollege() throws Exception {
        listColleges();
        Integer colId = in.number("请输入学院 id（0 表示未分配学院的学生）", null, 0, 999999);
        if (colId == null) {
            return;
        }
        StudentDao.Page page = service.listStudents(null, colId, null, null, "stuId", false, 1, 500);
        printStudents(page.rows);
        System.out.println("共 " + page.total + " 条。");
    }

    private void listStudents() throws Exception {
        StudentDao.Page page = service.listStudents(null, null, null, null, "stuId", false, 1, 500);
        printStudents(page.rows);
        System.out.println("共 " + page.total + " 条。");
    }

    private Student collect(String stuId, Student old) {
        String name = in.value("请输入姓名", old == null ? null : old.getStuName(), 32);
        if (name == null) {
            return null;
        }
        String gender = in.value("请输入性别", old == null ? null : old.getGender(), 3,
                v -> "男".equals(v) || "女".equals(v) ? null : "性别只能填男或女");
        if (gender == null) {
            return null;
        }
        String major = in.value("请输入专业", old == null ? null : old.getMajor(), 64);
        if (major == null) {
            return null;
        }
        String mobile = in.value("请输入手机号", old == null ? null : old.getMobile(), 11,
                v -> v.matches("\\d{11}") ? null : "手机号必须是 11 位数字");
        if (mobile == null) {
            return null;
        }
        String mentor = in.value("请输入辅导员", old == null ? null : old.getMentor(), 32);
        if (mentor == null) {
            return null;
        }
        String province = in.value("请输入生源省份", old == null ? null : old.getProvince(), 64);
        if (province == null) {
            return null;
        }
        Integer score = in.number("请输入成绩", old == null ? null : old.getScore(), 0, 100);
        if (score == null) {
            return null;
        }
        Integer colId = askCollege(old == null ? null : old.getColId());
        if (colId == null && !allowNullCollege) {
            return null;
        }
        Student s = new Student(stuId, name, gender, major, mobile, mentor, province, score, colId);
        return s;
    }

    /** 让用户选学院时标记"这次明确选了未分配"，否则空值会被当成放弃输入。 */
    private boolean allowNullCollege = false;

    private Integer askCollege(Integer current) {
        allowNullCollege = false;
        try {
            List<College> colleges = service.listColleges();
            if (colleges.isEmpty()) {
                System.out.println("学院表里一个学院都没有，这名学生会先记成「未分配学院」。");
                allowNullCollege = true;
                return null;
            }
            System.out.println("可选学院（输入 0 表示未分配）：");
            for (College c : colleges) {
                System.out.println("  " + c + "  人数 " + c.getStudentCount());
            }
            for (int i = 0; i < 3; i++) {
                String tip = current == null
                        ? "请输入所属学院 id"
                        : "请输入所属学院 id（当前：" + current + "，直接回车保持不变）";
                String v = in.line(tip);
                if (v.isEmpty()) {
                    if (current != null) {
                        return current;
                    }
                    System.out.println("不能为空（还剩 " + (2 - i) + " 次）。");
                    continue;
                }
                int id;
                try {
                    id = Integer.parseInt(v);
                } catch (NumberFormatException e) {
                    System.out.println("请输入整数（还剩 " + (2 - i) + " 次）。");
                    continue;
                }
                if (id == 0) {
                    allowNullCollege = true;
                    return null;
                }
                for (College c : colleges) {
                    if (c.getColId() == id) {
                        return id;
                    }
                }
                System.out.println("没有 id = " + id + " 的学院（还剩 " + (2 - i) + " 次）。");
            }
            return null;
        } catch (Exception e) {
            System.out.println("[错误] 读取学院列表失败：" + e.getMessage());
            return null;
        }
    }

    private void printStudents(List<Student> list) {
        if (list == null || list.isEmpty()) {
            System.out.println("没有查到任何数据。");
            return;
        }
        System.out.println("stu_id\t\tstu_name\tgender\tmajor\tmobile\t\tmentor\tprovince\tscore\t学院");
        for (Student s : list) {
            System.out.println(s.getStuId() + "\t" + s.getStuName() + "\t" + s.getGender()
                    + "\t" + s.getMajor() + "\t" + s.getMobile() + "\t" + s.getMentor()
                    + "\t" + s.getProvince() + "\t" + s.getScore() + "\t" + safe(s.getColName()));
        }
    }

    private String safe(String v) {
        return v == null ? "未分配" : v;
    }

    // ==================== 统计 ====================

    @SuppressWarnings("unchecked")
    private void stats() throws Exception {
        Map<String, Object> st = service.stats();
        System.out.println("学生总数：" + st.get("total")
                + "，学院数：" + st.get("colleges")
                + "，平均分：" + st.get("avgScore")
                + "，未分配：" + st.get("unassigned"));
        System.out.println("---- 学院分布 ----");
        System.out.println("col_id\tcol_name\t人数\t平均分");
        for (Object o : (List<Object>) st.get("collegeRanking")) {
            Map<String, Object> row = (Map<String, Object>) o;
            System.out.println(row.get("colId") + "\t" + row.get("colName")
                    + "\t" + row.get("studentCount") + "\t" + row.get("avgScore"));
        }
        System.out.println("---- 分数段 ----");
        for (Object o : (List<Object>) st.get("scoreBands")) {
            Map<String, Object> row = (Map<String, Object>) o;
            System.out.println("  " + row.get("label") + " : " + row.get("count") + " 人");
        }
    }
}
