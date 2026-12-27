package org.pkaq.eva.mybatis.mvc.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import java.util.List;
import java.util.Set;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.exception.BizException;
import org.pkaq.eva.mybatis.mvc.entity.StdLineEntity;
import org.pkaq.eva.mybatis.mvc.entity.StdMultiEntity;
import org.pkaq.eva.mybatis.mvc.entity.StdTreeEntity;
import org.pkaq.eva.mybatis.mvc.mapper.StdTreeMapper;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 验证通用服务的主键处理、明细关联和编码判重。
 * 使用真实的 MyBatis-Plus 条件构造器检查交给映射器的查询。
 */
class StdCrudServiceTest {

    /**
     * 校验通用删除的有效目标。
     * 空目标触发参数错误，非空集合只发送一次批量删除。
     */
    @Test
    void deleteRequiresIds() {
        var service = new StdService<IHeaderMapper, Header>() {};
        service.mapper = mock(IHeaderMapper.class);

        assertThat(assertThrows(BizException.class, () -> service.delete(null)).getBizCode())
                .isEqualTo(CommonCodes.PARAM_ERROR);
        assertThat(assertThrows(BizException.class, () -> service.delete(Set.of())).getBizCode())
                .isEqualTo(CommonCodes.PARAM_ERROR);
        verifyNoInteractions(service.mapper);

        Set<Long> ids = Set.of(7L, 8L);
        service.delete(ids);
        verify(service.mapper).deleteByIds(ids);
    }

    /**
     * 验证主记录不存在的查询结果。
     * 未命中时返回空值且无需查询明细表。
     */
    @Test
    void missingHeaderSkipsLines() {
        var service = documentService();
        assertThat(service.getByEntity(new Header())).isNull();
        verifyNoInteractions(service.lineMapper);
    }

    /**
     * 验证新增单据的编号分配。
     * 未传主键或传零时，主记录与明细使用同一个新编号。
     */
    @ParameterizedTest
    @NullSource
    @ValueSource(longs = 0L)
    void insertLinksLines(Long id) {
        var service = documentService();
        Header header = new Header();
        Line line = new Line();
        header.setId(id);
        header.setLines(List.of(line));
        when(service.mapper.insert(header)).thenReturn(1);
        when(service.lineMapper.insert(line)).thenReturn(1);

        service.merge(header);

        verify(service.mapper).insert(header);
        verify(service.lineMapper).insert(line);
        assertThat(header.getId()).isPositive();
        assertThat(line.getMainId()).isEqualTo(header.getId());
    }

    /**
     * 验证已有单据的空明细处理。
     * 编辑时沿用原主键和只更新主记录的约定。
     */
    @Test
    void editPreservesLines() {
        var service = documentService();
        Header header = new Header();
        header.setId(7L);
        header.setLines(List.of());
        when(service.mapper.updateById(header)).thenReturn(1);

        service.merge(header);

        verify(service.mapper).updateById(header);
        verifyNoInteractions(service.lineMapper);
    }

    /**
     * 核对主记录更新冲突。
     * 更新零行时抛出业务异常，不能清空或替换原有明细。
     */
    @Test
    void staleHeaderPreservesLines() {
        var service = documentService();
        Header header = new Header();
        header.setId(7L);
        header.setLines(List.of(new Line()));
        assertThat(assertThrows(BizException.class, () -> service.merge(header)).getBizCode())
                .isEqualTo(CommonCodes.OPERATE_FAILED);
        verifyNoInteractions(service.lineMapper);
    }

    /**
     * 核对明细写入失败。
     * 主表写入后明细行未写入时触发事务回滚。
     */
    @Test
    void missingLineWriteFailsMerge() {
        var service = documentService();
        Header header = new Header();
        header.setLines(List.of(new Line()));
        when(service.mapper.insert(header)).thenReturn(1);
        assertThat(assertThrows(BizException.class, () -> service.merge(header)).getBizCode())
                .isEqualTo(CommonCodes.OPERATE_FAILED);
    }

    /**
     * 核对实际业务明细类型的条件解析。
     * 显式渲染 SQL，避免模拟映射器跳过字段映射导致查询故障漏检。
     */
    @Test
    @SuppressWarnings("unchecked")
    void resolvesConcreteLine() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "line"), Line.class);
        var service = documentService();
        service.getLine("18");
        ArgumentCaptor<LambdaQueryWrapper<Line>> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(service.lineMapper).selectList(captor.capture());
        LambdaQueryWrapper<Line> query = captor.getValue();
        assertThat(query.getEntityClass()).isEqualTo(Line.class);
        assertThat(query.getSqlSegment()).containsIgnoringCase("main_id");
        assertThat(query.getParamNameValuePairs().values()).containsExactly(18L);
    }

    /**
     * 验证树节点编码判重。
     * 新增时精确匹配编码，编辑时排除自身，不附加名称等无关条件。
     */
    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0L, 7L})
    void treeCodeIsExact(Long id) {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "tree"), Node.class);
        var service = new StdTreeService<INodeMapper, Node>() {};
        service.mapper = mock(INodeMapper.class);
        Node node = new Node();
        node.setId(id);
        node.setCode("ABC");
        node.setName("不参与判重");

        service.count(node);

        ArgumentCaptor<LambdaQueryWrapper<Node>> criteria = ArgumentCaptor.captor();
        verify(service.mapper).selectCount(criteria.capture());
        var query = criteria.getValue();
        assertThat(query.getSqlSegment()).contains("code =").doesNotContain("LIKE", "name");
        assertThat(query.getEntity()).isNull();

        // 新增没有需要排除的节点。
        if (null == id || 0L == id) {
            assertThat(query.getParamNameValuePairs().values()).containsExactly("ABC");
        } else {
            assertThat(query.getSqlSegment()).contains("id <>");
            assertThat(query.getParamNameValuePairs().values()).containsExactlyInAnyOrder("ABC", id);
        }
    }

    /**
     * 构建主从单据测试服务。
     * 分别记录主表和明细表访问，避免依赖宿主数据库。
     */
    private StdMultiService<IHeaderMapper, ILineMapper, Header, Line> documentService() {
        var service = new StdMultiService<IHeaderMapper, ILineMapper, Header, Line>() {};
        service.mapper = mock(IHeaderMapper.class);
        service.lineMapper = mock(ILineMapper.class);
        return service;
    }

    /**
     * 测试单据主记录。
     */
    private static final class Header extends StdMultiEntity<Line> {}

    /**
     * 测试单据明细。
     */
    private static final class Line extends StdLineEntity {}

    /**
     * 测试树节点。
     */
    private static final class Node extends StdTreeEntity {}

    /**
     * 单据主记录映射。
     */
    private interface IHeaderMapper extends BaseMapper<Header> {}

    /**
     * 单据明细映射。
     */
    private interface ILineMapper extends BaseMapper<Line> {}

    /**
     * 树节点映射。
     */
    private interface INodeMapper extends StdTreeMapper<Node> {}
}
