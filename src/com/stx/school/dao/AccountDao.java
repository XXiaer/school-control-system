package com.stx.school.dao;

import com.stx.school.db.Db;
import com.stx.school.model.Account;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/** 账号数据访问。 */
public class AccountDao {

    private Account map(ResultSet rs) throws SQLException {
        Account a = new Account();
        a.setAccount(rs.getString("account"));
        a.setPasswordHash(rs.getString("password_hash"));
        a.setSalt(rs.getString("salt"));
        a.setRole(rs.getString("role"));
        a.setStuId(rs.getString("stu_id"));
        a.setStatus(rs.getString("status"));
        a.setCreatedAt(rs.getString("created_at"));
        a.setLastLoginAt(rs.getString("last_login_at"));
        return a;
    }

    public Account findByAccount(String account) throws SQLException {
        String sql = "select account, password_hash, salt, role, stu_id, status,"
                + " date_format(created_at, '%Y-%m-%d %H:%i:%s') created_at,"
                + " date_format(last_login_at, '%Y-%m-%d %H:%i:%s') last_login_at"
                + " from t_account where account = ?";
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, account);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        } finally {
            Db.release(conn);
        }
    }

    public int insert(Account a) throws SQLException {
        String sql = "insert into t_account(account, password_hash, salt, role, stu_id, status)"
                + " values(?,?,?,?,?,'ACTIVE')";
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, a.getAccount());
            ps.setString(2, a.getPasswordHash());
            ps.setString(3, a.getSalt());
            ps.setString(4, a.getRole());
            if (a.getStuId() == null) {
                ps.setNull(5, java.sql.Types.VARCHAR);
            } else {
                ps.setString(5, a.getStuId());
            }
            return ps.executeUpdate();
        } finally {
            Db.release(conn);
        }
    }

    public int updatePassword(String account, String hash, String salt) throws SQLException {
        String sql = "update t_account set password_hash = ?, salt = ? where account = ?";
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, hash);
            ps.setString(2, salt);
            ps.setString(3, account);
            return ps.executeUpdate();
        } finally {
            Db.release(conn);
        }
    }

    public void touchLogin(String account) throws SQLException {
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement(
                "update t_account set last_login_at = now() where account = ?")) {
            ps.setString(1, account);
            ps.executeUpdate();
        } finally {
            Db.release(conn);
        }
    }

    public int countByRole(String role) throws SQLException {
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement(
                "select count(*) from t_account where role = ?")) {
            ps.setString(1, role);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } finally {
            Db.release(conn);
        }
    }

    /** 学生档案被删除时，顺手删掉它的登录账号，避免留个登不进去的空壳。 */
    public int deleteByStuId(String stuId) throws SQLException {
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement("delete from t_account where stu_id = ?")) {
            ps.setString(1, stuId);
            return ps.executeUpdate();
        } finally {
            Db.release(conn);
        }
    }

    /** 管理员看"哪些学生已经注册了账号"。 */
    public java.util.List<String> listStudentAccounts() throws SQLException {
        java.util.List<String> list = new java.util.ArrayList<>();
        Connection conn = Db.borrow();
        try (PreparedStatement ps = conn.prepareStatement(
                "select account from t_account where role = 'STUDENT' order by account");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(rs.getString(1));
            }
        } finally {
            Db.release(conn);
        }
        return list;
    }
}
