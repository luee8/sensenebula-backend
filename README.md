# 智慧校园人脸识别管理系统后端

本项目为《人工智能技术应用》课程项目开发综合训练的后端服务，采用 **Java 8 + Spring Boot 2.7.6 + Spring Data JPA + MySQL**，负责调用 SenseNebula-AIE 智能边缘节点 API、保存 sessionid、同步抓拍/告警数据、生成统计并向前端提供 REST 接口。

## 1. 已实现功能

- 边缘节点登录及 sessionid 内存缓存、空闲续登、`code=-141` 自动重登和单次重试；
- 边缘 3.13 抓拍查询、3.16 告警查询、3.27 当天统计查询的定时/手动同步；
- 抓拍主表、人脸明细表、告警、告警日志、人像库、人员、通道、设备、系统用户和系统日志的持久化；
- 抓拍查询、抓拍详情、抓拍图片代理；
- 告警列表、详情、状态流转（开始处理/已处理/忽略/重新打开）和处置日志；
- 首页概览、趋势、告警分布、通道排行统计；
- 人像库 CRUD、人员 CRUD、照片上传、有效期、人像库/人员边缘同步；
- 设备/通道登记、通道绑定人脸库；
- 系统用户/角色管理、操作日志查询、修改密码；
- 可选边缘 HTTP 推送接收；
- JWT 鉴权、角色控制、统一响应与全局异常处理。

## 2. 技术栈

| 类别 | 技术 |
|---|---|
| 语言/框架 | Java 8、Spring Boot 2.7.6、Spring MVC |
| 持久化 | Spring Data JPA、MySQL 5.7/8.0、JdbcTemplate |
| 鉴权 | JWT（jjwt 0.11.5）、BCrypt |
| 接口调用 | RestTemplate、HTTP/JSON、multipart/form-data |
| 其他 | Spring Validation、Spring Scheduling |

## 3. 代码结构

```text
sensenebula-backend/
├── pom.xml
├── README.md
├── docs/后端服务开发文档.md
├── sql/数据库建表脚本.sql
├── uploads/                      # 人员照片运行目录
└── src/main/java/org/example/sensenebula/
    ├── SensenebulaApplication.java
    ├── config/                   # 配置属性、CORS、拦截器、RestTemplate、BCrypt
    ├── security/                 # JWT、登录拦截器、角色注解、当前用户
    ├── model/                    # 11 个 JPA 实体
    ├── repository/               # JPA Repository
    ├── dto/                      # 请求/响应 DTO
    ├── service/                  # 认证、边缘客户端、同步、抓拍、告警、统计、人像库、人员、设备
    ├── scheduler/                # 定时同步
    ├── controller/               # REST 接口
    ├── exception/                # 业务异常与全局异常处理
    └── util/                     # 日期、脱敏、AES
```

## 4. 快速启动

### 4.1 准备数据库

MySQL 5.7 或 8.0，执行：

```sql
source sql/数据库建表脚本.sql
```

脚本会创建 `sensenebula` 数据库、11 张表、4 个视图、3 个函数和 5 个触发器。

### 4.2 配置环境变量

最低需要配置数据库和边缘节点：

```powershell
$env:DB_URL='jdbc:mysql://127.0.0.1:3306/sensenebula?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true'
$env:DB_USERNAME='root'
$env:DB_PASSWORD='你的数据库密码'

$env:EDGE_BASE_URL='http://192.168.1.101:80'
$env:EDGE_USERNAME='admin'
$env:EDGE_PASSWORD='实验室边缘节点密码'

# 正式环境必须配置；JWT_SECRET 至少 32 字节
$env:JWT_SECRET='至少32字节的随机密钥'
$env:AES_KEY='设备口令加密密钥'
# 只有启用边缘 HTTP 推送时才需要；不配置时推送接口拒绝请求
$env:EDGE_PUSH_KEY='至少16位的自定义推送校验 key'
```

安全说明：

- `JWT_SECRET` 未配置或仍是旧版默认值时，启动时会生成临时随机密钥，后端重启后原 JWT 会失效；生产环境应配置固定密钥；
- `AES_KEY` 未配置或不足 16 位时，登记设备如果填写 `accessSecret` 会失败，避免用弱密钥保存设备口令；
- `EDGE_PUSH_KEY` 未配置时，`/api/edge/push` 会返回 403；
- 默认账号密码只用于课程环境，部署后应立即修改。

其余配置见 [application.yml](src/main/resources/application.yml)，包括同步开关、拉取回溯窗口、分页大小、默认管理员账号等。

### 4.3 编译运行

```powershell
cd sensenebula-backend
mvn -DskipTests package
java -jar target/sensenebula-backend-1.0.0.jar
```

启动后后端默认监听 `8080`。首次启动会自动创建：

- 角色：`ADMIN`、`GUARD`、`VIEWER`
- 默认账号：`admin / Admin@123456`、`guard / Guard@123456`、`viewer / Viewer@123456`
- 默认边缘节点设备（根据 `app.edge` 配置）

> 默认账号密码仅适用于课程演示，部署后请立即修改，并通过环境变量覆盖 `BOOTSTRAP_*` 配置。

### 4.4 关闭/开启定时同步

```powershell
$env:SYNC_ENABLED='false'   # 只手动演示或暂时没有设备时关闭
$env:SYNC_ENABLED='true'    # 开启每分钟自动拉取
```

定时任务默认每 60 秒执行一次，启动 15 秒后首次执行；首次启动回溯 24 小时。之后从抓拍/告警各自上次同步时间中较早的一个开始续拉，并保留重叠窗口（默认 5 分钟），避免一侧同步失败或应用停机造成漏单。同步目标为边缘接口 3.13（抓拍）、3.16（告警）、3.27（当天统计）。

## 5. 主要 REST 接口

所有接口统一返回：

```json
{ "code": 0, "message": "ok", "data": {} }
```

除 `/api/auth/login` 和 `/api/edge/push` 外，均需请求头：

```text
Authorization: Bearer <JWT>
```

| 方法 | 路径 | 说明 | 角色 |
|---|---|---|---|
| POST | `/api/auth/login` | 系统用户登录，获取 JWT | 公开 |
| GET | `/api/auth/me` | 当前用户信息 | 登录 |
| POST | `/api/auth/logout` | 登出日志 | 登录 |
| POST | `/api/auth/change-password` | 修改当前用户密码 | 登录 |
| GET | `/api/face/captures` | 抓拍分页查询（时间、通道、结果、姓名、相似度） | 登录 |
| GET | `/api/face/captures/{id}` | 抓拍详情 | 登录 |
| GET | `/api/face/captures/{id}/image` | 抓拍图代理 | 登录/`token` 参数 |
| GET | `/api/face/alarms`、`/api/alarms` | 告警分页查询 | 登录 |
| GET | `/api/face/alarms/{id}`、`/api/alarms/{id}` | 告警详情 | 登录 |
| PUT | `/api/alarms/{id}/status` | 处置告警 | ADMIN、GUARD |
| GET/POST/PUT/DELETE | `/api/face-libraries` | 人像库管理 | 查询：登录；写：ADMIN |
| POST | `/api/face-libraries/{id}/sync` | 同步本地库到边缘 | ADMIN |
| POST | `/api/face-libraries/sync-from-edge` | 从边缘镜像库（边缘已删除的本地已同步库会软停用） | ADMIN |
| GET/POST/PUT/DELETE | `/api/persons` | 人员管理 | 查询：登录；写：ADMIN |
| POST | `/api/persons/{id}/photo` | 上传人员照片 | ADMIN |
| GET | `/api/persons/{id}/photo` | 人员照片代理 | 登录/`token` 参数 |
| POST | `/api/persons/sync-from-edge` | 从边缘镜像人员 | ADMIN |
| GET/POST/PUT | `/api/devices` | 设备管理 | 查询：登录；写：ADMIN |
| GET/POST/PUT | `/api/channels` | 通道管理/绑定人脸库 | 查询：登录；写：ADMIN |
| GET | `/api/stats/overview` | 首页/区间概览 | 登录 |
| GET | `/api/stats/trend` | 抓拍/告警趋势 | 登录 |
| GET | `/api/stats/distribution` | 告警类型/状态分布 | 登录 |
| GET | `/api/stats/rank` | 通道抓拍排行 | 登录 |
| POST | `/api/sync/trigger` | 手动触发边缘同步 | ADMIN |
| GET | `/api/sync/status` | 同步/边缘会话状态 | 登录 |
| POST | `/api/sync/libraries-from-edge` | 从边缘镜像人像库（边缘已删除的本地已同步库会软停用） | ADMIN |
| POST | `/api/sync/persons-from-edge` | 从边缘镜像人员 | ADMIN |
| GET/POST/PUT | `/api/system/users` | 用户管理 | ADMIN |
| GET | `/api/system/roles` | 角色列表 | ADMIN |
| GET | `/api/system/logs` | 操作日志 | ADMIN |
| POST | `/api/edge/push` | 可选边缘推送接收，校验 `http_key` | `http_key` |

更详细的请求参数、响应字段和流程见 [docs/后端服务开发文档.md](docs/后端服务开发文档.md)（同目录另附 [docs/后端服务开发文档.docx](docs/后端服务开发文档.docx)）。

### 5.1 Apifox 导入

`apifox接口/后端接口导入文档.json` 是 OpenAPI 3.0.1 格式，包含后端全部 **38 个路径、48 个接口操作**，并按“系统认证、人脸抓拍、告警中心、统计分析、人像库、人员管理、设备通道、系统管理、边缘同步”分组。

导入方法：Apifox → 项目 → 导入 → OpenAPI/Swagger → 选择该 JSON。导入后把服务器地址改为后端实际地址（默认 `http://127.0.0.1:8080`）；登录接口无需 token，其余接口使用登录返回的 JWT，在 Apifox 的 Bearer Token 中填写即可。

## 6. 登录接口示例

```powershell
$login = Invoke-RestMethod -Method Post `
  -Uri http://127.0.0.1:8080/api/auth/login `
  -ContentType 'application/json' `
  -Body '{"username":"admin","password":"Admin@123456"}'
$token = $login.data.token

Invoke-RestMethod -Uri http://127.0.0.1:8080/api/face/captures `
  -Headers @{ Authorization = "Bearer $token" }
```

## 7. 边缘 API 接入要点

- 边缘节点所有 JSON 接口均为 `POST {baseUrl}/api/json`，表单上传为 `/api/form`；
- `msg_id=257` 登录，响应 `data.session_id`（部分设备版本 `data` 直接为字符串）保存到后端内存；
- 后续请求由 `EdgeApiClient` 在请求头 `sessionid` 中携带；空闲超过 25 分钟自动重登，`code=-141` 自动重登并重试一次；
- 3.13/3.16 数据写入抓拍主表与人脸明细表，3.16 额外补告警；3.13 黑名单/陌生人告警由数据库触发器生成；
- 3.16 的 `create_time` 是库图/人员图片创建时间，不是告警发生时间；告警时间使用 `trigger`（抓拍时间），避免同一人的历史告警全部显示成库图创建时间；
- 人员照片通过 3.7 单张人脸图片入库接口上传；库/人员同步状态记录在 `face_library`、`person` 的 `sync_status` 字段；
- 图片/导出文件通过 `http://ip:port/ws/{资源路径}` 下载，需带 `sessionid`；
- 边缘 sessionid 与系统 JWT 完全分离，sessionid 不返回给前端。

## 8. 本地测试

已使用临时 MySQL 5.7 + 本地 mock 边缘服务验证：

- 登录 → JWT 签发 → 鉴权；
- 3.13/3.16/3.27 同步、字段映射、幂等入库；
- 黑名单抓拍触发告警、3.16 告警补录；
- 告警状态流转与处置日志；
- 统计概览与趋势；
- 数据清理后重新同步。

真实设备联调步骤见开发文档；需要后端所在机器能访问 `192.168.1.101:80`，并配置实验账号密码。
