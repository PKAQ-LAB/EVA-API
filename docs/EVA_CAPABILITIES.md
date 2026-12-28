# EVA 脚手架能力清单

给基于 EVA 开发的 Agent 和开发者。接到需求后先按业务动作查表，再在当前项目中找一个已跑通的调用点。**只实现业务差异**。现有能力不能满足时，指出缺失的行为、当前版本和验证依据，再决定扩展位置。

本清单与 [开发规则](DEVELOPMENT_RULES.md) 配套。EVA-API 维护原稿，Template-API 保留同名完整副本，复制模板后无需访问框架源码即可查阅。

快速查找 · [模块与依赖](#先确定项目能用什么) · [接口与查询](#一接口模型与查询) · [认证与授权](#二登录权限和租户) · [系统业务](#三已有系统业务) · [通用能力](#四文件缓存日志与通用工具) · [客户端](#涉及客户端时先查哪里) · [缺口核对](#找不到能力或准备新增依赖时)

## 1.2.1.11 用户管理部门筛选

用户管理分页选择实际部门时，查询该部门及其下级部门，并继续应用原有数据权限。角色成员分配等非分页查询继续按指定部门精确筛选。

## 1.2.1.10 Starter 命名

以下模块及 Java 包按 Starter 迁移后的代码列出。已发布的 1.2.1.9 仍使用旧名称。见[升级对应表](STARTER_MIGRATION.md)。

## 1.2.1.9 引入的能力

以下行为须以实际依赖的制品为准。按源码升级时重新编译宿主，先核对下列兼容项。

- **通用查询**　继承 `StdActiveCtrl`、`StdMultiCtrl`、`StdTreeCtrl` 的项目需覆盖 `queryMapper()` 返回实体到 VO 的转换函数。主从的独立明细查询另覆盖 `lineQueryMapper()`。未提供映射默认返回空 `data`，分页映射后返回 `PageVo`。关联明细与树子节点需由业务显式映射。通用新增识别空主键与零主键，树节点按编码精确判重，编辑时排除自身。
- **文件与事务**　本地目录转正返回标识列表，源文件缺失或目标已存在会报错。下载通过 `FileProvider.downLoad` 将正式文件写入指定流，宿主先校验业务权限。事务提交后清理旧头像，回滚时本地实现撤销本次转正。RustFS 提交后才删除旧对象，但新对象的转正不随数据库回滚。旧 MinIO 适配不支持临时上传，标准上传入口仅支持本地目录和 RustFS。
- **账号与认证**　复用 `eva-account` 的 `BCryptPasswordEncoder`。宿主可提供同类型实例，保留无前缀摘要与既有登录预处理。手动构造账号、租户账号、用户服务时须传入编码器。公共登录提供者通过 `ITenantUserDetailsService` 读取协议身份，注册校验在 `AbstractRegistrationService`，协议注册开关仍由各自实现决定。
- **业务日志**　`@BizLog` 识别直接返回的 `Response.failure`。按 ID 判断新增或编辑时，空主键和数字零均记为新增，业务拒绝、异常和事务回滚都记录失败。
- **流水号**　`SequenceGenerator.generateSeqNum` 只接收可信规则配置。例如 `#prefix('ORD') + #date('yyMM') + #seq(1,5,'MONTHLY')`。旧 `#s.seq` 保留。日、月、年分别支持 D/DAILY、M/MONTHLY、Y/YEARLY/YY，YY 使用四位年份计数键。同一租户同一周期共享计数，起始值按实际配置生效。旧规则若设置非 1 起始值，先核对已有最大编号，避免在周期内切换或混用起始值。
- **WebSocket**　继续单独引入 `eva-starter-websocket`，默认同源，不再自行注册全局线程池，心跳依赖宿主启用调度。`sendMsg(String[], String)` 按连接 ID 发送。使用 `sendToUser(tenantId, userId, message)` 需宿主提供 `eva-starter-access`，并让握手请求经过认证。在服务端 `UserContext` 已绑定且与租户路由一致时记录身份，只向当前节点匹配的连接发送。退出、账号切换或权限撤销时宿主应关闭旧连接。广播只传送所有在线连接均可接收的内容。
- **JSON**　文本输入可选 `JsonUtil.parseStrict`（解析错误抛异常）和 `parseOrNull`（无效输入返回空值）。两者均支持 Class 和 TypeReference。原 `parse` 文本重载保留普通类型失败返回空值、泛型失败抛异常的历史语义。
- **许可**　独立签发器须显式传入 `--generate`。启用校验时，配置 `eva.license.license` 即在启动时从外部文件或类路径安装，可用 `classpath:` 指定类路径。未指定时沿用部署流程预装的证书。安装失败会使启动失败，组件不再直接终止 JVM。

### 应用启动和响应码

- 当前源码支持由模块自行装配。启动类放在业务根包，保留 `@SpringBootApplication` 即可。无需把 `org.pkaq` 添加到组件扫描、自动配置包或 Mapper 扫描。引入缓存模块时启用 Spring Cache，业务调度等宿主功能仍由宿主控制。
- 使用 MyBatis-Plus Starter 且存在单个或主数据源时，框架注册 EVA Mapper、实体别名、枚举处理器及 XML。业务 Mapper 加 `@Mapper` 并置于业务根包下，业务自有别名和特殊 XML 位置按需配置。显式 `@MapperScan` 只写业务范围，多数据源无主库时由宿主明确路由和工厂。
- 自定义请求体过滤器继承 `CachedBodyFilter` 并在业务包注册 Bean，默认过滤器自动让位。不要同时保留原来的全包扫描与排除过滤器配置。只有自有功能需要的注解才留在启动类。
- [业务响应码速查](RESPONSE_CODES.md)列出模块、分组、旧值及文案键。先部署能兼容新旧码的客户端，再切换后端。按 `success` 判断成败，登录失效的新码为 `0x00200-00005`，不按旧成功码 `0000` 推断全部操作。操作日志和字典值保持原样。
- 上述自动装配自 1.2.1.9 起生效。依赖旧版的宿主需保留原有扫描声明，升级后再删除。

## 先确定项目能用什么

| 所在项目 | 先看这些文件 | 判断依据 |
| --- | --- | --- |
| EVA-API 本体 | `settings.gradle`、`eva-booter/build.gradle`、各模块的 `build.gradle` | 以当前构建实际包含的模块为准。源码存在不等于已发布 |
| Template-API 及派生项目 | `gradle/libs.versions.toml`、根 `build.gradle`、`api/build.gradle`、`io.nerv.WebBooter` | 先查项目锁定的版本、可导入的类和实际扫描范围。派生项目可能已更改应用模块和根包 |
| 正在运行的应用 | 宿主 `src/main/resources/application.yaml`、`config/eva/eva.yaml`、协议配置及外部配置文件 | 再查当前环境覆盖、条件 Bean、数据库初始化与最终开关。用配置文件传参，不引入环境变量 |
| 查框架实现 | `eva-core`、`eva-components/<组件>`、`eva-auth/<认证模块>`、`eva-modules/eva-sys` | 从对应模块的 `src/main/java/org/pkaq/eva`、`src/main/resources/mapper` 和 `src/test/java` 搜索下表符号 |

使用 1.2.1.8 模板时，启动类仍显式扫描业务根包和 `org.pkaq`。切换到自动装配版本后按上节精简。查系统预置表、角色及资源时读取宿主的 `src/main/resources/db/migration/V1__INITDB.sql`，租户私库结构查 `db/tenant-migration/V1__TENANT_SCHEMA_BASE.sql`。模板默认关闭 Flyway。

### 配置与模块归属

以下归属按 EVA 1.2.1.10 整理。旧版项目请先核对实际依赖。选择新版本时统一升级 EVA 制品并重新编译，保留原 YAML 配置键。直接导入某个实现类前检查编译依赖。

| 需要的能力 | 所属模块 | 配置或入口 |
| --- | --- | --- |
| 通用模型、分页和国际化 | `eva-core` | `CoreProperties` 绑定 `eva.page`、`eva.i18n` |
| 执行人、租户、资源和数据权限 | `eva-starter-access` | `EvaConfig`、`UserContext`、`TenantContext`、`AccessConstants`。Web 和 MyBatis 已公开传递此模块 |
| 认证会话、注册、OpenAPI、Cookie | `eva-auth-core` | `AuthConfig` 扩展 `EvaConfig`，使用 `eva.auth` 与 `eva.cookie`。启用认证组件时两种注入类型使用同一对象 |
| 账号创建、密码、下线事件 | `eva-account` | `IAccountCreation`、`AccountCreationCommand`、`BCryptUtils`（1.2.1.7 及以前）、`UserOfflineEvent`。直接使用时显式引入 |
| 网关、可信代理、重复提交 | `eva-starter-web` | `EvaWebProperties`、`WebConstants`。登录初始化响应 `AuthBootstrapResponse` 也在此模块 |
| 日志采集与归档 | `eva-starter-log` | `BizLogProperties` 绑定 `eva.bizlog`，`BizLogArchiveProperties` 独立绑定 `eva.bizlog.archive`。默认 PostgreSQL 存储需核对 `LOG_BIZ`、`LOG_BIZ_ARCHIVE` 和 `LOG_ERROR`。归档默认开启，关闭业务采集不会关闭异常入库或归档 |
| 缓存、上传、许可证 | `eva-starter-cache`、`eva-starter-file`、`eva-starter-license` | `EvaCacheProperties`、`UploadProperties`、`LicenseProperties` 分别绑定 `eva.cache`、`eva.upload`、`eva.license`。文件实现仍按 `eva.file.type` 选择 |
| 文件与字典缓存键 | `eva-starter-file`、`eva-sys` | 分别使用 `UploadConstants`、`DictConstants` |

### 按模块装配国际化资源（自 1.2.1.5 起）

`I18NInit` 先查宿主的 `spring.messages.basename`，再按模块名查已引入的资源，最后回退到 `i18n/core`。无需在启动模块逐条列举组件。自定义 `messageSource` 时，消息查找由宿主接管。1.2.1.3 仍沿用原配置。

| 模块 | 资源基名 | 内容 |
| --- | --- | --- |
| `eva-core` | `i18n/core` | 通用响应、参数校验、基础异常 |
| `eva-starter-access` | `i18n/access` | 访问权限提示 |
| `eva-auth-core` | `i18n/auth` | 登录、注册、账号及密码校验 |
| `eva-starter-log` | `i18n/log` | 日志模块及描述前缀，保留 `sys.operate.*` 旧键 |
| `eva-sys` | `i18n/sys` | 用户、字典和租户管理 |
| `eva-starter-file` | `i18n/file` | 文件上传与存储 |
| `eva-starter-cache` | `i18n/cache` | 缓存与流水号 |
| `eva-starter-license` | `i18n/license` | 许可安装与校验 |

新增组件有文案时，在所属模块的 `src/main/resources/META-INF/eva/message-bundles.properties` 中登记一行，例如 `eva-orders=i18n/orders`。模块名和资源路径应唯一。默认文案放在 `i18n/orders.properties`，英文放在 `orders_en.properties`，`orders_zh.properties` 只保留中文回退标记，防止英文 JVM 的默认语言覆盖显式中文请求。没有文案的模块无需登记。

### 模板已发布依赖

1.2.1.5 起，`eva-core` 通过 `api` 传递 Boot BOM 管理的 `spring-boot-starter-aspectj`，不再引入 3.5.16 的 `spring-boot-starter-aop`。

**目标基线为 EVA 1.2.1.10。** 下表按该版本的依赖解析结果分类。其他版本先核对差异，不要为使用示例而切换版本。

| 可用范围 | EVA 模块 | 开发时怎么用 |
| --- | --- | --- |
| 编译期直接引入 | `eva-sys`、`eva-starter-web`、`eva-starter-auth-session` 或 `eva-starter-auth-jwt` | 默认选 Session，构建参数 `-PevaAuth=jwt` 选择 JWT。二选一，切换 Spring profile 不会替换协议 |
| 编译期已传入 | `eva-core`、`eva-starter-access`、`eva-starter-mybatis`、`eva-starter-log`、`eva-auth-core` | 可用公共类、接口和注解。无需再声明一套 MyBatis、MVC、日志或认证依赖 |
| 默认仅运行时 | `eva-account`、`eva-starter-cache`、`eva-starter-file` | 优先注入编译期接口。运行时有 Bean 不代表可以直接导入实现类 |
| 按需装配 | `eva-starter-websocket`、`eva-starter-license`、独立的 `eva-license-server` | 模板默认未装配。先核对目标版本有无制品、配置、端点和部署条件 |

新项目做算料、转换可从 `eva-core` 开始。需要数据库时选 `eva-starter-mybatis` 并由宿主提供驱动。普通文件日志用 Spring Boot 的 `logging.file.name`，无需引入数据库。`eva-starter-web` 提供 CRUD 并传递 MyBatis 及 `eva-starter-log`，宿主提供数据源和驱动。升级时移除 `eva-web-mybatis` 和 `eva-log-mybatis`，同步更新控制器及日志 Mapper 的引用。登录和系统管理单独选用，后台任务不必引入整套管理系统。Java 模块 `org.pkaq:eva-starter-web` 与 PC 前端仓库 `eva-web`用途不同。

当前源码使用 `spring-security-crypto` 的 `BCryptPasswordEncoder` 完成密码编码和校验，保留既有预处理步骤。提交给编码器的值按 UTF-8 计算，最多 72 字节。账号模型、Mapper 和创建服务使用 `org.pkaq.eva.account` 下的 `entity`、`mapper`、`service`。许可校验在 `org.pkaq.eva.license`，独立签发服务在 `org.pkaq.eva.license.server`。以上包名变更尚未包含在 1.2.1.7。

## 按需求找现成实现

### 一、接口、模型与查询

| 需求 | 优先复用 | 接入要点 |
| --- | --- | --- |
| 新建接口、统一响应 | `org.pkaq.eva.web.mvc.ctrl.Ctrl`、`org.pkaq.eva.core.mvc.vo.Response` | 使用 `Response.success(data)`、`Response.failure(...)`。先看 `CommonResponseAdvice`、`ExceptionAdvice`、`HttpExceptionAdvice`，避免二次包裹和重复全局异常处理 |
| 参数、返回值和接口文档 | `Bo`、`StdBo`、`IdCodeBo`、`SingleArray`、`DateRangeBo`、`Vo`、`StdVo` | 在 `org.pkaq.eva.core.mvc.bo` 和 `vo` 下查找。用 Jakarta Validation 校验。BO、VO 用中文 `@Schema`，控制器用 `@Tag`、`@Operation`、`@Parameter`。不直接返回 Entity |
| 模型互转 | `org.pkaq.eva.core.mvc.convert.MapConvertConfig`、`Convert` | 参照 `RoleConvert`。用 `@Mapper(config = MapConvertConfig.class)`，相同字段自动映射。自 1.2.1.6 起 Core 仅编译时使用 MapStruct。模板已配置 Lombok、MapStruct 和处理器，独立模块需按实际用途声明 |
| 标准增删改查 | `org.pkaq.eva.web.mvc.ctrl.StdCtrl`、`org.pkaq.eva.mybatis.mvc.service.StdService`、`org.pkaq.eva.mybatis.mvc.entity.StdEntity` | `StdCtrl` 已映射 `/checkUnique`、`/get/{id}`、`/del`、`/switch`。先核对继承后会开放的接口。列表与保存按业务补齐，可参考 `RoleCtrl`、`RoleService`。只要少数接口时直接用 `Ctrl` |
| 分页、过滤、列表转换 | `PageBo` → `StdService.listPage` 或 `org.pkaq.eva.mybatis.util.PageResult` → `PageVo` | `pageNo` 默认 1，`pageSize` 默认 30，校验上限 100。查询 BO 整体传给服务。自定义查询保留分页总数和权限过滤，不手拼第二套分页协议 |
| 审计字段、逻辑删除、并发编辑 | `StdEntity`、`MybatisMetaObjectHandler`、`MybatisPlusConfig` | 复用主键、租户、创建修改信息及 `revision` 等已有字段。核对实体注解和填充条件。自定义 SQL 单独验证逻辑删除、受影响行数、版本冲突与数据范围 |
| 树、层级移动、树选择 | `StdTreeEntity`、`StdTreeMapper`、`StdTreeService`、`StdTreeCtrl`、`TreeHelper.buildTree`、`TreeSelectVo` | 参照 `OrganizationService` 和 `ModuleService`。只需组装展示树时直接使用树工具，移动节点另查父子路径及循环校验 |
| 单据主从、明细 | `StdMultiEntity`、`StdLineEntity`、`StdMultiService`、`StdMultiCtrl` | 先核对主键、`mainId`、明细增删语义与事务。关系表和树节点不能直接当明细。已有 Active Record 模型可查 `StdActiveService`、`StdActiveCtrl` |
| 业务错误与多语言 | `org.pkaq.eva.core.exception.BizAssert`、`BizException`、`CommonCodes`、`SysCodes`、`I18NHelper` | 复用模块错误码，`code.newException(args...)` 直接抛错，`code.newException(cause, args...)` 保留服务端原因。旧版 `new BizException(code, value)` 的单值是响应数据。当前源码新增 `throw BizException.withArgs(code, value)` 插入文案、`throw BizException.withData(code, vo)` 返回可公开数据（1.2.1.7 未包含这两个工厂） |

**订单列表示例**

查询模型继承 `PageBo`。简单条件先查 `StdService.listPage`。下面演示服务方法中如何给 MyBatis-Plus 的条件查询传入分页对象并转换结果。查询条件 `wrapper`、`query`、`mapper`、`convert` 和列表转换方法由业务提供。

```java
PageResult<OrderEntity> page = new PageResult<>(query.getPageNo(), query.getPageSize());
mapper.selectPage(page, wrapper);
return page.map(convert::toListVo);
```

检查返回的 `records`、`total`、`current`、`size`，并用无权账号确认总数与列表的可见范围一致。

### 二、登录、权限和租户

| 需求 | 优先复用 | 接入要点 |
| --- | --- | --- |
| 当前用户、操作人、租户、部门 | `org.pkaq.eva.access.context.UserContext`、`CurrentUser` | 仅在已绑定身份时用 `current()`，未绑定会抛异常。它不能代替登录校验。允许匿名时用 `currentOrNull()`。常用 `getUserId()`、`getTenantId()`、`getOrgId()`、`getPostId()`。不解析 Cookie、请求头或自建 ThreadLocal 获取身份 |
| 定时、队列、异步任务 | `UserContext.runWith(trustedUser, action)` | 仅在确有可信执行人时显式绑定，离开作用域后恢复。请求身份不会自动成为任意后台任务的执行人，不伪造管理员 |
| 登录、会话恢复、轮换、退出 | 所选协议的 `WebSecurityConfig`、`LoginAuthenticationProvider`、`SessionCtrl` 或 `TokenCtrl` | 两端协议都先查 `GET /auth/session`。Session 轮换为 `POST /auth/rotate`，JWT 刷新查 `POST /auth/getAlpha`。复用既有客户端流程，不在业务页自行存令牌或重放写请求 |
| 账号创建、注册、档案 | `org.pkaq.eva.account.IAccountCreation`、`AccountCreationCommand`，认证 SPI 的 `IAccountQuery`、`IAccountProfileQuery`、`IAccountRegistration` | 账号凭据、档案和角色分开处理。需要完整用户管理时查 `UserService`。注册默认关闭，先核对 standalone 与认证开关，不直接写账号表 |
| 管理员和特定能力 | `UserContext.isAdmin()`、`hasCapability(...)`、`PlatformCapabilities` | 按操作所需能力检查，不靠用户名、固定 ID 或前端标记。平台管理使用 `isPlatformAdmin()`，租户管理使用 `isTenantAdmin()`，两者不可互相替代 |
| 菜单、按钮、接口授权 | `AuthorizedMenuService.fetchCurrentMenus()`、`RoleService.fetchResource` / `grantResource`、`ResourceAuthorizationService`、`IResourcePermissionQuery` | 菜单用于导航，操作键用于展示，服务端还要核对 HTTP 方法与路径。若新增、编辑共用保存接口，单独验证两种操作互相拒绝。不要假定旧制品具备本体最新的保存动作校验 |
| 数据范围、岗位准入 | `IPermissionSnapshotQuery`、`MybatisPlusDataPermissionHandler`、`@PostScopeRead`、`PostScopeDataPermissionInterceptor` | 资源授权与数据范围独立。岗位只读入口按方法显式登记。验证本人、跨部门、无范围、列表总数与详情，不能用前端隐藏按钮代替后端检查 |
| 分租户路由、平台访问租户 | `org.pkaq.eva.mybatis.tenant` 下的 `@TenantSchema`、`CoreSchemaExecutor`、`TargetTenantExecutor` | 按业务私库、平台核心库、授权目标租户选择入口。由框架解析可信 schema，禁止拼接客户端传入的库名。验证同号跨租户、冻结和撤权 |
| 对外应用接入与审计 | `AppKeyAuthenticationFilter`、`IAppCredentialQuery`、`IOpenApiAudit`、`OpenApiCallLogCtrl` | 核对 `eva.auth.open-api.enabled` 与 `paths`。与面向开发者的 Swagger/OpenAPI 文档分开配置，不能为接入第三方而直接放开匿名访问 |

模板基础配置中，`eva.auth.authentication.enabled`、`eva.resource-permission.enable`、`eva.data-permission.enable` 分别控制认证、接口资源、数据范围。默认均开启，`eva.tenant.enable` 默认关闭。`eva.auth.permit` 跳过资源判定，`eva.auth.anonymous` 才是匿名访问规则。先看实际部署覆盖。

### 三、已有系统业务

接口路径按控制器相对路径列出。模板默认上下文为 `/api`，客户端已有前缀时不要再次拼接。

| 业务 | 先查 `eva-sys` 或所选认证模块 | 可复用内容 |
| --- | --- | --- |
| 用户、个人资料、密码、授权 | `UserCtrl`、`UserService`、`UserRoleRefSerivce`、`UserPostRefSerivce` | `/sys/account` 下用户查询、保存、重置密码、角色及岗位分配。两个关联服务沿用源码实际拼写。修改角色时核对账号保存同时提交 `roleIds` 的行为 |
| 组织、岗位 | `OrganizationCtrl`、`OrganizationService`、`PostCtrl`、`PostService` | 组织树、岗位列表、调整顺序、冻结状态和人员关系 |
| 菜单、模块、角色 | `ModuleCtrl`、`ModuleService`、`RoleCtrl`、`RoleService`、`AuthCtrl` | 菜单树、角色用户、资源分配、当前用户菜单 `/auth/fetchMenus`。授权变更沿用权限版本与 `ModuleResourceChangedEvent` 机制 |
| 字典、下拉选项、编码校验 | `org.pkaq.eva.sys.dict.service.IDictService`、`DictCtrl`、`@Dict` | 后端查 `queryDict(type)`、校验 `validateItem(type, value)`。前端全量取 `/auth/fetchDicts`，单类查 `/sys/dictionary/query/{code}`。需要翻译时检查字符串字段的序列化结果，避免丢失原编码 |
| 租户、套餐与租户开通 | `TenantService`、`TenantPackageService`、`TenantSchemaProvisioner`、`PlatformTenantInspectCtrl` | 租户生命周期、资源上限和平台只读查看。启用条件、目标租户授权、建库操作分别核对 |
| 通知、在线用户与登录历史 | `NoticeCtrl`、`NoticeService`、`OnlineUserCtrl`、`LoginLogCtrl` | 优先接入已有通知、在线会话和登录审计。发送外部推送、短信等渠道需要另查宿主实现 |
| 前端字典、菜单、权限变更通知 | `ClientVersionChanges`、`ClientVersionStore`、`ClientVersionAdvice` | 沿用 `X-EVA-Version` 响应头和客户端版本同步机制。业务自定义数据有独立的失效条件 |

**状态下拉示例**

先查现有字典编码。后端注入 `IDictService`，通过 `queryDict` 读取选项、`validateItem` 校验提交值。PC 先找 `DictSelector`。如果状态还有流转约束，允许哪些状态互相转换由业务服务校验。

### 四、文件、缓存、日志与通用工具

| 需求 | 优先复用 | 接入要点 |
| --- | --- | --- |
| 附件、头像、缩略图 | 注入 `org.pkaq.eva.web.upload.provider.FileProvider`，`FileUploadCtrl` 仅作运行时路由参考 | 用 `eva.file.type` 选择存储。内置上传接口仅在本地目录或 RustFS 下启用。先查 `POST /upload/file`、`upload`、`storage`、`storageWithThumbnail` 和临时文件清理。业务仍负责附件关联和下载权限 |
| 缓存与 Redis | Spring Cache、`CacheManager`、`RedisConfiguration`、`eva.cache.config` | 先查已有缓存名称、TTL、序列化和失效事件。业务键考虑租户隔离。不要重复创建连接工厂。1.2.1.7 起通用操作用宿主 `RedisTemplate`。仅字符串读取、带有效期的写入、续期和按缓存前缀扫描保留在 `RedisUtil`，先核对编译依赖 |
| 防重复提交 | `org.pkaq.eva.core.annotation.NoRepeatSubmit`、`NoRepeatSubmitAdvice`、`IIdempotencyStore` | 需启用 `eva.norepeat-check` 并核对 `eva.norepeat-ttl`。模板默认关闭。短时去重不能保证订单、支付等业务只执行一次 |
| 操作审计 | `org.pkaq.eva.log.annotation.BizLog`、`BizLogCodes`、`BizLogAdvice`、`BusinessLogRepository` | 使用 `@BizLog`，日志采集配置为 `BizLogProperties`。核对 `eva.bizlog.enabled`、归档配置和脱敏。已有 `BizLogCtrl` 提供查询，不重复插入一条操作日志 |
| 异常与错误追踪 | `ErrorFingerprint`、`LogSanitizer`、`ErrorIncidentRepository`、`ErrorCtrl` | 复用异常处理、指纹、脱敏和错误查询。不要记录密码、密钥、令牌或完整敏感请求 |
| 请求来源、客户端信息 | `org.pkaq.eva.web.client.ClientInfoResolver`、`ClientInfo` | 查 `resolve(request)` 和 `eva.client-info.trusted-proxies`。不要直接信任客户端提供的转发头 |
| 文本、集合和日期 | 1.2.1.7 起在 `org.pkaq.eva.core.util` 下按职责分包。空白判断用 Spring `StringUtils.hasText`，集合判空用 Spring `CollectionUtils.isEmpty`。字段提取用 `collection.CollUtils`，日期用 `date.DateUtils` 和 `date.DatePatterns` | 1.2.1.6 仍使用原包。升级前核对[迁移清单](../README.md#1217-升级说明)、日期格式和时区 |
| 本地文件与类型识别 | `org.pkaq.eva.core.util.file` 下的 `FileTypeUtils.getType`、`FileUtils` 和 `FileToolCodes` | 1.2.1.6 起从 `org.pkaq.eva.core.util` 迁入。更新导入并重新编译，只需依赖 `eva-core` |
| JSON、图片与编号 | `org.pkaq.eva.core.util.json.JsonUtil` 的 `toJson`、`parse`、`readTree`，以及 `ImageUtils.scale`（1.2.1.7 起迁至 `org.pkaq.eva.core.util.file`）、`Snowflake.nextId` | 优先复用已有 JSON 配置。主键、业务单号、排序号分别确认用途 |
| 枚举与数据库类型 | `BaseEnum`、`UniversalEnumTypeHandler` | 先核对枚举值、表字段类型和处理器注册。与业务可维护的字典分开处理 |
| 接口文档与观测 | Springdoc、Knife4j、Actuator、Prometheus | 先看宿主依赖、环境开关与访问范围。开发文档入口查 `/doc.html`，不要默认向外部公开管理端点 |

**JSON 迁移边界（EVA 1.2.1.3）**

- `JsonUtil`、Web 和 Redis 业务值使用 Jackson 3。调用 `parse`、`readTree` 的项目若直接引用 `TypeReference` 或 `JsonNode`，请迁移到 `tools.jackson` 并重新编译。通用注解如 `@JsonFormat` 仍在 `com.fasterxml.jackson.annotation`。
- `LocalDateTime` 默认输出 `yyyy-MM-dd HH:mm:ss`，精度到秒。读取时兼容原有带 `T` 和小数秒的 ISO 文本。字段有专用格式时使用 `@JsonFormat`。旧应用默认无法解析新格式，混合版本部署前需验证共享数据的读取兼容性。
- 1.2.1.7 已[精简工具方法](../README.md#已精简的工具方法)。同名属性复制使用 Spring 的 `org.springframework.beans.BeanUtils.copyProperties`。防重复提交的摘要使用 Spring `DigestUtils`。集合转换优先用 JDK Stream 和 `Collectors`。反序列化泛型列表或映射时复用 `JsonUtil.parse` 和 `tools.jackson.core.type.TypeReference`，输入须符合目标结构。
- Web 和 `JsonUtil` 把长整数输出为字符串。Redis 直接缓存的数值仍为数字。Spring MVC 默认请求绑定使用 Spring Boot 的 `JsonMapper`，不继承 `JsonUtil` 的宽松解析规则。直接调用工具的登录过滤器和签名正文处理仍按工具配置解析。
- Jackson 3 MVC 现在识别 `@Dict` 字段，升级时核对需要原码的字段。未绑定身份、字典无匹配项或无读取权限时保留原码。

**上传业务附件示例**

自 1.2.1.6 起，`eva-starter-file` 支持 RustFS 私有桶，复用已有 MinIO SDK。设置 `eva.file.type=rustfs` 和 `eva.upload.rustfs` 下的 `endpoint`、`access-key`、`secret-key`、`bucket`、`region`（默认 `us-east-1`），配置 `eva.upload.allow-suffix-name`。预建独立私有桶，配置 `temp/` 前缀生命周期。已登录用户通过 `POST /upload/file` 获取 `data.pname`，同一上传人通过 `FileProvider.storage` 或 `storageWithThumbnail` 转正。业务授权后通过 `downLoad` 和 `delFromStorage` 访问当前租户的正式文件，无公开 URL。切换存储需单独迁移旧文件。

使用本地目录时先核对 `eva.upload.temp-path`、`storage-path`、`allow-suffix-name`。临时上传后保存响应里的 `data.pname`，业务确认时转正式存储，并验证失败清理。1.2.1.3 的 `NgFileUtil.storage` 会移动文件但返回 `null`，`downLoad` 为空实现。需要下载时先查宿主已有的受控下载路径，并验收未授权访问被拒绝。

## 涉及客户端时先查哪里

以下是独立客户端仓库内的相对路径。按项目实际使用的 Session、JWT 分支核实。仅有后端模板时不需要引入前端工程。

| 目标 | 搜索入口 |
| --- | --- |
| PC 统一请求、错误、会话 | `eva-web/src/services/auth.ts`、`src/requestErrorConfig.ts`、`src/utils/http.ts`、`authState.ts`，Session 分支再查 `sessionRecovery.ts` 和 `tokenRefresh.ts` |
| PC 权限、字典与刷新 | `src/utils/useMenuAccess.ts`、`resourcePermission.ts`、`dataPermission.ts`、`dictionaryState.ts`、`versionSync.ts`。系统管理页面参考 `src/pages/sys` |
| PC 列表、表单与选择器 | `src/components` 下的 `TablePresentation`、`FormDialog`、`RecordView`、`RecordAuditFields`、`DictSelector`、`TreeSelector`、`Selector` |
| 移动端 | `eva-uni/common/utils/request.uts`、`auth.uts`，Session 分支再查 `auth-session.uts`。接口与路由配置在 `common/config` |

## 找不到能力或准备新增依赖时

1. 在宿主中按上表类名、注解和路由搜现有用法。只有依赖包时，用 IDE 跳转到依赖源码或检查 JAR 的公开签名。区分框架内部实现与供业务调用的接口。
2. 用实际模块名和协议查依赖。以下命令适用于 Template 根目录。JWT 项目在同一命令加 `-PevaAuth=jwt`。EVA 本体将 `:api` 改为 `:eva-booter` 或实际消费模块。

   ```powershell
   gradle :api:dependencies --configuration compileClasspath
   gradle :api:dependencyInsight --dependency eva-starter-file --configuration runtimeClasspath
   gradle :api:dependencies --configuration annotationProcessor
   ```

3. 确认缺的是依赖、配置、数据、版本还是功能。已有能力不重复封装。确需新增依赖时在 `gradle/libs.versions.toml` 维护别名和版本。框架共性缺陷回到 EVA 修复，宿主只使用已发布的兼容版本。
4. 用最小用例验证复用结果。模板的 `EvaConfigurationTest`、`SessionConfigurationTest`、`JwtConfigurationTest` 用于核对装配。EVA 源码可搜索 `DictServiceTest`、`RoleResourceCacheServiceTest`、`MybatisPlusDataPermissionHandlerTest`、`NoRepeatSubmitAdviceTest`、`BizLogAdviceTest`。配置测试不能替代真实权限和读写验证，不对现库试跑初始化脚本。
5. 框架能力、默认配置或模板依赖升级时，复核受影响行，再同步两仓文档。尚未发布的本体能力注明版本边界。派生项目的专属扩展留在项目自己的说明中。
