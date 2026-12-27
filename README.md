# EVA-API

EVA 是一套可按需组合的 Java 后端脚手架。做管理系统时，可以直接使用已有的登录、权限、账号、组织和日志功能。做推送、数据加工或算料任务时，可以只引入计算和持久化需要的库。

**新建业务系统**从 `Template-API` 开始，在自己的业务包里开发。**修改框架**从本仓库的 [eva-booter](eva-booter/build.gradle) 开始，它展示了怎样把各模块装配成一个可运行的应用。

开发前先查 [EVA 脚手架能力清单](docs/EVA_CAPABILITIES.md)，按需求定位现有类、接口、配置开关和使用示例。

## 1.2.1.10 Starter 命名调整

当前源码采用 `eva-starter-<能力>` 和 `org.pkaq.eva.<能力>`。正式版 1.2.1.9 仍使用原坐标与包名。升级前查看[模块及包名对照表](docs/STARTER_MIGRATION.md)。下文带版本号的历史说明保留当时的名称。

## 1.2.1.9 接入变更

应用根包只需 `@SpringBootApplication`。各组件自行装配，使用单一或主数据源的宿主无需声明 EVA 组件、Mapper、别名、类型处理器和 XML 路径。详见[接入条件与覆盖方式](docs/EVA_CAPABILITIES.md#应用启动和响应码)。

业务响应码统一为 `0x0MMGG-NNNNN`。成功与失败分别以 `success` 判断，按[业务响应码速查](docs/RESPONSE_CODES.md)定位具体操作。先升级客户端以兼容新旧码。下文旧版本迁移表保留当时的编码约定。

## 按场景选模块

以下依赖的 group 均为 `org.pkaq`。同一个应用中的 EVA 库使用同一正式版本，版本集中维护在应用的 Gradle 版本目录中。

| 要做的事 | 直接引入 | 提供的能力 |
| --- | --- | --- |
| 算料、数据转换 | `eva-core` | 基础模型、通用异常、分页、国际化和工具 |
| 后台任务需要执行人或租户上下文 | `eva-starter-access` | 包含 Core，提供 `CurrentUser`、`UserContext`、租户上下文与访问策略，无需 Web、Spring Security 或数据库 |
| 批量抽取、写库 | `eva-starter-mybatis` | 包含 core，提供 MyBatis-Plus、`StdEntity`、`StdService`。宿主另配数据库驱动 |
| HTTP 接口和通用 CRUD | `eva-starter-web` | 请求处理、统一响应、接口文档、MyBatis-Plus、`StdCtrl` 和 `@BizLog`。宿主配置数据源和驱动 |
| 为应用接入登录 | `eva-starter-auth-session` 或 `eva-starter-auth-jwt` | 两种协议共用 `eva-auth-core`，可独立于系统管理使用 |
| 接入系统管理 | `eva-sys` | 用户、角色、组织、菜单等业务，包含 BO、VO、服务和实现 |

用到缓存时加 `eva-starter-cache`。业务审计、租户文件分流、异常入库与归档统一由 `eva-starter-log` 提供，`eva-starter-web` 已传递此依赖。账号创建与持久化由 `eva-account` 提供。上传和头像变更依赖文件存储实现，默认宿主在运行时加载 `eva-starter-file`。

当前源码已将 `eva-web-mybatis` 合入 `eva-starter-web`，接口路径不变，控制器已迁至 `org.pkaq.eva.web.mvc.ctrl`。使用已发布的 1.2.1.7 时仍按原坐标接入 CRUD。升级到合并后的版本时将旧依赖替换为 `eva-starter-web`，避免同时加载两份控制器。

`eva-starter-file` 也会经由 Web 引入 JDBC。在默认自动配置下，原来只做文件处理的 Web 宿主也需要检查数据源和驱动配置。无数据库的算料、推送等任务只需 `eva-core`，在 Spring Boot 宿主中配置 `logging.file.name=logs/task.log` 即可写入普通文件日志，按需设置 `logging.logback.rollingpolicy.max-history`。

### 1.2.1.8 升级说明

- 将 `eva-web-mybatis` 替换为 `eva-web`。移除 `eva-log-mybatis`，未使用 Web 但需要业务审计的宿主改用 `eva-log`。同一应用内统一升级并重新编译，避免重复加载控制器或 Mapper。
- `eva-log` 现在引入 MyBatis，使用 PostgreSQL 存储时先核对 `LOG_BIZ`、`LOG_BIZ_ARCHIVE` 和 `LOG_ERROR`。归档默认开启，不启用时设置 `eva.bizlog.archive.enabled=false`。关闭业务采集不会关闭异常入库或归档。按租户分流仍使用 `classpath:eva-logback-spring.xml`，保留 `eva.bizlog` 和 `eva.bizlog.archive`。生产环境根级别为 WARN 时，如需登录和操作文件日志，请将 `logging.level.eva.audit` 设为 INFO。
- 当前源码已移除 `BCryptUtils` 和 `BCryptCodes`。账号模块通过 `spring-security-crypto` 提供 `BCryptPasswordEncoder`，用 `encode` 和 `matches` 替换 `hashpw` 和 `checkpw`。保留原有密码预处理及摘要格式，无需重写已存密码。提交给编码器的值按 UTF-8 计算，最多 72 字节。
- 业务异常原因保留在服务端。单个消息参数使用 `code.newException(value)` 或 `throw BizException.withArgs(code, value)`，响应数据使用 `throw BizException.withData(code, vo)`。旧双参构造器仍把普通单值当作数据。`assertNotBlank` 也拒绝空引用、纯空白和空容器。

### 1.2.1.7 升级说明

本次调整了工具类的包名。使用 1.2.1.6 的项目仍沿用原路径。升级时统一 EVA 组件版本，更新导入、反射类名和配置中的全限定名后重新编译。

| 模块 | 新包名 | 从 `org.pkaq.core.util` 迁入的类 |
| --- | --- | --- |
| eva-core | `org.pkaq.core.util.date` | DateUtils、DatePatterns |
| eva-core | `org.pkaq.core.util.collection` | CollUtils |
| eva-core | `org.pkaq.core.util.reflect` | ReflectUtils |
| eva-core | `org.pkaq.core.util.file` | ImageUtils、IOUtils |

已移除 FastDFS 和 `eva.upload.server-url`。原先配置 `eva.file.type=dfs` 的应用须先迁移存量文件并核对业务引用，再明确选择 `ng`（本地目录）、`minio` 或 `rustfs`。保留 `dfs` 不会启用上传，也不会自动切换到本地目录。使用内置 `POST /upload/file` 时请选择本地目录或 RustFS，MinIO 仅提供存储实现。

文件头探测支持分段读取，可复位流恢复原位置，其他流最多消耗八字节。MinIO 遇到未知类型时关闭探测流并拒绝本次操作。
文件移动禁止覆盖时保留已有目标，复制缓冲区必须大于零。集合字段读取支持继承字段，缺少字段的元素跳过，字段值为 null 时保留。

#### 已精简的工具方法

以下调整自 1.2.1.7 起生效。对外项目升级前请检索旧调用，更新静态导入和反射配置后重新编译。

| 移除项 | 调用方迁移方式 |
| --- | --- |
| `BeanUtils.copyProperties` | 直接使用 `org.springframework.beans.BeanUtils.copyProperties`，参数顺序和忽略字段不变 |
| `SecureUtils.md5` | 防重键使用 Spring `DigestUtils.md5DigestAsHex(text.getBytes())`，保留原有编码和键格式。仅用于兼容原防重键 |
| `StrUtils` | 非空白判断使用 Spring `StringUtils.hasText`，空白判断取反。旧版 `isNotEmpty` 把纯空格视为空白。拼接、移除后缀、空白默认值可复用项目已有的 Commons Lang |
| `ArrayUtils`、`CollUtils.isEmpty/isNotEmpty` | 数组追加和字符串数组合并使用 Spring `ObjectUtils.addObjectToArray` 和 `StringUtils.concatenateStringArrays`。合并空数组时可能复用输入数组，要求独立副本或合并其他类型时请用 `Arrays.copyOf` 与 `System.arraycopy`。集合与映射使用 Spring `CollectionUtils.isEmpty`，非空判断取反 |
| `ClassUtils`、`HeaderUtil`、`RequestUtil`、`CachedRequestUtil` | 注解解析用 Spring `HandlerMethod` 与 `AnnotatedElementUtils`。请求头按业务约定读取和解码，身份取自认证上下文。查找已包装请求用 Spring `WebUtils.getNativeRequest`，只读已有缓存 |
| `RedisUtil` 的通用命令及按模式取键操作 | 仅保留 `get`、`scanPureAll`、`setForTimeMS`、`setForTimeMIN`、`setForTimeCustom`、`expire`。普通键值、哈希、列表、集合和有序集合直接注入原 `RedisTemplate<Object, Object>`。按前缀取键使用 SCAN，核对键前缀、TTL、序列化及租户边界，避免直接替换为批量删除 |
| `GatherUtil` | 用 Stream 和 `Collectors` 转换集合。明确空集合、重复键的保留策略、空值过滤和结果是否可修改。旧版 `convertMap` 默认保留第一条 |
| `ObjectUtils.isNull`、`ReflectHelper`、`ReflectUtils.getFieldValue(Object, Field)` | 使用 `null == value` 和类型明确的访问器。日志按字段名读取仍使用 `ReflectUtils.getFieldValue(Object, String)` |
| `ExceptionUtils` | 对非空异常用 `Exceptions.getStackTraceAsString` 获取完整堆栈。原先按包过滤的调用须保留过滤和脱敏，不能直接改为输出全量堆栈 |
| 其他数组与字符串操作 | 数组使用 Spring `ObjectUtils` 的 `containsElement`、`isEmpty`。文本使用 `StringUtils.hasLength` 取反、`Objects.toString(value, null)` 或 `String.regionMatches`，按场景处理空值 |
| `DateUtils.endOfDay` | 旧方法取次日零点。范围查询用 `DateUtils.addDay(DateUtils.beginOfDay(date), 1)` 作为不包含的上限 |
| `JsonUtil.parseArray`、双参数 `toMap`、`toPojo`、`readTree(JsonParser)` | 泛型列表可用 `JsonUtil.parse(json, new TypeReference<List<UserVo>>() {})`，映射改用 `TypeReference<Map<String, UserVo>>`。单对象需显式包装为数组，解析失败会抛异常。已有 Map 或解析器时按原序列化配置使用 Jackson 的 `convertValue` 或 `readTree` |
| `StringPool`、`SpringUtils.getBean(String)`、`NetUtils.main` | 空字符串和方括号直接使用字面量。优先按类型注入，多实现按需加 `@Qualifier`。网卡诊断移出生产入口 |

### 1.2.1.6 使用 RustFS 私有对象存储

引入 `eva-file` 后，可在宿主的受保护配置文件中选择 RustFS。未启用时沿用原有存储方式。选择器是 `eva.file.type`，连接参数位于 `eva.upload.rustfs`。下例的空值须按部署环境填写，真实密钥不进入项目或发布包。

```yaml
eva:
  file:
    type: rustfs
  upload:
    allow-suffix-name: jpg,jpeg,png
    rustfs:
      endpoint: ""
      access-key: ""
      secret-key: ""
      bucket: ""
      region: us-east-1
```

- 配置 RustFS 的 S3 服务地址。为每个应用和环境预建独立私有桶，允许服务账号在 `temp/` 与 `storage/` 读写、复制和删除对象。应用不会建桶或开放公共访问。用桶生命周期清理过期的 `temp/` 对象。
- 已登录用户调用 `POST /upload/file`，保存 `data.pname`。服务端生成文件名，忽略请求中的路径。上传按后缀白名单校验，内容检查和业务权限由宿主负责。
- 同一上传人调用 `FileProvider.storage(pname)` 转正。临时区按租户和用户隔离，正式区按租户隔离。头像使用 `storageWithThumbnail`，缩略图输出 PNG，原图最多 10 MiB、1600 万像素。
- 业务校验访问权限后调用 `downLoad(pname, out)` 或 `delFromStorage(pname)`。删除同时处理缩略图。存在 Spring 事务时提交后才清理旧文件，失败时按日志核对。对象存储与数据库不共享事务，批量转正逐个执行，失败时核对已经写入的对象。
- 不新增公开下载路由，不返回公开 URL。旧存储中的文件不会自动迁移，切换前需处理存量引用。

### 1.2.1.6 文件工具分包与依赖调整

`eva-core` 的 `FileToolCodes`、`FileTypeUtils`、`FileUtils` 从 `org.pkaq.core.util` 迁至 `org.pkaq.core.util.file`。直接使用时请更新导入、反射类名并重新编译，所有 EVA 组件统一升级。原有方法与错误码保持不变。在 1.2.1.6 中，`ImageUtils` 仍在原包。

Core 仅在编译映射配置时使用 MapStruct。使用映射的业务模块应显式声明 MapStruct，生成实现时还需配置注解处理器。MVC 与 Security 专项测试库由用到它们的模块自行声明。

### 1.2.1.5 国际化资源与 AOP 依赖

`eva-core` 通过 `api` 传递由 Spring Boot 4.2.1 管理的 `spring-boot-starter-aspectj`。下游无需重复引入旧的 `spring-boot-starter-aop`。

应用只需在 `spring.messages.basename` 中填写自己的资源名，使用默认的 `messages.properties` 时可以省略。EVA 先读取应用文案，再按模块名读取已引入组件的文案，最后查找 `i18n/core`。应用自行提供名为 `messageSource` 的 Bean 时，由应用管理消息源。

升级后可以从配置中移除仅为 EVA 填写的 `i18n/i18n` 和 `i18n/sys`。若业务项目在这些路径下有自定义文案，请保留对应配置。直接加载旧 `i18n/SYSI18N` 的代码改为注入 `MessageSource`。

### 1.2.1.3 模块拆分与配置迁移

EVA `1.2.1.3` 已发布到 Nexus。升级时统一所有 EVA 制品版本并重新编译，原有 YAML 键保持不变。

- `eva-web` 和 `eva-data-mybatis` 已公开传递 `eva-access`。只使用 Core 的任务如需绑定执行人，请直接依赖 `eva-access`。
- `EvaConfig` 保留运行模式、租户与权限策略。读取会话、注册、OpenAPI 或 Cookie 时注入 `AuthConfig`。其他配置按[能力清单](docs/EVA_CAPABILITIES.md#配置与模块归属)选择。
- 直接调用账号创建接口或监听账号下线事件时引入 `eva-account`。使用 `AuthBootstrapResponse` 时引入 `eva-web`。这些类保留 Java 包名。
- `CommonConstant` 中的角色和模式、请求头、文件缓存、字典缓存常量分别改用 `AccessConstants`、`WebConstants`、`UploadConstants`、`DictConstants`。

## 从源码构建

本仓库使用 JDK 25、Spring Boot 4.2.1 和 Gradle。以下命令使用本机 Gradle 9.5.1，在仓库根目录执行。

```powershell
gradle --version
gradle testClasses
gradle :eva-booter:bootJar
```

第二条命令编译主代码和测试代码，不执行测试。最后一条生成默认的 Session 启动包。调整依赖时请遵守[模块依赖约束](docs/DEVELOPMENT_RULES.md#eva-模块依赖约束)，按实际依赖图核对模块边界。

| 认证方式 | 构建命令 | 启动包 |
| --- | --- | --- |
| Session | `gradle :eva-booter:bootJar` | `eva-booter/build/libs/eva-booter-<版本>.jar` |
| JWT | `gradle -PevaAuth=jwt :eva-booter:bootJar` | `eva-booter/build/jwt/libs/eva-booter-<版本>-jwt.jar` |

### 启动开发环境

默认 profile 为 `dev`。启动前核对 [宿主配置](eva-booter/src/main/resources/application.yaml)、[开发配置](eva-booter/src/main/resources/application-dev.yaml) 和 [EVA 配置](eva-booter/src/main/resources/config/eva/eva.yaml)。使用独立的 PostgreSQL 和 Redis，确认数据库已有对应版本的表和基础数据。Flyway 默认关闭。

开发配置使用 P6Spy 驱动。下面的 PowerShell 示例假定本机已有开发库，数据库和 Redis 凭据已通过环境变量或本机外部配置提供。

```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:SPRING_DATASOURCE_URL = 'jdbc:p6spy:postgresql://localhost:5432/eva?currentSchema=eva'
$env:SPRING_DATA_REDIS_HOST = 'localhost'
gradle :eva-booter:bootRun
```

默认服务地址为 `http://localhost:9016/api`。若同时运行 Template-API，可用 `SERVER_PORT` 为其中一个应用指定其他端口。

### 选择认证方式

协议在构建时选定，PC 和移动端使用对应的客户端版本。Gradle 模块元数据会阻止两个协议同时加载，仅使用 Maven POM 的应用需自行保证二选一。

- **Session** 使用 Redis 共享会话。网页使用 HttpOnly Cookie，原生端使用 Bearer。默认活动满 10 分钟轮换会话 ID，空闲 7 天或首次登录满 30 天后重新登录。旧 ID 返回 HTTP 401，可用当前凭据请求 `GET /api/auth/session` 确认身份。期限配置在 `eva.auth.session`。
- **JWT** 使用访问令牌和刷新令牌，刷新入口为 `POST /api/auth/getAlpha`。生产环境通过 `EVA_JWT_SECRET` 注入至少 32 字节的签名密钥。

自定义宿主开放管理接口时，须提供认证、授权和可信的身份上下文。启用防重复提交还需要 `IIdempotencyStore`，默认实现由 `eva-starter-cache` 提供。

## 在哪里改代码

| 目录 | 内容 |
| --- | --- |
| [eva-core](eva-core) | Web 和非 Web 应用共用的基础库 |
| [eva-components](eva-components) | Web、MyBatis、缓存、日志、文件、许可、WebSocket 及组合组件 |
| [eva-auth](eva-auth) | 共享认证与授权逻辑、Session 和 JWT 实现 |
| [eva-modules](eva-modules) | 账号与系统管理业务，按业务分包 |
| [eva-server](eva-server) | 可单独部署的许可服务 |
| [eva-booter](eva-booter) | 应用入口、运行配置、初始化脚本和集成测试 |

模块清单见 [settings.gradle](settings.gradle)，依赖版本见 [版本目录](gradle/libs.versions.toml)。开发前阅读 [开发规则](docs/DEVELOPMENT_RULES.md)，发布库时按 [Nexus 发布说明](docs/NEXUS_PUBLISH.md) 核对版本和目标仓库。

## 从旧版升级

### 1.2.1.2 通用响应和 JSON

升级时统一替换 EVA 依赖并重新编译所有引用方。旧版常量和 Jackson 类型的直接引用需要同步调整。

| 原用法 | 迁移方式 |
| --- | --- |
| `ResponseCodes` | 改用 `org.pkaq.core.codes.CommonCodes`。操作、保存、编辑、删除、查询成功均为 `0000`，分别用 `common.operate_success`、`common.save_success`、`common.edit_success`、`common.delete_success`、`common.query_success` 覆盖文案 |
| `CommonCodes` 中的登录、令牌及许可码 | 迁至 `org.pkaq.core.auth.AuthCodes` 和 `org.pkaq.license.LicenseCodes`，沿用原码和消息键 |
| 上传、文件删除和图片错误 | 上传使用 `org.pkaq.core.upload.UploadCodes`，删除和图片处理使用 `org.pkaq.core.util.file.FileToolCodes`。未使用的两项微信错误码已移除 |
| `Ctrl.success(data, bizCode)` 和 `Ctrl.success(data, msg)` | 数据进入 `data`。旧版 `StdActiveCtrl` 和 `StdMultiCtrl` 保存默认返回空数据，按需覆盖 `protected Vo toSaveVo(E entity)`，只转换可以公开的字段 |
| Jackson 2 的 `TypeReference`、`JsonNode` 和 `JsonParser` | 改用 Jackson 3 的 `tools.jackson` 对应类型，通用注解仍在 `com.fasterxml.jackson.annotation`。Web 注入 Spring Boot 的 `JsonMapper`，核对 `@Dict` 翻译后的显示值 |

`LocalDateTime` 默认输出 `yyyy-MM-dd HH:mm:ss`，读取兼容带 `T` 和小数秒的旧值。需要保留小数秒的字段请显式使用 `@JsonFormat`。混合版本共享缓存前先确认旧应用可以读取新格式。Web 和 `JsonUtil` 继续将长整数写为字符串，Redis 直接缓存的数值仍为数字。

### 1.2.0.5 MyBatis 依赖

使用合并后 `eva-web` 的项目可以移除为 CRUD、类型处理器、MyBatis-Plus 配置和 `@BizLog` 单独添加的依赖。非 Web 项目使用 `eva-data-mybatis` 即可获得 MyBatis-Plus 及其 JDBC 支持。

升级前请确认宿主已声明数据库驱动。使用 Flyway 的应用还要显式选择对应的数据库插件，例如 PostgreSQL 使用 `flyway-database-postgresql`。两个 MyBatis 组件均不再附带数据库插件，可以删除针对 `flyway-mysql` 的排除规则。业务代码使用的 Lombok 和 MapStruct 注解处理器仍由应用配置。

### 1.2.0.3 用户上下文

使用过旧版 Java 用户上下文的应用需要迁移源码后重新编译。类型统一移到 `org.pkaq.core.context`，Session 和 JWT 的客户端凭据格式保持不变。

| 旧入口 | 新入口 |
| --- | --- |
| `ThreadUser`、`ThreadUserHelper` | `CurrentUser`、`UserContext` |
| `getCurrentUser()` | `UserContext.current()`，必须有身份，未绑定时抛出 `NoSuchElementException` |
| `getCurrentUserOrNull()` | `UserContext.currentOrNull()`，未绑定时返回 `null` |
| `runWithUser(user, action)` | `UserContext.runWith(user, action)` |
| `getUsetGrantedRoles()`、`getUsetGrantedRoleList()` | `getGrantedRoles()`、`getGrantedRoleList()` |

Session 和 JWT 在认证通过后绑定身份。非 Web 任务可用 `UserContext.runWith(systemUser, () -> orderService.calculate())` 显式指定可信执行人。`runWith` 拒绝空身份。嵌套调用结束或抛出异常时恢复外层身份，普通线程池任务需要自行绑定。

未绑定时，用户、租户和模块 ID 均为 `-1`，其中 `getMid()` 已修复空值拆箱异常。`getRolePermission()` 在未加载权限映射时返回空映射。需要身份的操作应先调用 `current()`，再按业务规则校验权限。

### 旧模块对应关系

| 原模块 | 新模块 |
| --- | --- |
| `eva-core-common`、`eva-core-contract` | `eva-core`，HTTP 功能另加 `eva-web` |
| `eva-web-core` | `eva-web` |
| `eva-core-data-mybatis` | `eva-data-mybatis`，按引用补充 `eva-web`、`eva-account`、`eva-log` |
| `eva-core-log`、`eva-core-cache`、`eva-core-upload` | `eva-log`、`eva-cache`、`eva-file` |
| `eva-core-websocket`、`eva-core-license` | `eva-websocket`、`eva-license` |
| `eva-web-auth-session`、`eva-web-auth-jwt` | `eva-auth-session`、`eva-auth-jwt` |
| `eva-web-sys-domain`、`eva-web-sys-service` | `eva-sys` |
| `web-booter` | `eva-booter` |

升级时一次替换整组坐标。原 Java 包名保留，新旧 JAR 混用可能加载同名类。原来只依赖系统管理契约的应用，需评估引入完整 `eva-sys` 实现的影响。

**数据库升级需单独处理。** [V1 初始化脚本](eva-booter/src/main/resources/db/migration/V1__INITDB.sql) 仅用于新空库。登录日志使用 `SYS_LOGIN_LOG.USER_NAME` 保存登录时的姓名快照。生成器接口 `POST /dev/generator/prompt` 已退役，新库移除了对应菜单和资源。既有库需单独核对字段、菜单和 Flyway 历史校验和，禁止重跑 V1 或自动修复历史。

## 隔离验证 PostgreSQL

Windows 下将 `EVA_PG_TEST_JAR` 指向可信的 `embedded-postgres-binaries-windows-amd64-14.22.0.jar`，再运行宿主的合成库测试。

```powershell
gradle -I gradle/isolated-postgres.init.gradle "-PevaPgTestJar=$env:EVA_PG_TEST_JAR" :eva-booter:test --tests "*PostgresTest"
```

[隔离脚本](gradle/isolated-postgres.init.gradle) 为每次测试创建独立目录。JDBC 验证记录位于 `.gradle/eva-jdbc`，额外的操作系统进程观察需单独执行。
