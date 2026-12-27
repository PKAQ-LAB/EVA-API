# EVA Starter 与 Java 包迁移

适用于 EVA 1.2.1.10。从 1.2.1.9 及更早版本升级时，需同步替换模块坐标和 Java 包名，并重新编译所有依赖 EVA 的模块。

## 模块对应表

Maven group 保持 `org.pkaq`。组件和认证实现直接使用 Starter 名称，没有额外包装模块。Java 根包按职责命名，不包含 `starter`。

| 原模块 | 新模块 | Java 根包 |
| --- | --- | --- |
| `eva-access` | [`eva-starter-access`](../eva-components/eva-starter-access/build.gradle) | `org.pkaq.eva.access` |
| `eva-cache` | [`eva-starter-cache`](../eva-components/eva-starter-cache/build.gradle) | `org.pkaq.eva.cache` |
| `eva-data-mybatis` | [`eva-starter-mybatis`](../eva-components/eva-starter-mybatis/build.gradle) | `org.pkaq.eva.mybatis` |
| `eva-file` | [`eva-starter-file`](../eva-components/eva-starter-file/build.gradle) | `org.pkaq.eva.file` |
| `eva-license` | [`eva-starter-license`](../eva-components/eva-starter-license/build.gradle) | `org.pkaq.eva.license` |
| `eva-log` | [`eva-starter-log`](../eva-components/eva-starter-log/build.gradle) | `org.pkaq.eva.log` |
| `eva-web` | [`eva-starter-web`](../eva-components/eva-starter-web/build.gradle) | `org.pkaq.eva.web` |
| `eva-websocket` | [`eva-starter-websocket`](../eva-components/eva-starter-websocket/build.gradle) | `org.pkaq.eva.websocket` |
| `eva-auth-session` | [`eva-starter-auth-session`](../eva-auth/eva-starter-auth-session/build.gradle) | `org.pkaq.eva.auth.session` |
| `eva-auth-jwt` | [`eva-starter-auth-jwt`](../eva-auth/eva-starter-auth-jwt/build.gradle) | `org.pkaq.eva.auth.jwt` |
| `eva-core` | [`eva-core`](../eva-core/build.gradle) | `org.pkaq.eva.core` |
| `eva-auth-core` | [`eva-auth-core`](../eva-auth/eva-auth-core/build.gradle) | `org.pkaq.eva.auth` |
| `eva-account` | [`eva-account`](../eva-modules/eva-account/build.gradle) | `org.pkaq.eva.account` |
| `eva-sys` | [`eva-sys`](../eva-modules/eva-sys/build.gradle) | `org.pkaq.eva.sys` |
| `eva-booter` | [`eva-booter`](../eva-booter/build.gradle) | `org.pkaq.eva.booter` |
| `eva-license-server` | [`eva-license-server`](../eva-server/eva-license-server/build.gradle) | `org.pkaq.eva.license.server` |

## 升级顺序

1. 先更新版本目录中实际使用的模块坐标。Session 和 JWT 只选一个，保留原来的认证开关、YAML 键和数据库结构。检查运行时依赖树，避免同时加载新旧制品。
2. 按下表迁移类型。旧包中的类型可能属于不同模块，逐个核对 import、反射、XML namespace、resultType、跨命名空间的 select 以及自定义切面。
3. 启动类放在业务根包。框架只扫描 `org.pkaq.eva` 下的 Mapper 和实体别名。宿主无需扫描框架包，自定义业务扫描范围只包含业务包。
4. 重新编译并验证登录、权限拒绝、租户隔离和审计记录。依赖类全名的自定义缓存键会变化，历史异常仍按旧类名分组。既有许可存储键和证书资源路径保持不变。

## 常用类型示例

| 类名 | 旧包 | 新包 |
| --- | --- | --- |
| `CommonCodes` | `org.pkaq.core.codes` | `org.pkaq.eva.core.codes` |
| `BizException` | `org.pkaq.core.exception` | `org.pkaq.eva.core.exception` |
| `UserContext` | `org.pkaq.core.context` | `org.pkaq.eva.access.context` |
| `IAccountCreation` | `org.pkaq.core.account` | `org.pkaq.eva.account` |
| `AccountEntity` | `org.pkaq.core.account.entity` | `org.pkaq.eva.account.entity` |
| `AuthCodes` | `org.pkaq.core.auth` | `org.pkaq.eva.auth` |
| `WebSecurityConfig` | `org.pkaq.core.auth.config` | `org.pkaq.eva.auth.jwt.config` |
| `WebSecurityConfig` | `org.pkaq.core.auth.config` | `org.pkaq.eva.auth.session.config` |
| `IAuthSessionStore` | `org.pkaq.core.auth.spi` | `org.pkaq.eva.auth.jwt.spi` |
| `IAuthSessionStore` | `org.pkaq.core.auth.spi` | `org.pkaq.eva.auth.session.spi` |
| `Ctrl` | `org.pkaq.core.mvc.ctrl` | `org.pkaq.eva.web.mvc.ctrl` |
| `StdCtrl` | `org.pkaq.core.mybatis.mvc.ctrl` | `org.pkaq.eva.web.mvc.ctrl` |
| `StdService` | `org.pkaq.core.mybatis.mvc.service` | `org.pkaq.eva.mybatis.mvc.service` |
| `StdEntity` | `org.pkaq.core.mybatis.mvc.entity` | `org.pkaq.eva.mybatis.mvc.entity` |
| `Response` | `org.pkaq.core.mvc.vo` | `org.pkaq.eva.core.mvc.vo` |
| `BizLog` | `org.pkaq.core.log.annotation` | `org.pkaq.eva.log.annotation` |
| `FileProvider` | `org.pkaq.core.upload.provider` | `org.pkaq.eva.web.upload.provider` |
| `UploadCodes` | `org.pkaq.core.upload` | `org.pkaq.eva.file` |
| `LicenseCodes` | `org.pkaq.license` | `org.pkaq.eva.license` |
| `WebBooter` | `org.pkaq` | `org.pkaq.eva.booter` |
