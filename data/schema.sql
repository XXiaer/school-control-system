-- ============================================================
-- 校园信息统一管理系统 —— 最终表结构（参考用）
-- 这些结构已经在云端 xh 库生效，本文件只作为文档留档
-- 重新部署时可以直接执行
-- ============================================================

CREATE TABLE IF NOT EXISTS t_college (
    col_id     int          NOT NULL AUTO_INCREMENT,
    col_name   varchar(128) DEFAULT NULL,
    col_master varchar(64)  DEFAULT NULL,
    PRIMARY KEY (col_id),
    UNIQUE KEY uk_col_name (col_name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS t_student (
    stu_id   varchar(16) NOT NULL,
    stu_name varchar(32)  DEFAULT NULL,
    gender   varchar(3)   DEFAULT NULL COMMENT '男 / 女',
    major    varchar(64)  DEFAULT NULL,
    mobile   varchar(11)  DEFAULT NULL COMMENT '同时是学生登录的初始密码',
    mentor   varchar(32)  DEFAULT NULL,
    province varchar(64)  DEFAULT NULL,
    score    int          DEFAULT NULL COMMENT '0-100',
    col_id   int          DEFAULT NULL COMMENT '为空表示未分配学院',
    PRIMARY KEY (stu_id),
    KEY idx_student_col (col_id),
    KEY idx_student_name (stu_name),
    KEY idx_student_score (score),
    CONSTRAINT fk_student_college FOREIGN KEY (col_id)
        REFERENCES t_college (col_id) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS t_account (
    account       varchar(32)  NOT NULL COMMENT '学生账号就是学号',
    password_hash varchar(128) NOT NULL COMMENT 'SHA-256(盐 + 明文)',
    salt          varchar(32)  NOT NULL,
    role          varchar(16)  NOT NULL COMMENT 'ADMIN / STUDENT',
    stu_id        varchar(16)  DEFAULT NULL,
    status        varchar(16)  NOT NULL DEFAULT 'ACTIVE',
    created_at    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_login_at datetime     DEFAULT NULL,
    PRIMARY KEY (account),
    UNIQUE KEY uk_account_stu (stu_id),
    KEY idx_account_role (role),
    CONSTRAINT fk_account_student FOREIGN KEY (stu_id)
        REFERENCES t_student (stu_id) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- 管理员账号由程序启动时自动创建（admin / admin123），这里不写死密码哈希
