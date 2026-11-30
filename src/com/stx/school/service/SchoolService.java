package com.stx.school.service;

import com.stx.school.dao.AccountDao;
import com.stx.school.dao.CollegeDao;
import com.stx.school.dao.StatsDao;
import com.stx.school.dao.StudentDao;
import com.stx.school.db.Db;
import com.stx.school.model.College;
import com.stx.school.model.Student;
import com.stx.school.util.ApiException;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

/**
 * 统一业务层。
 *
 * 这里是"两个系统合并"真正发生的地方。原来学院管理和学生管理是两套进程、
 * 两套 DAO、互不知道对方在干什么，于是能互相把数据搞坏。现在它们共用一个
 * 业务层，下面这几条规则是强制的：
 *
 *   1. 学院名称唯一，数据库加了唯一索引，这里再挡一次，报错信息才好看。
 *   2. 学院下还有学生时不许删。要删先把学生转走 —— 这就是原来那 3 条
 *      col_id=4 孤儿数据的来源。
 *   3. 学生必须挂在一个真实存在的学院下，或者明确为空（未分配）。
 *   4. 学生学号是主键，建了就不能改。
 *   5. 删学生会连带删掉它的登录账号，两个动作在同一个事务里。
 */
public class SchoolService {

    private final CollegeDao collegeDao = new CollegeDao();
    private final StudentDao studentDao = new StudentDao();
    private final AccountDao accountDao = new AccountDao();
    private final StatsDao statsDao = new StatsDao();

    // ==================== 学院 ====================

    public List<College> listColleges() throws SQLException {
        return collegeDao.queryAll();
    }

    public College getCollege(int colId) throws SQLException {
        College c = collegeDao.queryById(colId);
        if (c == null) {
            throw ApiException.notFound("没有 id = " + colId + " 的学院");
        }
        return c;
    }

    public College createCollege(String name, String master) throws SQLException {
        String n = Validation.required(name, "学院名称", 128);
        String m = Validation.required(master, "院长", 64);
        if (collegeDao.existsName(n, null)) {
            throw ApiException.conflict("已经有一个叫「" + n + "」的学院了，不能重名");
        }
        College c = new College(0, n, m);
        int id = collegeDao.insert(c);
        c.setColId(id);
        return c;
    }

    public College updateCollege(int colId, String name, String master) throws SQLException {
        College old = getCollege(colId);
        String n = Validation.required(name, "学院名称", 128);
        String m = Validation.required(master, "院长", 64);
        if (collegeDao.existsName(n, colId)) {
            throw ApiException.conflict("已经有一个叫「" + n + "」的学院了，不能重名");
        }
        old.setColName(n);
        old.setColMaster(m);
        collegeDao.update(old);
        return old;
    }

    /**
     * 删除学院。
     *
     * 这是两套系统冲突最严重的地方：原来的 CollegeManager 直接 delete，
     * 学生表里立刻留下一堆指向空气的 col_id。现在先数学生，有就拒绝。
     */
    public void deleteCollege(int colId) throws SQLException {
        College c = getCollege(colId);
        int cnt = collegeDao.countStudents(colId);
        if (cnt > 0) {
            throw ApiException.conflict("「" + c.getColName() + "」下面还有 " + cnt
                    + " 名学生，不能直接删。请先把这些学生转到其他学院，或改成未分配。");
        }
        collegeDao.delete(colId);
    }

    /** 把一个学院的学生整体转到另一个学院，配合删学院用。 */
    public int moveStudents(int fromColId, Integer toColId) throws SQLException {
        getCollege(fromColId);
        if (toColId != null) {
            getCollege(toColId);
            if (toColId == fromColId) {
                throw ApiException.badRequest("源学院和目标学院是同一个");
            }
        }
        StudentDao.Page page = studentDao.query(null, fromColId, null, null, null, false, 1, 100000);
        int moved = 0;
        Db.begin();
        try {
            for (Student s : page.rows) {
                s.setColId(toColId);
                studentDao.update(s);
                moved++;
            }
            Db.commit();
        } catch (SQLException e) {
            Db.rollback();
            throw e;
        }
        return moved;
    }

    // ==================== 学生 ====================

    public StudentDao.Page listStudents(String keyword, Integer colId, Integer minScore,
                                        Integer maxScore, String sortBy, boolean desc,
                                        int page, int size) throws SQLException {
        int p = Math.max(1, page);
        int s = Math.min(200, Math.max(1, size));
        return studentDao.query(keyword, colId, minScore, maxScore, sortBy, desc, p, s);
    }

    public Student getStudent(String stuId) throws SQLException {
        Student s = studentDao.queryById(stuId);
        if (s == null) {
            throw ApiException.notFound("没有学号为 " + stuId + " 的学生");
        }
        return s;
    }

    public Student createStudent(Student input) throws SQLException {
        Student s = normalize(input, true);
        if (studentDao.existsById(s.getStuId())) {
            throw ApiException.conflict("学号 " + s.getStuId() + " 已经存在了，不能重复");
        }
        checkCollege(s.getColId());
        studentDao.insert(s);
        return studentDao.queryById(s.getStuId());
    }

    public Student updateStudent(String stuId, Student input) throws SQLException {
        Student old = getStudent(stuId);
        Student s = normalize(input, false);
        s.setStuId(old.getStuId());
        checkCollege(s.getColId());
        studentDao.update(s);
        return studentDao.queryById(stuId);
    }

    /** 学生自己改资料：只允许改名、手机号、生源地，别的字段不许碰。 */
    public Student updateSelf(String stuId, String name, String mobile, String province) throws SQLException {
        Student old = getStudent(stuId);
        if (name != null && !name.trim().isEmpty()) {
            old.setStuName(Validation.required(name, "姓名", 32));
        }
        if (mobile != null && !mobile.trim().isEmpty()) {
            old.setMobile(Validation.mobile(mobile));
        }
        if (province != null && !province.trim().isEmpty()) {
            old.setProvince(Validation.required(province, "生源省份", 64));
        }
        studentDao.update(old);
        return studentDao.queryById(stuId);
    }

    /** 删学生，连带删账号，一个事务。 */
    public void deleteStudent(String stuId) throws SQLException {
        getStudent(stuId);
        Db.begin();
        try {
            accountDao.deleteByStuId(stuId);
            studentDao.delete(stuId);
            Db.commit();
        } catch (SQLException e) {
            Db.rollback();
            throw e;
        }
    }

    private Student normalize(Student in, boolean requireId) {
        Student s = new Student();
        s.setStuId(requireId ? Validation.stuId(in.getStuId()) : in.getStuId());
        s.setStuName(Validation.required(in.getStuName(), "姓名", 32));
        s.setGender(Validation.gender(in.getGender()));
        s.setMajor(Validation.required(in.getMajor(), "专业", 64));
        s.setMobile(Validation.mobile(in.getMobile()));
        s.setMentor(Validation.required(in.getMentor(), "辅导员", 32));
        s.setProvince(Validation.required(in.getProvince(), "生源省份", 64));
        s.setScore(Validation.score(in.getScore()));
        s.setColId(in.getColId());
        return s;
    }

    /** 学院必须真实存在，允许为空表示未分配。 */
    private void checkCollege(Integer colId) throws SQLException {
        if (colId == null) {
            return;
        }
        if (collegeDao.queryById(colId) == null) {
            throw ApiException.badRequest("没有 id = " + colId + " 的学院，请从列表里选一个");
        }
    }

    // ==================== 统计 ====================

    public Map<String, Object> stats() throws SQLException {
        Map<String, Object> out = statsDao.overview();
        out.put("collegeRanking", statsDao.byCollege());
        out.put("scoreBands", statsDao.scoreBands());
        return out;
    }

    public Map<String, Object> myStats(String stuId) throws SQLException {
        Map<String, Object> out = statsDao.myRank(stuId);
        Student s = getStudent(stuId);
        out.put("colName", s.getColName());
        out.put("colId", s.getColId());
        return out;
    }
}
