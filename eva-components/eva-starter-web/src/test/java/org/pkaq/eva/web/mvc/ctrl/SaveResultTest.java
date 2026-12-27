package org.pkaq.eva.web.mvc.ctrl;

import com.baomidou.mybatisplus.spring.activerecord.Model;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.mvc.bo.SingleArray;
import org.pkaq.eva.core.mvc.vo.Vo;
import org.pkaq.eva.mybatis.mvc.entity.StdMultiEntity;
import org.pkaq.eva.mybatis.mvc.service.StdActiveService;
import org.pkaq.eva.mybatis.mvc.service.StdMultiService;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * 验证两种通用控制器不会默认返回持久化实体。
 */
@SuppressWarnings({"rawtypes", "unchecked"})
class SaveResultTest {
    /**
     * 核对默认保存和删除响应。
     * 业务写入仍然执行，响应不携带实体或未授权的分页数据。
     */
    @Test
    void hidesEntitiesByDefault() {
        var active = new StdActiveCtrl<StdActiveService, Model>() { };
        active.service = mock(StdActiveService.class);
        var multi = new StdMultiCtrl<StdMultiService, StdMultiEntity>() { };
        multi.service = mock(StdMultiService.class);
        var model = mock(Model.class);
        var entity = mock(StdMultiEntity.class);
        var saved = active.save(model);
        assertEquals(CommonCodes.SAVE_SUCCESS, saved.getMtype());
        assertNull(saved.getData());
        assertNull(multi.save(entity).getData());
        verify(active.service).merge(model);
        verify(multi.service).merge(entity);
        var ids = new SingleArray<Long>();
        ids.setParam(Set.of(7L));
        var deleted = active.del(ids);
        assertEquals(CommonCodes.DELETE_SUCCESS, deleted.getMtype());
        assertNull(deleted.getData());
        assertNull(multi.del(ids).getData());
    }

    /**
     * 核对显式转换的返回结果。
     * 两个控制器均支持由业务模块选择可返回的字段。
     */
    @Test
    void returnsOnlyExplicitViews() {
        Vo view = mock(Vo.class);
        var active = new StdActiveCtrl<StdActiveService, Model>() {
            /**
             * 提供单表保存结果。
             * 通过视图限制可见字段。
             */
            @Override
            protected Vo toSaveVo(Model entity) {
                return view;
            }
        };
        active.service = mock(StdActiveService.class);
        var multi = new StdMultiCtrl<StdMultiService, StdMultiEntity>() {
            /**
             * 提供主从表保存结果。
             * 通过视图限制可见字段。
             */
            @Override
            protected Vo toSaveVo(StdMultiEntity entity) {
                return view;
            }
        };
        multi.service = mock(StdMultiService.class);
        assertEquals(view, active.save(mock(Model.class)).getData());
        assertEquals(view, multi.save(mock(StdMultiEntity.class)).getData());
    }
}
