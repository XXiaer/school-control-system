# 校园信息统一管理系统 (`school-control-system`)

将原有的「学生信息管理」与「学院信息管理」整合为统一的 Java Web + MySQL 管理系统。

## 快速开始

1. 在 MySQL 8.0+ 中执行 `data/` 目录下的初始化 SQL 脚本。
2. 复制 `config/db.example.properties` 为 `config/db.properties`，填写真实数据库连接与密码。
3. 编译并部署至 Servlet 容器（参考 `docs/README.md`）。
