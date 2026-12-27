package org.pkaq.eva.access.context;

import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.access.constant.AccessConstants;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证不依赖 Web 和认证模块的用户上下文。
 * 覆盖匿名调用、后台执行人、作用域恢复和线程复用。
 */
class UserContextTest {
    /**
     * 匿名调用不具有平台身份。
     * 区分必须有身份的访问与允许匿名的读取，避免将匿名租户识别为平台租户。
     */
    @Test
    void rejectsMissingIdentityWhenRequired() {
        assertThrows(NoSuchElementException.class, UserContext::current);
        assertNull(UserContext.currentOrNull());
        assertEquals(-1L, UserContext.getUserId());
        assertEquals(-1L, UserContext.getTenantId());
        assertEquals(-1L, UserContext.getMid());
        assertNull(UserContext.getUserName());
        assertTrue(UserContext.getGrantedRoles().isEmpty());
        assertFalse(UserContext.isAdmin());
        assertFalse(UserContext.isPlatformAdmin());
        assertFalse(UserContext.isTenantAdmin());
        assertFalse(UserContext.hasRole(AccessConstants.ADMIN_ROLE_NAME));
        assertFalse(UserContext.hasCapability("inspect"));
        assertThrows(NullPointerException.class, () -> UserContext.runWith(null, () -> {}));
    }

    /**
     * 后台任务必须显式绑定执行人。
     * 内层任务正常退出或失败后恢复原用户，角色标识字符串不能授予管理员权限。
     */
    @Test
    void restoresOuterIdentityAfterSuccessAndFailure() {
        CurrentUser operator = new CurrentUser().setUserId(7L).setTenantId(23L)
                .setRoles(new String[]{AccessConstants.ADMIN_ROLE_NAME});
        CurrentUser admin = new CurrentUser().setUserId(9L).setTenantId(0L).setCapabilities(Set.of("inspect"))
                .setRolesMap(Map.of(1L, new CurrentUser.GrantedRoles("管理员", AccessConstants.ADMIN_ROLE_NAME)));

        UserContext.runWith(operator, () -> {
            assertFalse(UserContext.isAdmin());
            assertTrue(UserContext.getRoleIdsList().isEmpty());
            UserContext.runWith(admin, () -> {
                assertSame(admin, UserContext.current());
                assertTrue(UserContext.isAdmin());
                assertFalse(UserContext.isPlatformAdmin());
                assertFalse(UserContext.isTenantAdmin());
                assertTrue(UserContext.hasRole(AccessConstants.ADMIN_ROLE_NAME));
                assertFalse(UserContext.hasRole("role_admin"));
                assertFalse(UserContext.hasRole(null));
                assertFalse(UserContext.hasCapability(null));
                assertTrue(UserContext.hasCapability("inspect"));
            });
            assertSame(operator, UserContext.current());
            assertThrows(IllegalStateException.class, () -> UserContext.runWith(admin, () -> {
                throw new IllegalStateException("模拟后台任务中断");
            }));
            assertEquals(7L, UserContext.getUserId());
            assertEquals(23L, UserContext.getTenantId());
            assertFalse(UserContext.hasCapability("inspect"));
        });
        assertNull(UserContext.currentOrNull());
    }

    /**
     * 普通线程池不继承请求身份。
     * 任务显式绑定的执行人也不能泄漏到复用同一线程的下一个任务。
     */
    @Test
    void isolatesReusedWorkerThread() throws Exception {
        CurrentUser user = new CurrentUser().setUserId(5L);
        try (var executor = Executors.newSingleThreadExecutor()) {
            UserContext.runWith(user, () -> assertNull(CompletableFuture.supplyAsync(UserContext::currentOrNull, executor)
                    .orTimeout(5, TimeUnit.SECONDS).join()));
            executor.submit(() -> UserContext.runWith(user, () -> assertSame(user, UserContext.current())))
                    .get(5, TimeUnit.SECONDS);
            assertNull(executor.submit(UserContext::currentOrNull).get(5, TimeUnit.SECONDS));
        }
    }
}
