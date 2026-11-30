package com.stx.school.dao;

import com.stx.school.db.Db;
import com.stx.school.model.College;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/** 学院数据访问。所有 SQL 只写这一份，控制台和 Web 共用。 */
public class CollegeDao {

    private College map(ResultSet rs) throws SQLException {
        return new College(rs.getInt("col_id"), rs.getString("col_name"), rs.getString("col_master"));
    }

    /** 查全部，同时带出每个学院的学生数。 */
    public List<College> queryAll() throws SQLException {
        String sql = "select c.col_id, c.col_name, c.col_master,"
                + " (select count(*) from t_student s where s.col_id = c.col_id) as stu_cnt"
                + " from t_college c order by c.col_id";
        List<College> list = new ArrayList<>();
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                College c = map(rs);
                c.setStudentCount(rs.getInt("stu_cnt"));
                list.add(c);
            }
        } finally {
            Db.release(conn);
        }
        return list;
    }

    public College queryById(int colId) throws SQLException {
        String sql = "select col_id, col_name, col_master from t_college where col_id = ?";
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, colId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        } finally {
            Db.release(conn);
        }
    }

    /** 判断重名。excludeId 不为空时忽略自己，供修改时用。 */
    public boolean existsName(String name, Integer excludeId) throws SQLException {
        String sql = excludeId == null
                ? "select 1 from t_college where col_name = ?"
                : "select 1 from t_college where col_name = ? and col_id <> ?";
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            if (excludeId != null) {
                ps.setInt(2, excludeId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } finally {
            Db.release(conn);
        }
    }

    public int insert(College c) throws SQLException {
        String sql = "insert into t_college(col_name, col_master) values(?, ?)";
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, c.getColName());
            ps.setString(2, c.getColMaster());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
            }
            return 0;
        } finally {
            Db.release(conn);
        }
    }

    public int update(College c) throws SQLException {
        String sql = "update t_college set col_name = ?, col_master = ? where col_id = ?";
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, c.getColName());
            ps.setString(2, c.getColMaster());
            ps.setInt(3, c.getColId());
            return ps.executeUpdate();
        } finally {
            Db.release(conn);
        }
    }

    public int delete(int colId) throws SQLException {
        String sql = "delete from t_college where col_id = ?";
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, colId);
            return ps.executeUpdate();
        } finally {
            Db.release(conn);
        }
    }

    public int countStudents(int colId) throws SQLException {
        String sql = "select count(*) from t_student where col_id = ?";
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, colId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } finally {
            Db.release(conn);
        }
    }
}
