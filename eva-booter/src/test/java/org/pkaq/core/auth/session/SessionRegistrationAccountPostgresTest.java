package org.pkaq.core.auth.session;

import org.pkaq.core.auth.authentication.domain.AccountDetails;
import org.pkaq.core.auth.authentication.provider.LoginAuthenticationProvider;
import org.pkaq.core.auth.authentication.service.AccountRegistrationService;
import org.pkaq.core.auth.authentication.service.AccountDetailsService;
import org.pkaq.core.auth.authorization.service.AuthPermissionContextService;
import org.pkaq.core.auth.spi.IAccountQuery;
import org.pkaq.core.auth.spi.IAccountRegistration;
import org.pkaq.core.auth.spi.ITenantAuthRouter;
import org.pkaq.core.properties.AuthConfig;
import org.pkaq.sys.user.RegistrationAccountPostgresTest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionRegistrationAccountPostgresTest extends RegistrationAccountPostgresTest {
    @Override
    protected AccountRegistrationService registrationService(AuthConfig config, IAccountRegistration accounts) {
        return new AccountRegistrationService(config, accounts);
    }

    @Override
    protected LoginAuthenticationProvider loginProvider(IAccountQuery accounts, AuthConfig config,
            AuthPermissionContextService permissions, BCryptPasswordEncoder encoder, ITenantAuthRouter router) {
        return new LoginAuthenticationProvider(new AccountDetailsService(accounts, config, permissions), encoder, router);
    }

    @Override
    protected void assertUnassignedPrincipal(Object principal) {
        var details = assertInstanceOf(AccountDetails.class, principal);
        assertTrue(details.getAuthorities().isEmpty());
    }
}
