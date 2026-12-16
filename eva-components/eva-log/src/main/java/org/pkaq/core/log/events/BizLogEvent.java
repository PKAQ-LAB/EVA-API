package org.pkaq.core.log.events;

import org.pkaq.core.log.base.BizLogEntity;

/**
 * 系统日志事件
 *
 * @author PKAQ
 */
public class BizLogEvent extends LogEvent<BizLogEntity> {

    /**
     * 发布业务操作信息。
     * 通过事件载荷将业务日志传递给事务监听器。
     */
    public BizLogEvent(BizLogEntity entity) {
        super(entity);
    }
}