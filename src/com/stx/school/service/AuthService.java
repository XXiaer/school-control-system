package com.stx.school.service;

import com.stx.school.dao.AccountDao;
import com.stx.school.dao.StudentDao;
import com.stx.school.model.Account;
import com.stx.school.model.Student;
import com.stx.school.util.ApiException;
import com.stx.school.util.PasswordUtil;

import java.sql.SQLException;
import java.util.List;

/**
 * 登录注册。
 *
 * 规则按需求定死：
 *   - 账号 = 学号
 *   - 初始密码 = 该学生档案里登记的手机号
 *
 * 也就是说注册不是随便造一个号，而是要能和学籍档案对上：学号存在、
 * 手机号和档案一致，才允许建账号。这样学生互相之间没法冒充，
 * 也不用管理员一个个发密码。
 *
 * 管理员账号是初始化时写进去的，不开放注册。
 */
public class AuthService {

    public static final String DEFAULT_ADMIN = "admin";
    public static final String DEFAULT_ADMIN_PWD = "admin123";

    private final AccountDao accountDao = new AccountDao();
    private final StudentDao studentDao = new StudentDao();

    /** 启动时调用，没有管理员就建一个。 */
    public void ensureAdmin() throws SQLException {
        if (accountDao.findByAccount(DEFAULT_ADMIN) != null) {
            return;
        }
        Account a = new Account();
        a.setAccount(DEFAULT_ADMIN);
        a.setRole(Account.ROLE_ADMIN);
        a.setStuId(null);
        String salt = PasswordUtil.newSalt();
        a.setSalt(salt);
        a.setPasswordHash(PasswordUtil.hash(DEFAULT_ADMIN_PWD, salt));
        accountDao.insert(a);
        System.out.println("[初始化] 已创建管理员账号：" + DEFAULT_ADMIN
                + " / " + DEFAULT_ADMIN_PWD + "（登录后请立刻改密码）");
    }

    /**
     * 学生注册。
     *
     * 三步核对：学号在档案里存在、手机号和档案一致、这个学号还没注册过。
     */
    public Account register(String stuId, String mobile, String confirmMobile) throws SQLException {
        String id = Validation.stuId(stuId);
        String pwd = Validation.mobile(mobile);
        if (confirmMobile == null || !pwd.equals(confirmMobile.trim())) {
            throw ApiException.badRequest("两次填的手机号不一样");
        }
        Student student = studentDao.queryById(id);
        if (student == null) {
            throw ApiException.notFound("学籍档案里没有学号 " + id + "，请先联系辅导员登记");
        }
        if (!pwd.equals(student.getMobile())) {
            throw ApiException.badRequest("手机号和学籍档案登记的不一致，请核对后重试");
        }
        if (accountDao.findByAccount(id) != null) {
            throw ApiException.conflict("学号 " + id + " 已经注册过了，直接登录即可");
        }

        Account a = new Account();
        a.setAccount(id);
        a.setRole(Account.ROLE_STUDENT);
        a.setStuId(id);
        String salt = PasswordUtil.newSalt();
        a.setSalt(salt);
        a.setPasswordHash(PasswordUtil.hash(pwd, salt));
        accountDao.insert(a);
        return a;
    }

    public Account login(String account, String password) throws SQLException {
        if (account == null || account.trim().isEmpty()) {
            throw ApiException.badRequest("账号不能为空");
        }
        if (password == null || password.isEmpty()) {
            throw ApiException.badRequest("密码不能为空");
        }
        Account a = accountDao.findByAccount(account.trim());
        if (a == null) {
            throw ApiException.unauthorized("账号不存在");
        }
        if (!a.isActive()) {
            throw ApiException.forbidden("账号已被停用，请联系管理员");
        }
        if (!PasswordUtil.matches(password, a.getSalt(), a.getPasswordHash())) {
            throw ApiException.unauthorized("密码不对");
        }
        accountDao.touchLogin(a.getAccount());
        return a;
    }

    public Account get(String account) throws SQLException {
        Account a = accountDao.findByAccount(account);
        if (a == null) {
            throw ApiException.unauthorized("账号不存在");
        }
        return a;
    }

    public void changePassword(String account, String oldPwd, String newPwd) throws SQLException {
        Account a = get(account);
        if (!PasswordUtil.matches(oldPwd, a.getSalt(), a.getPasswordHash())) {
            throw ApiException.badRequest("原密码不对");
        }
        if (newPwd == null || newPwd.trim().length() < 4) {
            throw ApiException.badRequest("新密码至少 4 位");
        }
        String salt = PasswordUtil.newSalt();
        accountDao.updatePassword(account, PasswordUtil.hash(newPwd.trim(), salt), salt);
    }

    /** 管理员把某个学生的密码重置回他的手机号。 */
    public void resetToMobile(String stuId) throws SQLException {
        Account a = accountDao.findByAccount(stuId);
        if (a == null) {
            throw ApiException.notFound("学号 " + stuId + " 还没注册过账号");
        }
        Student s = studentDao.queryById(stuId);
        if (s == null) {
            throw ApiException.notFound("学籍档案里没有学号 " + stuId);
        }
        String salt = PasswordUtil.newSalt();
        accountDao.updatePassword(a.getAccount(), PasswordUtil.hash(s.getMobile(), salt), salt);
    }

    /** 给管理员看：哪些学生注册了、哪些还没。 */
    public List<String> whoRegistered() throws SQLException {
        // 用不着复杂，登录列表直接从账号表来
        return accountDao.listStudentAccounts();
    }
}
