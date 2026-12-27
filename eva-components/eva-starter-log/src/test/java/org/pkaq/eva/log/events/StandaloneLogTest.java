package org.pkaq.eva.log.events;

import org.junit.jupiter.api.Test;
import org.pkaq.eva.core.advice.ExceptionInfo;
import org.pkaq.eva.log.base.BizLogEntity;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证无数据库适配器的任务仍能装配日志监听器。
 *
 * @author PKAQ
 * @date 2026-12-14
 */
class StandaloneLogTest {

    /** 文件日志独立运行时仍标识回滚事件并处理错误摘要。 */
    @Test
    void handlesEventsWithoutDatabase() {
        try (var context = new AnnotationConfigApplicationContext(
                BusinessLogEventHandler.class, ErrorIncidentEventHandler.class)) {
            var business = context.getBean(BusinessLogEventHandler.class);
            BizLogEntity record = new BizLogEntity().setTenantId(0L).setDescription("测试操作");

            business.listenerCommit(new BizLogEvent(record));
            business.listenerRollback(new BizLogEvent(record));
            context.getBean(ErrorIncidentEventHandler.class).onExceptionEvent(new ExceptionInfo());

            assertFalse(record.getSuccess());
            assertTrue(record.getDescription().startsWith(BusinessLogEventHandler.FAILURE_PREFIX));
        }
    }
}
