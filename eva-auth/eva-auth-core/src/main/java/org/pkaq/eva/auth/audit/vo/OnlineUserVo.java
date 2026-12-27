package org.pkaq.eva.auth.audit.vo;

import lombok.Data;
import org.pkaq.eva.core.mvc.vo.Vo;

/**
 * 在线用户视图；禁止向前端返回原始 Token。
 *
 * @author PKAQ
 */
@Data
public class OnlineUserVo implements Vo {
    // 数据所属租户 ID
    private Long tenantId;

    // 用户账号 ID
    private Long userId;

    // 服务端认证账号，旧会话缺失时为空
    private String account;

    // 设备登录会话标识
    private String sessionId;

    // 登录设备类型
    private String device;

    // 客户端上报的应用版本
    private String version;

    // 客户端 IP 地址
    private String ip;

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

    // 凭据签发时间
    private Object issuedAt;

    // 凭据到期时间
    private Object expireAt;

    // 首次登录时间
    private Object loginTime;

    // 会话最近活跃时间
    private Object lastActiveAt;
}
