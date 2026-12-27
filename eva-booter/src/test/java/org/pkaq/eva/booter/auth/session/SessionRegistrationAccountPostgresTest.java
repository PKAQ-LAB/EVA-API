package org.pkaq.eva.booter.auth.session;

import org.pkaq.eva.auth.authentication.provider.LoginAuthenticationProvider;
import org.pkaq.eva.auth.authorization.service.AuthPermissionContextService;
import org.pkaq.eva.auth.properties.AuthConfig;
import org.pkaq.eva.auth.session.authentication.domain.AccountDetails;
import org.pkaq.eva.auth.session.authentication.service.AccountDetailsService;
import org.pkaq.eva.auth.session.authentication.service.AccountRegistrationService;
import org.pkaq.eva.auth.spi.IAccountQuery;
import org.pkaq.eva.auth.spi.IAccountRegistration;
import org.pkaq.eva.auth.spi.ITenantAuthRouter;
import org.pkaq.eva.booter.sys.user.RegistrationAccountPostgresTest;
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
