1.日志异步记录
2.form请求登录参数处理
3.岗位与部门关系表，单用户可在多部门有不同岗位
4.角色/岗位增加权重值（登录返回用户信息时显示获取权重最大的）


## 运行方式

1.启动后台 `web/../Booter`

```java
run main
```

2.启动前台

```
yarn install
yarn start
```

3.访问`http://localhost`

## 目录说明

+ EVA   
    |-eva-web : 单体工程整合层,可将任意eva-*工程接入统一发布   
    ------- 服务包 -------
    |-eva-core : 核心包-框架核心    
        |-src/main/resources   
            |-db/migration : flyway脚本   
            |-spy.properties : p6spy脚本   
            |-mapper : mybatis sql文件   
            |-i18n : 国际化文件  
            |-logback : 日志配置
            |-mybatis-config : myabtis配置   
    |-eva-sys : 基础管理 + 鉴权   
    ------- 可选增强包 -------
    ------- 独立项目包 -------           
    |-eva-server 
  +   |-eva-admin-server spring boot admin server端  
      |-eva-license-server 证书生成/验证   
    |-docs : 文档相关   
        |-db : pdm   
        |-doc : 开发文档   
        |-config : 环境配置   
         |-electron : electron打包配置     
        |-generator : mybatis generator    
        
-----------------------------------------------------------------   

 - 连接池: Hikari
 - 配置加密: Jassypt
 - SQL监控: P6SPY
 - 数据库版本管理: Flyway
 - JSON: jackson
 - 日志: Logback
 - ORM: Mybatis, Mybatis-plus

## 选择用户认证模块

`web-booter` 在构建时选用一种认证协议。业务项目也可以直接依赖下表中的一个模块。

| 模式 | 模块 | 在仓库根目录打包 |
| --- | --- | --- |
| Session（默认） | `org.pkaq:eva-web-auth-session` | `gradle :web-booter:bootJar` |
| JWT | `org.pkaq:eva-web-auth-jwt` | `gradle -PevaAuth=jwt :web-booter:bootJar` |

默认启动包位于 `web-booter/build/libs/`，JWT 启动包位于 `web-booter/build/jwt/libs/`，文件名带 `-jwt.jar` 后缀。JWT 生产环境通过 `EVA_JWT_SECRET` 提供至少 32 字节的签名密钥。

Session 模式使用 Spring Session Redis，多台后端共享会话。网页通过 HttpOnly Cookie 保持登录，原生端使用 Bearer。默认在活动满 10 分钟时更换会话 ID，空闲 7 天或首次登录满 30 天时需要重新登录。旧 ID 返回 HTTP 401，客户端可用当前凭据查询 `GET /auth/session` 确认身份。期限配置在 `eva.auth.session`。

JWT 模式使用 AT 和 RT，刷新端点为 `POST /auth/getAlpha`。部署时使用对应协议的 PC 和移动客户端。两个模块各自包含完整实现；Gradle 使用模块元数据解析时会拒绝同时引入两者。使用 Maven POM 的项目须自行保证只依赖一个。

请求:
1.请求头加入版本号/设备类型

逻辑删除
1.把 DELETED 放到索引最前面
2.超过6个月的数据归档（mongo或者不存），原表物理删除： 策略模式+SPI

日志：
可配置只记录那些包相关的日志
