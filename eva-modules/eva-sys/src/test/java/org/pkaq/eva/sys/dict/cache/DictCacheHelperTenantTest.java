package org.pkaq.eva.sys.dict.cache;

import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.access.tenant.TenantContext;
import org.pkaq.eva.cache.util.RedisUtil;
import org.pkaq.eva.sys.constant.DictConstants;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

/**
 * 验证字典缓存按租户 schema 隔离。
 *
 * @author PKAQ
 */
class DictCacheHelperTenantTest {

    @AfterEach
    void clearContext() {
        TenantContext.clear();
    }

    @Test
    void isolatesSameDictionaryCodeAcrossTenantSchemas() {
        ConcurrentMapCacheManager manager = new ConcurrentMapCacheManager(DictConstants.CACHE_DICTDATA);
        RedisUtil redisUtil = mock(RedisUtil.class);
        DictCacheHelper helper = new DictCacheHelper(manager, redisUtil);

        DictCacheHelper.Owner one = new DictCacheHelper.Owner("tenant_101", "BUSINESS");
        DictCacheHelper.Owner two = new DictCacheHelper.Owner("tenant_102", "BUSINESS");
        TenantContext.bind(101L, "tenant_101");
        helper.cachePut(one, "status", Map.of("1", "启用"));

        TenantContext.bind(102L, "tenant_102");
        assertNull(helper.get(two, "status"));
        helper.cachePut(two, "status", Map.of("1", "正常"));

        TenantContext.bind(101L, "tenant_101");
        assertEquals("启用", helper.get(one, "status").get("1"));
        Map<String, Object> cachedDictionaries = Map.of(
                "v2::tenant_101::BUSINESS::status", Map.of("1", "启用"),
                "v2::tenant_102::BUSINESS::status", Map.of("1", "正常"));
        doReturn(cachedDictionaries).when(redisUtil)
                .scanPureAll(DictConstants.CACHE_DICTDATA, "v2::tenant_101::BUSINESS::");
        helper.removeAll(one);
        assertNull(helper.get(one, "status"));

        TenantContext.bind(102L, "tenant_102");
        assertEquals("正常", helper.get(two, "status").get("1"));
    }
}
