package org.pkaq.sys.version;

import org.junit.jupiter.api.Test;
import org.pkaq.core.threaduser.ThreadUser;
import org.pkaq.core.threaduser.ThreadUserHelper;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 校验共享版本、租户隔离、事务提交和缓存异常时的降级。
 *
 * @author PKAQ
 * @date 2026-12-09
 */
class ClientVersionStoreTest {
    private final Map<String, String> values = new HashMap<>();
    @SuppressWarnings("unchecked")
    private final HashOperations<String, String, String> hash = mock(HashOperations.class);

    private ClientVersionStore store() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.<String, String>opsForHash()).thenReturn(hash);
        when(hash.multiGet(anyString(), anyList())).thenAnswer(call -> {
            List<String> fields = call.getArgument(1);
            return fields.stream().map(values::get).toList();
        });
        when(hash.putIfAbsent(anyString(), eq("epoch"), anyString())).thenAnswer(call ->
                null == values.putIfAbsent("epoch", call.getArgument(2)));
        when(hash.increment(anyString(), anyString(), eq(1L))).thenAnswer(call -> {
            String field = call.getArgument(1);
            long next = Long.parseLong(values.getOrDefault(field, "0")) + 1L;
            values.put(field, String.valueOf(next));
            return next;
        });
        values.put("epoch", "10");
        return new ClientVersionStore(redis, "eva", "test");
    }

    @Test
    void repeatedChangesAndSharedCountersNeverMaskEachOther() {
        var store = store();
        ThreadUserHelper.runWithUser(new ThreadUser().setUserId(7L).setTenantId(2L), () -> {
            store.onChange(ClientVersionChanges.dictionary());
            store.onChange(ClientVersionChanges.dictionary());
            store.onChange(ClientVersionChanges.permissions());
        });
        store.onChange(ClientVersionChanges.globalDictionary());
        store.onChange(ClientVersionChanges.globalMenu());
        store.onChange(ClientVersionChanges.permissions(1L));
        store.onChange(ClientVersionChanges.globalPermissions());
        assertEquals("13.11.12", store.getVersion(2L));
        assertEquals("11.11.12", store.getVersion(1L));
        assertEquals("11.11.11", store.getVersion(0L));
        values.clear();
        String restored = store.getVersion(0L);
        assertEquals(values.get("epoch"), restored.split("[.]")[0]);
        assertEquals(restored, store.getVersion(2L));
    }

    @Test
    void onlyCommittedDistinctFieldsAdvance() {
        var store = store();
        for (int status : List.of(TransactionSynchronization.STATUS_ROLLED_BACK,
                TransactionSynchronization.STATUS_COMMITTED)) {
            TransactionSynchronizationManager.initSynchronization();
            try {
                store.onChange(ClientVersionChanges.globalMenu());
                store.onChange(ClientVersionChanges.globalMenu());
                store.onChange(ClientVersionChanges.globalPermissions());
                assertEquals("10.10.10", store.getVersion(0L));
                var callbacks = TransactionSynchronizationManager.getSynchronizations();
                assertEquals(2, callbacks.size());
                callbacks.forEach(callback -> callback.afterCompletion(status));
            } finally {
                TransactionSynchronizationManager.clearSynchronization();
            }
        }
        assertEquals("10.11.11", store.getVersion(0L));
    }

    @Test
    void unavailableCacheDoesNotFailBusinessAndLostNotificationIsRetried() {
        var store = store();
        var failure = new DataAccessResourceFailureException("模拟缓存不可用");
        org.mockito.Mockito.doThrow(failure).doAnswer(call -> {
            values.put("1:perm", "1");
            return 1L;
        }).when(hash).increment(anyString(), eq("1:perm"), eq(1L));
        store.onChange(ClientVersionChanges.permissions(1L));
        assertEquals("10.10.11", store.getVersion(1L));
        org.mockito.Mockito.doThrow(failure).when(hash).multiGet(anyString(), anyList());
        assertNull(store.getVersion(1L));
    }
}
