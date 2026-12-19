# EVA 第一方用户认证变更清单

## 分支与基线

`EVA-API/cornerstone` 现已同时包含独立的 `eva-web-auth-session` 和 `eva-web-auth-jwt` 源码与测试。默认宿主选 Session，构建参数 `-PevaAuth=jwt` 选 JWT。下表记录两套协议原有分支及对应客户端；历史发布的 `eva-web-auth` 坐标属于拆分前的版本。

### 本次模块拆分

- 两个模块各自持有认证源码、Mapper、配置校验和测试，分别生成独立的 Maven 坐标。业务层仍沿用原来的用户、角色、资源和数据权限体系。
- 宿主为每种协议选取对应的依赖、配置资源和集成测试，JWT 输出单独位于 `web-booter/build/jwt`。Session 包使用 Spring Session Redis，JWT 包使用 Nimbus。
- 两种 Gradle 模块声明同一项认证能力。已验证在默认 Session 宿主中间接引入 JWT 时，运行时依赖解析会失败。两个模块的 Gradle 元数据与 Maven POM 已在本地生成并核对。仅消费 POM 的应用需显式选一个。
- 拆分后自动化结果为 Session 认证 148 项、JWT 认证 153 项、公共配置 8 项、两种宿主定向集成各 7 和 8 项，共 324 项通过、零跳过。
- 使用最终两份启动包、隔离的本机 PostgreSQL 和 Redis 完成 37 项 HTTP 检查（Session 19，JWT 18），覆盖网页与原生登录、回读正确账号、轮换或刷新、退出和设备间隔离。Session 旧 ID 返回 401，JWT 延续原有业务拒绝码。

| 仓库 | 主分支（轮换会话） | JWT 分支 | 分支创建时的本地提交 |
| --- | --- | --- | --- |
| EVA-API | `cornerstone` | `jwt` | `9cc5fdb3` |
| eva-web | `trunk` | `jwt` | `4c34abd4` |
| eva-uni | `master` | `jwt` | `f87b703` |

三端须选用同一列的协议并一起部署。切换协议后重新登录即可。没有数据库变更。开发机上的六套修改分别存于各自工作区，归档分支的起点是当时的已提交版本。

建分支时，后端远端 `cornerstone` 已在本地基线之上合入 Flyway 13.12.2（`13e79d14`，两个提交）。本次认证修改基于上表的本地版本。生产投放前仍需按正常流程整合该上游改动。

## 客户端契约

以下路径均相对于 API 根。浏览器携带服务端设置的 HttpOnly Cookie，生产使用 HTTPS 和 Secure；原生调用通过 HTTPS 的 Authorization Bearer 头携带凭据。

| 操作 | 浏览器（PC 和 H5） | App 和小程序 |
| --- | --- | --- |
| 登录 | POST `/auth/login` 返回身份和能力。秘密由 Set-Cookie 下发 | POST `/auth/native/login` 返回身份和本设备的凭据 |
| 恢复 | GET `/auth/session`，使用服务端确认的身份初始化菜单和本地状态 | GET `/auth/session`，校验本设备凭据 |
| 主分支轮换 | POST `/auth/rotate`，读取新的 Cookie 和轮换时间 | POST `/auth/rotate`，收到后替换本设备的 `session_token` |
| JWT 分支刷新 | 仅在 AT 过期后 POST `/auth/getAlpha`，当前 RT 通过 HttpOnly Cookie 发送 | 当前 RT 通过请求头发送，成功保存返回的新 AT 和 RT |
| 退出 | POST `/auth/logout`。服务端失败时先本地退出，联网后补撤销，再允许另一账号登录 | POST `/auth/logout`。无法确认服务器撤销时明确告知，本机清除凭据 |

浏览器写请求携带 `X-EVA-Request: 1`。跨源开发只配置实际受信的来源，生产推荐同源 API。JWT 的 RT Cookie 路径为应用上下文加 `/auth`；部署反向代理时应保持浏览器可见的 API 前缀与该路径匹配。两种客户端通道都校验凭据来源。管理接口、在线列表与审计只能使用无认证能力的设备会话编号。

主分支换 ID 后，旧 ID 访问、续期和退出均返回 HTTP 401。客户端用此刻的 Cookie 或本机凭据回读会话，确认同一身份后才可重试安全读取。重新登录、换号或租户变化时须放弃旧请求。写操作交由用户重新发起。只有当前 ID 可以撤销当前设备。JWT 分支另行处理刷新竞争，允许紧邻上一代 RT 专门撤销本设备。

## EVA-API

- **主分支。** Spring Session Redis 负责创建、持久化、查找和删除会话，通过 `changeSessionId()` 更换认证 ID。EVA 另外保存稳定的设备编号供日志、在线管理和防重复提交使用。Redis 会话数据属于认证凭据的信任边界。切换实现后，持有原自建会话的用户需要重新登录。
- **期限。** 在 `web-booter/src/main/resources/config/eva/eva.yaml` 的 `eva.auth.session` 下配置 `rotation-interval: 10m`、`idle-timeout: 7d`、`absolute-timeout: 30d`。空闲时间按通过授权的活动滑动续期；首次登录起的绝对期限固定。空闲期限以整秒配置。多台后端连接同一 Redis 可识别同一设备会话。[Spring Session Redis 官方说明](https://docs.spring.io/spring-session/reference/configuration/redis.html)
- **Redis 部署。** 当前适配器用单个可写 Redis 主节点上的 WATCH/MULTI 仲裁并发换 ID、续期和撤销，支持多个 EVA 后端实例共享该节点。Spring Data Redis 4.1.2 的 Lettuce 分片 Cluster 连接不支持这条事务路径。
- **JWT。** `JwtAuthFilter` 只验证 AT，`TokenCtrl` 校验 RT、账号和租户状态。Redis 同键比较并更新两枚签名令牌的摘要、活动时间和设备通道。刷新保持首次登录的 sessionId 和 RT 截止时间，AT 到期前拒绝刷新；并发失败响应不覆写赢家的 Cookie。配置项 `eva.jwt.alpha-ttl`、`eva.jwt.bravo-ttl` 使用毫秒，默认分别为 30 分钟、30 天。JWT 仍需签名密钥。
- **请求内身份。** 通过 `UserContext.runWith` 绑定 `CurrentUser`。身份在认证过滤器验证后绑定到 JDK `ScopedValue`；业务、租户路由、数据权限和审计读取当前请求身份，无需每次再查 Redis。删除没有绑定执行范围的旧 setter。新的 HTTP 请求仍重新校验当前会话。防重复提交改用可信租户和稳定会话编号关联请求，跨轮换依然有效。
- **日志。** 返回对象、控制器调试日志及错误路径避免写入凭据、密码或原始认证响应。普通退出只撤本设备。冻结、强制下线、权限变化及登录审计保留各自的服务端校验。

## JWT 正式版 1.1.2.1 相对 1.1.3

按 Nexus 两个版本的 12 个 Maven 模块逐项比较源码 JAR、运行 JAR 和 POM。6 个模块的运行内容有变化，另有 `eva-core-data-mybatis` 的依赖版本变化。最后一次签发器修改去掉了新 AT、RT 的 `nbf`；一起发布的还有 JWT 工作区此前累积的修改。

| 升级影响 | 1.1.2.1 行为 |
| --- | --- |
| 客户端登录 | 网页从 HttpOnly Cookie 建立会话。App 和小程序使用 `POST /auth/native/login`，从响应领取凭据。恢复使用 `GET /auth/session`，退出使用 POST。旧版缺少渠道字段的会话需要重新登录。 |
| JWT 刷新 | AT 到期后由当前 RT 发起刷新。Redis 原子比较并轮换；保持设备会话编号和原 RT 截止期，同一代的并发刷新只产生一个后继。签发增加随机 nonce，验签限定 HS256。 |
| 请求与配置 | Cookie 写请求需要 `X-EVA-Request: 1`，跨域须显式配置信任来源。JWT 配置移除 `persistence`、`header`、`token-head`、`ttl`、`threshold`。字典删除使用既有 POST 路径。 |
| 其他模块 | 日志按租户和日期分文件，增加日志脱敏和在线账号回填，防重复提交使用稳定会话编号。MyBatis-Plus 从 3.5.18 升至 3.5.18.1，Flyway 从 13.12.0 升至 13.12.1。 |

## eva-web 与 eva-uni

两个后端工作区均移除了 `GET /sys/dictionary/del/{id}`，字典删除统一走现有的 `POST /sys/dictionary/del/{id}`。两套 PC 服务、mock 和契约测试已同步。初始资源授权已经使用 POST。MVC 测试验证 GET、HEAD 返回 405，只有 POST 调用删除服务。

- **PC。** 登录、启动、字典初始化、上传和退出统一使用浏览器 Cookie。跨标签页仅共享状态变更通知；浏览器脚本不保存 AT、RT 或不透明秘密。主分支在用户活动且到期时轮换。JWT 分支在明确的认证拒绝后刷新，写操作只在服务端确认尚未进入业务处理时重放一次。
- **H5。** 与 PC 使用相同的网页通道。恢复或轮换时只通过受信 API 校验。跨标签页换号时丢弃旧身份的在途响应，旧页面停止提交操作。
- **App。** 使用原生通道。Android 使用 Keystore 保护的密钥加密保存凭据，iOS 使用 Keychain。移动端登录按 EVA 现有账号密码约定进行一次 UTF-8 MD5 预处理，后端继续使用 BCrypt 校验，传输须使用 HTTPS。
- **小程序。** 凭据仅保存在当前进程内存，进程终止后需重新登录。原生端没有浏览器 Cookie 可供补取；唯一后继凭据丢失时恢复到可重新登录状态，避免持续使用旧代重试。

## Spring Session Redis 验证

- 认证模块 143 项、公共模块 13 项、Booter 定向回归 5 项通过，均无跳过。两个应用连接同一隔离 Redis 的测试覆盖并发换 ID、账号和租户撤销、空闲与绝对期限、撤销标记到期，以及新短会话对现有长会话的影响。
- 使用最终 Boot JAR、全新的本机 PostgreSQL 数据库、独立 Redis 及测试账号执行 18 项真实 HTTP 检查。浏览器 Cookie 与原生 Bearer 渠道的登录、回读、换 ID、退出均通过。旧 ID 在查询、轮换、退出时返回 401，跨渠道提交凭据返回 401，外来 Origin 的写请求返回 403。
- PC 的 60 项认证回归、移动端的 25 项平台契约回归通过。PC 和 H5 生产构建通过。H5 生产产物在 Edge 与本地 HTTP 夹具上验证了跨标签页切换、401 恢复、真正失效和离线退出。PC 全量 TypeScript 检查仍有此前的类型错误，App 和小程序真机未运行。

## 原 Redis 会话实现与 JWT 的验证记录（切换 Spring Session 前）

- 后端使用真实 Spring 过滤器、控制器、隔离本机 Redis 和合成账号执行双端协议测试。验证登录、恢复、期限、上下代凭据、并发只产生一个后继、按设备退出和撤销。认证日志用合成标记检查是否泄漏。
- 最终后端认证模块在主线通过 143 项、JWT 通过 149 项，均无跳过。两套 bootJar 另外使用独立本机 PostgreSQL 新库和本机 Redis 启动。通过实际 HTTP 完成 18 次调用，覆盖每支的注册、Web 和 Native 登录、身份回读、退出，以及使用退出前凭据再次访问时被拒绝。主线返回 HTTP 401，JWT 沿用 HTTP 200 加业务码 `0x000-00005`；客户端均按已失效处理。
- 实际 HTTP 验收发现通配语言会让部分无会话请求返回 500。两个后端均补齐系统消息根资源，继续提供英文翻译。重新打包后，无语言头、`*`、`en-US`、`zh-CN` 四种输入在注册及无会话读取上共 16 次通过。
- PC 两套生产包完成构建；使用 Edge 对本地 HTTP 测试服务验证页面登录、HttpOnly、刷新或轮换、重新加载、离线退出、联网撤销。移动端分别构建 H5、微信小程序并以 H5 页面操作和协议测试核对端侧行为。
- 端侧最终定向回归为 PC 主线 122/122、PC JWT 120/120、移动主线 16/16、移动 JWT 15/15。包括换代回包丢失后的受控重登和补撤销、网络故障以及跨标签换号后的旧请求隔离。
- 另用隔离的真实 Edge 对接两套 bootJar，完成 PC 主线、PC JWT、H5 主线和 H5 JWT 四组页面登录。每组均在页面输入新建的测试账号，验证浏览器携带 HttpOnly Cookie 回读本人身份，调用退出后重新访问被拒绝。故障注入仍由本地 HTTP 夹具复现。
- Java 全量回归与原始提交的隔离副本作过对照。原始副本已有系统服务和 booter 测试失败，包括测试 Spring Bean 重复、PostgreSQL 专项缺少运行证据参数、字典和岗位数据权限断言。PC 全量 Vitest 原始基线有 13 项失败。认证专项和整体测试结果应分别判断。
- 尚未进行移动真机签名包、微信小程序真机、五个独立 JVM 经 Nginx 的压测或 Redis 主从故障切换。
- 轮换替换了服务端接受的当前秘密。拥有当前有效秘密的一方也可能先完成轮换；10 分钟是活动轮换间隔，不能视为失窃凭据影响的硬上限。旧凭据不能领取新秘密。
