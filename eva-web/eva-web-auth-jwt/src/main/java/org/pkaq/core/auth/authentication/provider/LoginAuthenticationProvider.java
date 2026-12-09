package org.pkaq.core.auth.authentication.provider;

import lombok.Getter;
import lombok.Setter;
import org.pkaq.core.auth.AuthCodes;
import org.pkaq.core.auth.authentication.service.JwtUserDetailsService;
import org.pkaq.core.auth.spi.ITenantAuthRouter;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.AbstractUserDetailsAuthenticationProvider;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 自定义登录认证逻辑
 *
 * @author PKAQ
 */
@Getter
@Setter
@Component
public class LoginAuthenticationProvider extends AbstractUserDetailsAuthenticationProvider {

    // 登录身份加载服务
    private JwtUserDetailsService userDetailsService;

    // 口令编码与校验器
    private PasswordEncoder passwordEncoder;

    // 租户认证查询路由服务
    private final ITenantAuthRouter tenantAuthRoutingService;

    /**
     * 装配账号密码认证依赖。
     * 绑定账号查询、租户路由及密码校验器。
     */
    public LoginAuthenticationProvider(JwtUserDetailsService userDetailsService, PasswordEncoder passwordEncoder,
                                       ITenantAuthRouter tenantAuthRoutingService) {
        this.userDetailsService = userDetailsService;
        this.passwordEncoder = passwordEncoder;
        this.tenantAuthRoutingService = tenantAuthRoutingService;
        this.setHideUserNotFoundExceptions(true);
    }

    /**
     * 查询用户
     * 核实凭据参数，在对应租户范围内读取用户详情。
     *
     * @param username       账号
     * @param authentication 认证信息
     * @return 用户明细
     */
    @Override
    protected UserDetails retrieveUser(String username, UsernamePasswordAuthenticationToken authentication) {
        String password = (String) authentication.getCredentials();

        AuthCodes.ACCOUNT_OR_PWD_ERROR.assertNotNull(username);
        AuthCodes.ACCOUNT_OR_PWD_ERROR.assertNotNull(password);

        username = username.trim();

        UserDetails user;

        // 租户登录需在对应数据范围内加载账号
        if (authentication instanceof TenantLoginAuthenticationToken tenantToken) {
            String normalizedUsername = username;
            user = tenantAuthRoutingService.execute(tenantToken.getTenantId(),
                    () -> userDetailsService.loadTenantUser(normalizedUsername, tenantToken.getTenantId()));
        } else {
            user = this.getUserDetailsService().loadUserByUsername(username);
        }

        AuthCodes.ACCOUNT_OR_PWD_ERROR.assertNotNull(user);

        return user;
    }

    /**
     * 校验密码
     * 用密码编码器比对输入与存储摘要，不一致时拒绝登录。
     *
     * @param userDetails    用户明细
     * @param authentication 认证信息
     */
    @Override
    protected void additionalAuthenticationChecks(UserDetails userDetails,
                                                  UsernamePasswordAuthenticationToken authentication) {
        AuthCodes.LOGIN_ERROR.assertNotNull(authentication.getCredentials(), AuthCodes.ACCOUNT_OR_PWD_ERROR);

        String presentedPassword = String.valueOf(authentication.getCredentials());

        boolean matches = this.passwordEncoder.matches(presentedPassword, userDetails.getPassword());

        // 密码比对失败时终止本次认证
        if (!matches) {
            throw new BadCredentialsException(AuthCodes.ACCOUNT_OR_PWD_ERROR.getMsg());
        }

    }

    /**
     * 选择可处理的认证请求。
     * 仅受理用户名密码认证类型及其子类。
     */
    @Override
    public boolean supports(Class<?> authentication) {
        return (UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication));
    }
}

