package org.pkaq.core.auth.adapter.mybatis.audit.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import org.apache.ibatis.type.Alias;

import java.time.LocalDateTime;

/**
 * 登录日志实体
 *
 * @author PKAQ
 */
@Data
@Alias("loginLog")
@TableName("SYS_LOGIN_LOG")
public class LoginLogEntity {

    // 登录日志 ID
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    // 登录操作所属租户 ID
    private Long tenantId;

    // 用户账号 ID
    private Long userId;

    // 登录时提交的账号
    private String account;

    // 已认证的档案姓名快照，旧日志或无档案时为空
    private String userName;

    // 登录方式
    private String loginType;

    // 本次登录或退出是否成功
    private Boolean success;

    // 登录失败原因
    private String failReason;

    // 客户端 IP 地址
    private String ip;

    // 客户端上报的用户代理信息
    private String userAgent;

    // 登录设备类型
    private String device;

    // 客户端上报的应用版本
    private String version;

    // 设备登录会话标识
    private String sessionId;

    // 设备类型
    private String deviceType;

    // 设备型号
    private String deviceModel;

    // 操作系统名称
    private String osName;

    // 操作系统版本
    private String osVersion;

    // 浏览器名称
    private String browserName;

    // 浏览器版本
    private String browserVersion;

    // 设备指纹
    private String deviceFingerprint;

    // 登录风险标记
    private String riskFlags;

    // 会话最近活跃时间
    private LocalDateTime lastActiveAt;

    // 退出登录时间
    private LocalDateTime logoutAt;

    // 退出登录原因
    private String logoutReason;

    // 创建时间
    private LocalDateTime utcCreate;
}
