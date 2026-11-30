-- ============================================================
-- 校园信息统一管理系统 —— 数据整合迁移脚本
-- 目标库：xh（云端 <SERVER_IP>）
-- 执行顺序：必须先备份，再加约束，避免加约束失败时数据不可恢复
-- ============================================================

-- ---------- 0. 备份 ----------
DROP TABLE IF EXISTS t_student_bak_20261027;
CREATE TABLE t_student_bak_20261027 AS SELECT * FROM t_student;

DROP TABLE IF EXISTS t_college_bak_20261027;
CREATE TABLE t_college_bak_20261027 AS SELECT * FROM t_college;

-- ---------- 1. 记录孤儿数据（col_id 指向不存在的学院）----------
-- 这三条就是学院系统当年"直接删学院"留下的，先把原值留档再清洗
DROP TABLE IF EXISTS t_orphan_log_20261027;
CREATE TABLE t_orphan_log_20261027 (
    stu_id      varchar(16) NOT NULL,
    stu_name    varchar(32),
    old_col_id  int,
    handled_as  varchar(64),
    logged_at   datetime DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (stu_id)
);

INSERT INTO t_orphan_log_20261027 (stu_id, stu_name, old_col_id, handled_as)
SELECT s.stu_id, s.stu_name, s.col_id, 'col_id 置空，等待管理员重新分配学院'
FROM t_student s
LEFT JOIN t_college c ON c.col_id = s.col_id
WHERE s.col_id IS NOT NULL AND c.col_id IS NULL;

-- 清洗：指向空气的 col_id 统一置空，表示"未分配学院"
UPDATE t_student s
LEFT JOIN t_college c ON c.col_id = s.col_id
SET s.col_id = NULL
WHERE s.col_id IS NOT NULL AND c.col_id IS NULL;

-- ---------- 2. 学院名称唯一 ----------
-- 原 CollegeManager 允许重名（只是提示后还能继续加），这里从数据库层面堵死
SET @dup := (SELECT COUNT(*) FROM (
    SELECT col_name FROM t_college GROUP BY col_name HAVING COUNT(*) > 1
) t);

-- 有重复时这句会报错，正好挡住；没有重复则正常建索引
ALTER TABLE t_college ADD UNIQUE KEY uk_col_name (col_name);

-- ---------- 3. 外键：学生必须挂在存在的学院下 ----------
-- 这是本轮整合的核心约束：学院一被删除，数据库自己会拦住，不会再产生孤儿
ALTER TABLE t_student
    ADD CONSTRAINT fk_student_college
    FOREIGN KEY (col_id) REFERENCES t_college (col_id)
    ON DELETE RESTRICT ON UPDATE CASCADE;

-- ---------- 4. 常用查询索引 ----------
ALTER TABLE t_student ADD INDEX idx_student_col (col_id);
ALTER TABLE t_student ADD INDEX idx_student_name (stu_name);
ALTER TABLE t_student ADD INDEX idx_student_score (score);

-- ---------- 5. 登录账号表 ----------
CREATE TABLE IF NOT EXISTS t_account (
    account        varchar(32)  NOT NULL COMMENT '账号，学生账号就是学号',
    password_hash  varchar(128) NOT NULL COMMENT 'SHA-256(盐+明文)',
    salt           varchar(32)  NOT NULL,
    role           varchar(16)  NOT NULL COMMENT 'ADMIN 或 STUDENT',
    stu_id         varchar(16)  DEFAULT NULL COMMENT '学生账号绑定的学号',
    status         varchar(16)  NOT NULL DEFAULT 'ACTIVE',
    created_at     datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_login_at  datetime     DEFAULT NULL,
    PRIMARY KEY (account),
    UNIQUE KEY uk_account_stu (stu_id),
    KEY idx_account_role (role),
    CONSTRAINT fk_account_student FOREIGN KEY (stu_id)
        REFERENCES t_student (stu_id) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '登录账号';

-- ---------- 6. 自查 ----------
SELECT '备份行数' AS item, (SELECT COUNT(*) FROM t_student_bak_20261027) AS v
UNION ALL
SELECT '清洗掉的孤儿数据', (SELECT COUNT(*) FROM t_orphan_log_20261027)
UNION ALL
SELECT '当前学生数', (SELECT COUNT(*) FROM t_student)
UNION ALL
SELECT '当前学院数', (SELECT COUNT(*) FROM t_college)
UNION ALL
SELECT '未分配学院的学生', (SELECT COUNT(*) FROM t_student WHERE col_id IS NULL);
