package org.pkaq.core.auth.spi;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;

/**
 * 提供平台及租户账号的登录详情。
 * 认证入口复用同一租户路由，具体身份由选中的协议构建。
 */
public interface ITenantUserDetailsService extends UserDetailsService {
    /**
     * 加载当前租户中的登录账号。
     * 调用前已核实租户并切换到对应的数据范围。
     */
    UserDetails loadTenantUser(String account, Long tenantId);
}
