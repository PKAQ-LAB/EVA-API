package org.pkaq.eva.mybatis.log;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 日志查询尊重数据权限开关。
 */
class LogQueryAccessTest {
    @Test
    void shouldAllowEmptyScopesWhenDataPermissionDisabled() {
        var user = new CurrentUser().setUserId(1L).setTenantId(0L).setDataScopes(List.of());

        UserContext.runWith(user, () -> assertDoesNotThrow(() -> LogQueryAccess.requireAll(false)));
    }

    @Test
    void shouldRejectEmptyScopesWhenDataPermissionEnabled() {
        var user = new CurrentUser().setUserId(1L).setTenantId(0L).setDataScopes(List.of());

        UserContext.runWith(user, () -> assertThrows(RuntimeException.class, () -> LogQueryAccess.requireAll(true)));
    }

    @Test
    void shouldRejectMissingIdentityEvenWhenDataPermissionDisabled() {
        assertThrows(RuntimeException.class, () -> LogQueryAccess.requireAll(false));
    }

    @Test
    void shouldPreserveEnabledAllScopeAccess() {
        var user = new CurrentUser().setUserId(1L).setTenantId(0L)
                .setDataScopes(List.of(new CurrentUser.DataScope("0000", List.of())));

        UserContext.runWith(user, () -> assertDoesNotThrow(() -> LogQueryAccess.requireAll()));
    }
}
