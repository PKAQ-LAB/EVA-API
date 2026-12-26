package org.pkaq.core.auth.jwt;

import org.pkaq.core.auth.config.JwtAccessProperties;
import org.pkaq.core.auth.authentication.domain.JwtUserDetail;
import org.pkaq.core.auth.authentication.provider.LoginAuthenticationProvider;
import org.pkaq.core.auth.authentication.service.AccountRegistrationService;
import org.pkaq.core.auth.authentication.service.JwtUserDetailsService;
import org.pkaq.core.auth.authorization.service.AuthPermissionContextService;
import org.pkaq.core.auth.spi.IAccountQuery;
import org.pkaq.core.auth.spi.IAccountRegistration;
import org.pkaq.core.auth.spi.ITenantAuthRouter;
import org.pkaq.core.properties.AuthConfig;
import org.pkaq.sys.user.RegistrationAccountPostgresTest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtRegistrationAccountPostgresTest extends RegistrationAccountPostgresTest {
    @Override
    protected AccountRegistrationService registrationService(AuthConfig config, IAccountRegistration accounts) {
        return new AccountRegistrationService(config, accounts, new JwtAccessProperties());
    }

    @Override
    protected LoginAuthenticationProvider loginProvider(IAccountQuery accounts, AuthConfig config,
            AuthPermissionContextService permissions, BCryptPasswordEncoder encoder, ITenantAuthRouter router) {
        return new LoginAuthenticationProvider(new JwtUserDetailsService(accounts, config, permissions), encoder, router);
    }

    @Override
    protected void assertUnassignedPrincipal(Object principal) {
        var details = assertInstanceOf(JwtUserDetail.class, principal);
        assertTrue(details.getAuthorities().isEmpty());
        assertNull(details.getRoleIds());
    }
}
