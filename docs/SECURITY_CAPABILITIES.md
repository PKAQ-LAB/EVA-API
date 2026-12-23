# 安全能力组合

本项目保留现有 Gradle 模块结构。认证、接口资源权限和数据权限分别控制；自助注册默认关闭，仅 standalone 可以开启。

## 配置位置

公共配置位于 `web-booter/src/main/resources/config/eva/eva.yaml`，环境覆盖位于同目录的 `eva-dev.yaml`、`eva-prod.yaml`。由 `application.yaml` 的 `spring.config.import` 加载，仍通过 `spring.profiles.active` 切换环境。

| 场景 | `eva.auth.authentication.enabled` | `eva.resource-permission.enable` | `eva.data-permission.enable` |
| --- | --- | --- | --- |
| 普通应用，仅登录认证 | true | false | false |
| 登录与接口资源权限 | true | true | false |
| 登录与数据权限 | true | false | true |
| 完整管理系统 | true | true | true |
| 显式公开路径应用 | false | false | false |

以上开关在启动时读取，需要重启生效；不是在线热切换开关。

## 认证与权限边界

- `eva.auth.authentication.enabled` 默认 true，既有应用不设置该项时保持启用。
- `web-booter` 默认选用 Session 模块；构建时可通过 `-PevaAuth=jwt` 选用 JWT 模块。各模块分别读取 `eva.auth.session.enabled` 或 `eva.auth.jwt.enabled`。两者均支持独立的 `eva.auth.open-api.enabled` 开关，且都受认证总开关控制。
- 开启认证却关闭全部现有认证机制时，启动失败。
- 关闭认证却开启资源权限、数据权限或租户时，启动失败。
- 关闭认证时仅 `eva.auth.anonymous` 显式声明的公开路径可访问，其他路径拒绝；不能把关闭认证理解为开放整个管理后台。登录、刷新和退出入口不作为公开业务接口继续工作。
- `eva.auth.permit` 只跳过接口资源判定，不跳过身份认证；它与 `anonymous` 的用途不同。
- 关闭接口资源权限后仍校验当前协议凭据、账号和租户状态、schema 世代及权限版本。
- 单体应用关闭资源权限和数据权限后，默认不加载角色关联。需要按角色判断身份时可设置 `eva.auth.authentication.load-roles: true`，此时需要账号、角色和账号角色关联表，无需管理档案表。平台模式、资源权限或数据权限仍按原有规则加载角色。
- 数据权限可独立于接口资源权限开启；当前数据范围仍来源于角色上的 `data_scope/data_org_ids`。没有范围的已认证用户拒绝查询，不能因为没有角色而默认取得全部数据或本人数据。
- 数据权限 SQL 仍在 `eva-core-data-mybatis` 执行，并先于分页插件处理，使分页数据和总数采用相同范围。

## 管理员身份与能力

| 请求身份 | `UserContext.isAdmin()` | `isPlatformAdmin()` | `isTenantAdmin()` |
| --- | --- | --- | --- |
| 单体零租户的系统管理员 | 是 | 否 | 否 |
| 平台零租户的系统管理员 | 是 | 是 | 否 |
| 业务租户私有库的内置管理员 | 是 | 否 | 是 |
| 匿名、普通用户或未加载角色 | 否 | 否 | 否 |

- 系统管理员使用原始编码 `ROLE_ADMIN`。私有库租户管理员使用受保护的 `TENANT_ADMIN` 和只读状态 9999，授权编码为 `ROLE_TENANT_ADMIN`。普通角色的大小写或前缀转换不能产生管理员资格。
- 本地管理操作使用 `isAdmin()`，跨租户管理必须检查 `isPlatformAdmin()`。特定功能继续校验 `hasCapability(...)` 和接口资源权限。按完整授权编码查询角色使用 `hasRole(...)`。
- 后台任务通过 `UserContext.runWith` 绑定可信执行人时需提供有效用户编号、租户编号与授予的角色映射。部署模式默认单体，平台和租户任务应通过 `setApplicationMode` 传入服务端实际运行模式。
- Session 恢复和轮换按当前请求返回角色与能力。登录日志、开放接口审计等敏感操作继续在读取前复核数据库中的有效授权。

## 使用示例

纯认证应用的环境覆盖：

```yaml
eva:
  auth:
    authentication:
      enabled: true
    jwt:
      enabled: true
    open-api:
      enabled: false
  resource-permission:
    enable: false
  data-permission:
    enable: false
  tenant:
    enable: false
```

仅开放显式公开路径：

```yaml
eva:
  auth:
    authentication:
      enabled: false
    anonymous:
      - /public/ping
  resource-permission:
    enable: false
  data-permission:
    enable: false
  tenant:
    enable: false
```

这仍是现有完整脚手架的配置组合，不代表启动应用已经移除 Redis、数据库、系统管理 Bean 或数据库表。构建依赖与业务模块裁剪需要按具体应用另行处理。

## 模型与后续事项

### 认证模块内部依赖边界

认证模块保留现有 Gradle 模块，不新增仅有少量类的物理子模块。内部通过以下职责边界隔离数据库与会话存储实现：

| 包 | 职责 |
| --- | --- |
| `authentication` | 登录、本模块的请求凭据验证、响应处理与身份模型 |
| `authorization` | 接口资源判定、角色与数据范围上下文 |
| `spi` | 账号、权限、会话、租户路由、应用凭据与审计的接口及普通快照模型 |
| `adapter.mybatis` | 数据库投影、Mapper、查询与持久化实现 |
| `adapter.redis` | Redis 会话存储实现 |
| `adapter.tenant` | schema 路由及租户解析实现 |
| `config` | Spring Security 装配 |

核心认证与授权只使用 SPI，不导入 Mapper、数据库 Entity 或具体存储适配器；SPI 快照不继承 `StdEntity`，也不包含 MyBatis 分页或 SQL 映射类型。系统管理用户写模型与认证只读投影继续分别承担 CRUD 和凭证校验，避免认证反向依赖整个系统管理模块。

两个模块分别维护自己的认证逻辑、SPI 和存储适配器。Gradle `api` 公开 Web/Security 签名需要的类型，缓存、日志和 MyBatis 以 `implementation` 参与默认运行时装配。直接使用适配器及其存储参数的宿主需显式声明对应依赖。

审计后台的列表查询、管理接口可以面向存储适配器；认证过程中的审计写入使用 SPI。数据权限 SQL 拦截仍属于 `eva-core-data-mybatis`，不移入认证核心。

包迁移改变 Java 全限定类名：旧 `security` / `domain` 对应 `authentication`，旧用户、角色及 RBAC 持久化包对应 `adapter.mybatis`，具体租户与 Redis 会话实现对应 `adapter.tenant` / `adapter.redis`。仓库内导入及 Mapper XML 随迁移更新；仓库外直接引用旧类名的应用需要同步导入并重新编译，不能视为二进制兼容发布。HTTP 路径、响应、数据库结构和 Redis key 不因分包而变化。

账号持久化已拆为 `SYS_ACCOUNT` 和可选 `SYS_ACCOUNT_PROFILE`，保留账号 ID 和原管理 API。公共 `IAccountCreation` 统一创建规则，认证只读投影与用户管理组合视图仍职责分离，纯认证不反向依赖系统管理服务，单体默认也不查询资料、角色或租户表。

注册入口 `POST /auth/register` 由 `eva.auth.registration.enabled` 控制，默认 false。仅 standalone、未启用租户且认证和 JWT 开启时有效。新账号不创建管理资料、部门、岗位或角色，不自动登录，不返回 Token。配置关闭时 anonymous 通配配置不得绕过注册门控。具体数据库升级、密码协议兼容和验证记录见 [账号资料与注册说明](ACCOUNT_PROFILE_AND_REGISTRATION.md)。

现有“本人”数据范围包含创建者与修改者，后台任务无用户上下文时不注入用户数据范围。这些既有业务语义保持不变；需要收紧时须单独确认并补业务回归。
