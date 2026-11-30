package com.stx.school.dao;

import com.stx.school.db.Db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 统计查询。
 *
 * 原来两套系统各查各的，学院那边根本不知道自己有多少学生。
 * 现在统计在一个地方算，学院页和学生页看到的是同一份数。
 */
public class StatsDao {

    /** 总体概况。 */
    public Map<String, Object> overview() throws SQLException {
        Map<String, Object> out = new LinkedHashMap<>();
        String sql = "select count(*) total,"
                + " coalesce(round(avg(score), 2), 0) avg_score,"
                + " coalesce(max(score), 0) max_score,"
                + " coalesce(min(score), 0) min_score,"
                + " sum(case when col_id is null then 1 else 0 end) unassigned"
                + " from t_student";
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                out.put("total", rs.getInt("total"));
                out.put("avgScore", rs.getDouble("avg_score"));
                out.put("maxScore", rs.getInt("max_score"));
                out.put("minScore", rs.getInt("min_score"));
                out.put("unassigned", rs.getInt("unassigned"));
            }
        } finally {
            Db.release(conn);
        }
        try {
            Connection c2 = Db.borrow();
            try (PreparedStatement ps = c2.prepareStatement("select count(*) from t_college");
                 ResultSet rs = ps.executeQuery()) {
                out.put("colleges", rs.next() ? rs.getInt(1) : 0);
            } finally {
                Db.release(c2);
            }
        } catch (SQLException e) {
            out.put("colleges", 0);
        }
        return out;
    }

    /** 每个学院的人数与平均分，包括 0 人的学院。 */
    public List<Map<String, Object>> byCollege() throws SQLException {
        String sql = "select c.col_id, c.col_name, c.col_master,"
                + " count(s.stu_id) stu_cnt,"
                + " coalesce(round(avg(s.score), 2), 0) avg_score"
                + " from t_college c left join t_student s on s.col_id = c.col_id"
                + " group by c.col_id, c.col_name, c.col_master"
                + " order by stu_cnt desc, c.col_id";
        List<Map<String, Object>> list = new ArrayList<>();
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("colId", rs.getInt("col_id"));
                row.put("colName", rs.getString("col_name"));
                row.put("colMaster", rs.getString("col_master"));
                row.put("studentCount", rs.getInt("stu_cnt"));
                row.put("avgScore", rs.getDouble("avg_score"));
                list.add(row);
            }
        } finally {
            Db.release(conn);
        }
        return list;
    }

    /** 分数段分布，每 10 分一档。 */
    public List<Map<String, Object>> scoreBands() throws SQLException {
        String[] labels = {"0-59", "60-69", "70-79", "80-89", "90-100"};
        int[][] ranges = {{0, 59}, {60, 69}, {70, 79}, {80, 89}, {90, 100}};
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = 0; i < labels.length; i++) {
            int cnt = 0;
            Connection conn = Db.borrow();
            try (PreparedStatement ps = conn.prepareStatement(
                    "select count(*) from t_student where score between ? and ?")) {
                ps.setInt(1, ranges[i][0]);
                ps.setInt(2, ranges[i][1]);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        cnt = rs.getInt(1);
                    }
                }
            } finally {
                Db.release(conn);
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("label", labels[i]);
            row.put("count", cnt);
            out.add(row);
        }
        return out;
    }

    /** 某个学生在全体里的名次（同分并列取最好名次）。 */
    public Map<String, Object> myRank(String stuId) throws SQLException {
        String sql = "select s.score,"
                + " (select count(*) + 1 from t_student x where x.score > s.score) as rank_no,"
                + " (select count(*) from t_student) as total"
                + " from t_student s where s.stu_id = ?";
        Map<String, Object> out = new LinkedHashMap<>();
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, stuId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    out.put("score", rs.getInt("score"));
                    out.put("rank", rs.getInt("rank_no"));
                    out.put("total", rs.getInt("total"));
                }
            }
        } finally {
            Db.release(conn);
        }
        return out;
    }
}
