# 校园信息统一管理系统

把原本两套各自独立的「学生信息管理」和「学院信息管理」合并成一个系统。
数据库用云端 MySQL，界面是浏览器操作的单页应用，控制台版也保留。

---

## 一、动手之前先说清楚：我改了什么

原来的两套代码在 `F:\0_workspace\0training\src\com\stx\training\jdbc\`，
各自有一个 `main`，各自连一次库，各自写一套输入校验。我没有动它们。
新的系统在这个目录，作为独立项目存在，两边不互相影响。

### 合并掉的重复

| 原来 | 现在 |
| --- | --- |
| `StudentManager` 和 `CollegeManager` 两个 `main` | 一个 `Main`，菜单里学院和学生并列 |
| 两份 `readLine` / `askYesNo` / `askNonEmpty` | 一份 `Input` |
| `StudentDAO` + `CollegeDAO` 各写一遍连接和关闭 | `Db` 统一借还连接，统一管事务 |
| 两套校验提示语，说法还不一致 | 一份 `Validation` |
| 学院系统不知道学生表的存在 | 一个 `SchoolService`，两边规则互锁 |

### 修掉的三个真冲突

1. **删学院不看引用**。原来 `CollegeManager.delCol()` 直接 `delete`，
   学生表里的 `col_id` 立刻变成指向空气的值。库里原来就有 3 条这种脏数据
   （`col_id = 4`，学院表里没有 id = 4）。现在删之前先数学生，有就拒绝。
2. **学院重名不拦**。原来只是提示一句，然后照样能加进去。现在数据库加了
   `uk_col_name` 唯一索引，业务层再挡一次。
3. **两张表没有任何外键**。现在 `t_student.col_id` 指向 `t_college.col_id`，
   `ON DELETE RESTRICT`。就算有人绕过程序直接写 SQL，数据库自己会拦住。

---

## 二、目录结构

```
school-control-system/
├── config/db.properties          数据库与端口配置（可被环境变量覆盖）
├── data/
│   ├── 01_integrate.sql          本次整合的迁移脚本（已执行）
│   └── schema.sql                最终表结构说明
├── lib/
│   ├── mysql-connector-j-8.0.31.jar
│   └── cloud-mysql.pem           SSH 私钥，已被根 .gitignore 的 *.pem 排除
├── scripts/
│   ├── tunnel.bat                开 SSH 隧道（连云端数据库前必须先跑）
│   ├── build.bat                 编译
│   ├── run-web.bat               起网页版
│   ├── run-console.bat           起控制台版
│   ├── shoot.js                  截图（开发自用）
│   └── smoke.js                  浏览器交互冒烟测试
├── src/com/stx/school/
│   ├── Main.java                 唯一入口
│   ├── config/AppConfig.java     配置读取
│   ├── db/Db.java                连接池 + 事务
│   ├── model/                    College / Student / Account
│   ├── dao/                      CollegeDao / StudentDao / AccountDao / StatsDao
│   ├── service/                  SchoolService / AuthService / SessionStore / Validation
│   ├── console/                  ConsoleApp / Input
│   └── web/WebServer.java        内置 HTTP + REST 接口 + 静态文件
├── web/                          index.html / style.css / app.js
└── docs/shots/                   界面截图
```

---

## 三、怎么跑起来

### 第一步：开隧道

云端数据库的安全组没有放行 3306，公网连不进去。所以要先走 SSH 隧道，
把云端的 3306 映射到本机 13306。

双击 `scripts\tunnel.bat`，会弹一个黑窗口，别关它。

### 第二步：起服务

双击 `scripts\run-web.bat`。

第一次跑它会先自动编译。

看到这几行就算成功：

```
数据库连接成功：ok | MySQL 8.0.46 | db=xh | charset=utf8mb4
[Web] 已启动：http://127.0.0.1:8080
```

### 第三步：打开浏览器

访问 <http://127.0.0.1:8080>

---

## 三之二、整套放到云端服务器上（已经放上去了）

数据库、后端、网页三样现在都在 `<SERVER_IP>` 这台机器上，不用再开隧道。

### 服务器上现在的状态

| 项目 | 情况 |
| --- | --- |
| 系统 | Alibaba Cloud Linux 3，1 核 896M，30G 盘，cn-chengdu |
| Java | `java-11-openjdk-headless` 11.0.25，2026-10-27 装上的 |
| 程序目录 | `/opt/school-control-system`（out + web + lib + config） |
| 服务 | systemd `school-control.service`，开机自启，挂了 5 秒后自动重启 |
| 监听 | `0.0.0.0:80` 和 `0.0.0.0:8080`，两个端口跑同一个应用 |
| 数据库 | 本机 `127.0.0.1:3306/xh`，走 `XXiaer` 账号，不再需要 SSH 隧道 |
| JVM | `-Xms64m -Xmx256m`，这机器只有 896M 内存，得省着用 |

### 常用命令（SSH 进去执行）

```bash
systemctl status school-control    # 看状态
systemctl restart school-control   # 重启
journalctl -u school-control -n 50 --no-pager   # 看日志
```

### 改了代码怎么更新

本机双击 `scripts\deploy.bat`。它会编译、打包、上传、重启、自检，一条龙。

### 公网访问：已打通

`http://<SERVER_IP>/` 现在可以从公网直接打开，实测 106ms，登录、读写都正常。

这台是**轻量应用服务器**（不是 ECS），所以它的入口控制叫「防火墙」，不叫「安全组」。
控制台位置：实例详情 → **防火墙** 标签页（不是「安全防护」）→ 添加规则。

当前放行情况：

| 端口 | 状态 | 说明 |
| --- | --- | --- |
| 22 | 放行 | SSH |
| 80 | 放行 | 网页入口，就是它在用 |
| 8080 | 未放行 | 程序也在听，但外部进不来 |
| 3306 | 未放行 | 数据库，建议一直别开 |
| 8888 | 未放行 | 宝塔面板，要用得自己开 |

以后要开别的端口，在同一页加一条就行：协议 `TCP`，端口范围填 `8080`，备注随便写。

> 提醒：3306 不要开放到公网。数据现在只走本机回环，这是最省心的状态。
> 如果确实需要从外面直连数据库，再单独开，并且把 `0.0.0.0/0` 换成你自己的固定 IP。

### 用别的设备访问

不需要装任何东西。这是网页，谁打开浏览器都能用。

- **手机、平板、别人的电脑**：浏览器输入 `http://<SERVER_IP>/`
- **前提**：那台设备能上网就行，不用和你的电脑在同一个 WiFi 下
- **每台设备各自登录**：登录状态存在浏览器本地，互不影响

自己测一下最快的办法：**手机关掉 WiFi、用流量打开这个地址**。
能开出来就说明公网真的通了。

如果想换成好记的域名：
在轻量服务器控制台「域名」标签页里绑定域名，再去域名服务商加一条 A 记录指向
`<SERVER_IP>`，然后就能用 `http://你的域名/` 访问。
要注意国内服务器绑域名需要备案。

### 谁能访问？要不要收紧

现在是 `0.0.0.0/0`，也就是全网任何人都能打开登录页。

只想让同学用的话，可以在「防火墙」里把 80 的授权对象从 `0.0.0.0/0`
改成具体的 IP 段或单个 IP。但家用宽带 IP 会变，学校网络也常变，
改完过几天可能又进不去了 —— 演示场景建议保持 `0.0.0.0/0`，
但**一定先改掉 admin 的默认密码**。

### 宝塔面板上不去的原因

宝塔听在 8888，但这个端口没放行，所以面板打不开。
要用就在「防火墙」里加一条 `8888`。
另外这台机器的 nginx 是停的，`/www/wwwroot` 里只有一个 default 站点，
所以宝塔现在只是装着，没在提供服务，不影响本系统。

---

## 三之三、界面是怎么设计的（Hallmark · Console）

界面用 Hallmark 的设计流程重做过一轮，主题是它牌库里的 **Console**。
底色是石墨灰，分三层明暗，面板只用 1px 发丝线切出来，不用阴影、不用发光。

### 三种颜色各管一件事

| 记号 | 意思 | 用在哪 |
| --- | --- | --- |
| 琥珀 | **人** | 唯一的主按钮、左栏当前选中的学院 |
| 冷蓝 | **机构** | 学院名、学院人数、顶栏的学号 |
| 等宽字 | **被系统量出来的值** | 学号、成绩、手机号、各项计数 |

等宽用的是 Atkinson Hyperlegible Mono，它的斜杠零和带尾巴的一，
正是看学号时不容易读串字的那种设计。比例字用 Host Grotesk。

### 字体是自己托管的

`web/fonts/` 里放了四个 woff2 文件，`fonts.css` 里声明。
**不引用 Google Fonts**，因为国内打不开，页面会一直等字体、字全糊着。
现在运行时零外部依赖。

一个已知限制：这四个是拉丁字体，中文字落在系统字体上（Windows 是微软雅黑，
macOS 是苹方）。要中文也用专门的字，得再塞一个 5 MB 以上的中文字体子集，
目前没做。

### 表格有三种状态

原来只有"有数据"这一种画面。现在：

- **读取中**：四行骨架条，占位不跳动
- **空**：说明这里为什么空，并给出下一步该点哪
- **出错**：写出错在哪，带一个「重试」按钮

### 手机上一条档案一块

十列在 390px 上放不下。早先试过把首列和操作列钉住，结果中间六列被压在下面，
成绩直接看不见。现在改成每个学生一块，字段名在左、值在右，用 `data-label` 带出来。

### 改造前后

| | 改造前 | 改造后 |
| --- | --- | --- |
| Hallmark 检查 | 37 个 FAIL、52 个 REFLEX | 0 FAIL、0 REFLEX |
| 字段 | 10 | 10（一个没丢） |
| 脚本挂钩 | 4 | 4 |

对比页在 `.hallmark/compare.html`，左右并排放着改前和改后的截图。

---

## 四、账号怎么算

| 角色 | 账号 | 密码 |
| --- | --- | --- |
| 管理员 | `admin` | `admin123` |
| 学生 | 学号 | 手机号 |

学生不是随便注册的。点「学生注册」，系统会核对三件事：

1. 这个学号在学籍档案里存在
2. 填的手机号和档案里登记的一致
3. 这个学号还没注册过

三条都过才建账号。这样学生之间没法互相冒充，管理员也不用挨个发密码。

登录后学生只能看和改自己的档案，可改的只有姓名、手机号、生源地。
学号、专业、成绩、学院都不能自己动。

管理员能改全部，还能重置某个学生的密码（重置回他的手机号）。

---

## 五、数据库

- 地址：`<SERVER_IP>:3306`，库名 `xh`
- 账号：`XXiaer` / `0000`（授权给 `%`，任意来源）
- 本机走隧道：`127.0.0.1:13306`

### 表

**t_college**　学院

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| col_id | int PK 自增 | |
| col_name | varchar(128) | 唯一索引 `uk_col_name` |
| col_master | varchar(64) | 院长 |

**t_student**　学生

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| stu_id | varchar(16) PK | 学号，不能改 |
| stu_name | varchar(32) | |
| gender | varchar(3) | 男 / 女 |
| major | varchar(64) | |
| mobile | varchar(11) | 也是学生登录的初始密码 |
| mentor | varchar(32) | 辅导员 |
| province | varchar(64) | 生源地 |
| score | int | 0–100 |
| col_id | int FK | 指向 t_college，可为空表示未分配 |

**t_account**　登录账号

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| account | varchar(32) PK | 学生账号就是学号 |
| password_hash | varchar(128) | SHA-256(盐 + 明文) |
| salt | varchar(32) | 每个账号一个 |
| role | varchar(16) | ADMIN / STUDENT |
| stu_id | varchar(16) FK | 删学生会连带删账号（CASCADE） |
| status | varchar(16) | ACTIVE |
| created_at / last_login_at | datetime | |

### 迁移留下的备份表

- `t_student_bak_20261027` — 迁移前的学生表全量
- `t_college_bak_20261027` — 迁移前的学院表全量
- `t_orphan_log_20261027` — 那 3 条孤儿数据的原值和处理方式

确认没问题之后，这三张可以自己删掉。

### 那 3 条脏数据

| 学号 | 姓名 | 原 col_id | 现在 |
| --- | --- | --- | --- |
| 2023215508 | 聂灿如 | 4 | 未分配 |
| 2025231909 | 杨妮 | 4 | 未分配 |
| 2025232219 | 奉星宇 | 4 | 未分配 |

原来的 `col_id = 4` 指向一个已经不存在的学院。我不知道它当年叫什么，
所以没有瞎猜一个名字填进去，而是把学院置空，等你在界面上重新分配。
这三位都是财管 / 工商专业，看着像同一所学院出来的。

---

## 六、接口

所有接口返回 `{"success":true,"data":...}` 或 `{"success":false,"message":"..."}`。
登录后带请求头 `X-Auth-Token`。

| 方法 | 路径 | 谁能用 |
| --- | --- | --- |
| GET | /api/health | 不用登录 |
| POST | /api/auth/register | 不用登录 |
| POST | /api/auth/login | 不用登录 |
| POST | /api/auth/logout | 登录后 |
| GET | /api/auth/me | 登录后 |
| POST | /api/auth/password | 登录后 |
| GET | /api/colleges | 登录后 |
| POST | /api/colleges | 管理员 |
| PUT | /api/colleges/{id} | 管理员 |
| DELETE | /api/colleges/{id} | 管理员 |
| POST | /api/colleges/{id}/move-students | 管理员 |
| GET | /api/students | 管理员看全部，学生只看自己 |
| GET | /api/students/{id} | 管理员 / 本人 |
| POST | /api/students | 管理员 |
| PUT | /api/students/{id} | 管理员改全部，本人只能改三项 |
| DELETE | /api/students/{id} | 管理员 |
| GET | /api/stats | 管理员 |
| GET | /api/stats/me | 学生 |
| GET | /api/accounts | 管理员 |
| POST | /api/accounts/{stuId}/reset-password | 管理员 |

---

## 七、已知限制

1. **安全组没放行 3306**。从这台机器直连云端的 3306 会超时，连云服务器
   自己访问自己的公网 IP 也是超时。要走隧道。想直连的话，去阿里云控制台
   给安全组加一条 3306 的入方向规则，然后把 `config/db.properties` 里的
   `db.profile` 改成 `direct`。
2. **`xapp` 这个账号已经废了**。云端 `mysql.user` 里它是
   `'xapp'@'39.144.224.10'`，只允许那一个 IP 登录。你现在的公网 IP 是
   `39.144.224.224`，所以旧代码里的 `xapp` / `0000` 怎么都连不上。
   新系统改用 `XXiaer`，它授权给 `%`。
3. **会话存在内存里**。进程重启就全部失效，所有人都要重新登录。
   小系统够用，真要多实例就得换 Redis 或者加一张会话表。
4. **`家里蹲学院` 我留着了**。院长写的是「我」。你要是想删，
   它下面没有学生，直接删就行。
