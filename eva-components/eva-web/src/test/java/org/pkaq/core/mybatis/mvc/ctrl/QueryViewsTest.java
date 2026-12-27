package org.pkaq.core.mybatis.mvc.ctrl;

import com.baomidou.mybatisplus.spring.activerecord.Model;
import org.junit.jupiter.api.Test;
import org.pkaq.core.mvc.vo.PageVo;
import org.pkaq.core.mvc.vo.Vo;
import org.pkaq.core.mybatis.mvc.entity.StdLineEntity;
import org.pkaq.core.mybatis.mvc.entity.StdMultiEntity;
import org.pkaq.core.mybatis.mvc.entity.StdTreeEntity;
import org.pkaq.core.mybatis.mvc.service.StdActiveService;
import org.pkaq.core.mybatis.mvc.service.StdMultiService;
import org.pkaq.core.mybatis.mvc.service.StdTreeService;
import org.pkaq.core.mybatis.util.PageResult;

import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证通用查询入口的默认响应和业务映射边界。
 * 各服务返回实际记录，确保测试能识别控制器透传持久化对象的情况。
 */
@SuppressWarnings({"rawtypes", "unchecked"})
class QueryViewsTest {

    /**
     * 验证单表详情和分页查询。
     * 缺少映射时响应为空，显式映射只转换记录并保留分页信息。
     */
    @Test
    void activeProjectsPage() {
        var active = new StdActiveCtrl<StdActiveService, Model>() {};
        active.service = mock(StdActiveService.class);
        var model = mock(Model.class);
        var source = new PageResult<Model>(2L, 10L);
        source.setTotal(11L);
        source.setRecords(List.of(model));
        when(active.service.getById("7")).thenReturn(model);
        when(active.service.listPage(model, 2, 10)).thenReturn(source);
        assertNull(active.get("7").getData());
        assertNull(active.list(model, 2, 10).getData());

        Vo view = mock(Vo.class);
        var mapped = new StdActiveCtrl<StdActiveService, Model>() {
            /**
             * 提供单表查询的视图映射。
             * 同一记录在详情和分页中按相同范围展示。
             */
            @Override
            protected Function<Model, Vo> queryMapper() {
                return entity -> view;
            }
        };
        mapped.service = active.service;
        assertEquals(view, mapped.get("7").getData());
        assertNull(mapped.get("missing").getData());
        var page = assertInstanceOf(PageVo.class, mapped.list(model, 2, 10).getData());
        assertEquals(2L, page.getCurrent());
        assertEquals(10L, page.getSize());
        assertEquals(11L, page.getTotal());
        assertEquals(List.of(view), page.getRecords());
        assertEquals(List.of(model), source.getRecords());
    }

    /**
     * 验证主从查询的字段边界。
     * 查询整单、主表、明细及列表均需显式映射，主从记录分别返回对应的视图。
     */
    @Test
    void documentMapsLinesApart() {
        var multi = new StdMultiCtrl<StdMultiService, StdMultiEntity>() {};
        multi.service = mock(StdMultiService.class);
        var header = mock(StdMultiEntity.class);
        var line = mock(StdLineEntity.class);
        var page = new PageResult<StdMultiEntity>(1, 10);
        page.setRecords(List.of(header));
        when(multi.service.getById("7")).thenReturn(header);
        when(multi.service.getByEntity(header)).thenReturn(header);
        when(multi.service.getMain("7")).thenReturn(header);
        when(multi.service.getLine("7")).thenReturn(List.of(line));
        when(multi.service.list(header)).thenReturn(List.of(header));
        when(multi.service.listPage(header, 1, 10)).thenReturn(page);
        assertNull(multi.get("7").getData());
        assertNull(multi.get(header).getData());
        assertNull(multi.getMain("7").getData());
        assertNull(multi.getLine("7").getData());
        assertNull(multi.listAll(header).getData());
        assertNull(multi.list(header, 1, 10).getData());

        Vo headerView = mock(Vo.class);
        Vo lineView = mock(Vo.class);
        var mapped = new StdMultiCtrl<StdMultiService, StdMultiEntity>() {
            /**
             * 指定单据查询的视图。
             * 明细仅按主表视图声明的字段展示。
             */
            @Override
            protected Function<StdMultiEntity, Vo> queryMapper() {
                return entity -> headerView;
            }

            /**
             * 指定明细列表的独立视图。
             * 明细行不复用主记录的映射。
             */
            @Override
            protected Function<StdLineEntity, Vo> lineQueryMapper() {
                return entity -> lineView;
            }
        };
        mapped.service = multi.service;
        assertEquals(headerView, mapped.get("7").getData());
        assertEquals(headerView, mapped.get(header).getData());
        assertEquals(headerView, mapped.getMain("7").getData());
        assertEquals(List.of(lineView), mapped.getLine("7").getData());
        assertEquals(List.of(headerView), mapped.listAll(header).getData());
        var result = assertInstanceOf(PageVo.class, mapped.list(header, 1, 10).getData());
        assertEquals(List.of(headerView), result.getRecords());
    }

    /**
     * 验证树节点的视图范围。
     * 树列表和详情不会自动追加实体中的子节点。
     */
    @Test
    void treeUsesExplicitViews() {
        var tree = new StdTreeCtrl<StdTreeService, StdTreeEntity>() {};
        tree.service = mock(StdTreeService.class);
        var node = new StdTreeEntity();
        node.setChildren(List.of(new StdTreeEntity()));
        when(tree.service.get(7L)).thenReturn(node);
        when(tree.service.lisTree(node)).thenReturn(List.of(node));
        assertNull(tree.getOrg(7L).getData());
        assertNull(tree.listOrgByAttr(node).getData());

        Vo view = mock(Vo.class);
        var mapped = new StdTreeCtrl<StdTreeService, StdTreeEntity>() {
            /**
             * 指定树节点的公开视图。
             * 未在视图中声明的子节点不会回传。
             */
            @Override
            protected Function<StdTreeEntity, Vo> queryMapper() {
                return entity -> view;
            }
        };
        mapped.service = tree.service;
        assertEquals(view, mapped.getOrg(7L).getData());
        assertEquals(List.of(view), mapped.listOrgByAttr(node).getData());
    }
}
