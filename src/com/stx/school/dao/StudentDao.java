package com.stx.school.dao;

import com.stx.school.db.Db;
import com.stx.school.model.Student;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 学生数据访问。
 *
 * 原来 StudentDAO 里每个方法各写一遍连接和关闭，这里收成一套。
 * 查询统一走 join，把学院名一起带出来，前端不用再发一次请求。
 */
public class StudentDao {

    private static final String BASE_SELECT =
            "select s.stu_id, s.stu_name, s.gender, s.major, s.mobile, s.mentor, s.province,"
                    + " s.score, s.col_id, c.col_name"
                    + " from t_student s left join t_college c on c.col_id = s.col_id";

    private Student map(ResultSet rs) throws SQLException {
        Student s = new Student(
                rs.getString("stu_id"),
                rs.getString("stu_name"),
                rs.getString("gender"),
                rs.getString("major"),
                rs.getString("mobile"),
                rs.getString("mentor"),
                rs.getString("province"),
                rs.getInt("score"),
                (Integer) rs.getObject("col_id"));
        s.setColName(rs.getString("col_name"));
        return s;
    }

    public Student queryById(String stuId) throws SQLException {
        String sql = BASE_SELECT + " where s.stu_id = ?";
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, stuId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        } finally {
            Db.release(conn);
        }
    }

    /** 分页查询的结果：当前页数据 + 满足条件的总数。 */
    public static class Page {
        public List<Student> rows = new ArrayList<>();
        public int total;
    }

    /**
     * 条件分页查询。
     *
     * 排序字段用白名单，绝不把前端传来的字符串直接拼进 SQL。
     */
    public Page query(String keyword, Integer colId, Integer minScore, Integer maxScore,
                      String sortBy, boolean desc, int page, int size) throws SQLException {
        StringBuilder where = new StringBuilder(" where 1 = 1");
        List<Object> args = new ArrayList<>();

        if (keyword != null && !keyword.trim().isEmpty()) {
            where.append(" and (s.stu_name like ? or s.stu_id like ? or s.major like ? or s.mentor like ?)");
            String like = "%" + keyword.trim() + "%";
            args.add(like);
            args.add(like);
            args.add(like);
            args.add(like);
        }
        if (colId != null) {
            if (colId == 0) {
                // 0 约定为"未分配学院"
                where.append(" and s.col_id is null");
            } else {
                where.append(" and s.col_id = ?");
                args.add(colId);
            }
        }
        if (minScore != null) {
            where.append(" and s.score >= ?");
            args.add(minScore);
        }
        if (maxScore != null) {
            where.append(" and s.score <= ?");
            args.add(maxScore);
        }

        String order = orderClause(sortBy, desc);

        Page result = new Page();
        Connection conn = Db.borrow();
        try {
            try (PreparedStatement ps = conn.prepareStatement("select count(*) from t_student s" + where)) {
                bind(ps, args);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        result.total = rs.getInt(1);
                    }
                }
            }
            String sql = BASE_SELECT + where + order + " limit ? offset ?";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                int idx = bind(ps, args);
                ps.setInt(idx++, size);
                ps.setInt(idx, Math.max(0, (page - 1) * size));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.rows.add(map(rs));
                    }
                }
            }
        } finally {
            Db.release(conn);
        }
        return result;
    }

    private String orderClause(String sortBy, boolean desc) {
        Map<String, String> allowed = new HashMap<>();
        allowed.put("stuId", "s.stu_id");
        allowed.put("stuName", "s.stu_name");
        allowed.put("score", "s.score");
        allowed.put("major", "s.major");
        allowed.put("colId", "s.col_id");
        String col = allowed.get(sortBy == null ? "" : sortBy);
        if (col == null) {
            col = "s.stu_id";
        }
        return " order by " + col + (desc ? " desc" : " asc") + ", s.stu_id asc";
    }

    private int bind(PreparedStatement ps, List<Object> args) throws SQLException {
        int idx = 1;
        for (Object a : args) {
            if (a instanceof Integer) {
                ps.setInt(idx++, (Integer) a);
            } else {
                ps.setString(idx++, String.valueOf(a));
            }
        }
        return idx;
    }

    public boolean existsById(String stuId) throws SQLException {
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement("select 1 from t_student where stu_id = ?")) {
            ps.setString(1, stuId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } finally {
            Db.release(conn);
        }
    }

    public int insert(Student s) throws SQLException {
        String sql = "insert into t_student(stu_id, stu_name, gender, major, mobile, mentor, province, score, col_id)"
                + " values(?,?,?,?,?,?,?,?,?)";
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, s.getStuId());
            ps.setString(2, s.getStuName());
            ps.setString(3, s.getGender());
            ps.setString(4, s.getMajor());
            ps.setString(5, s.getMobile());
            ps.setString(6, s.getMentor());
            ps.setString(7, s.getProvince());
            ps.setInt(8, s.getScore());
            if (s.getColId() == null) {
                ps.setNull(9, java.sql.Types.INTEGER);
            } else {
                ps.setInt(9, s.getColId());
            }
            return ps.executeUpdate();
        } finally {
            Db.release(conn);
        }
    }

    /** 学号是主键，不参与更新。 */
    public int update(Student s) throws SQLException {
        String sql = "update t_student set stu_name = ?, gender = ?, major = ?, mobile = ?,"
                + " mentor = ?, province = ?, score = ?, col_id = ? where stu_id = ?";
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, s.getStuName());
            ps.setString(2, s.getGender());
            ps.setString(3, s.getMajor());
            ps.setString(4, s.getMobile());
            ps.setString(5, s.getMentor());
            ps.setString(6, s.getProvince());
            ps.setInt(7, s.getScore());
            if (s.getColId() == null) {
                ps.setNull(8, java.sql.Types.INTEGER);
            } else {
                ps.setInt(8, s.getColId());
            }
            ps.setString(9, s.getStuId());
            return ps.executeUpdate();
        } finally {
            Db.release(conn);
        }
    }

    public int delete(String stuId) throws SQLException {
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement("delete from t_student where stu_id = ?")) {
            ps.setString(1, stuId);
            return ps.executeUpdate();
        } finally {
            Db.release(conn);
        }
    }
}
