package org.pkaq.eva.sys.post.convert;

import java.util.List;
import org.mapstruct.Mapper;
import org.pkaq.eva.core.mvc.convert.MapConvertConfig;
import org.pkaq.eva.sys.post.bo.PostAoeBo;
import org.pkaq.eva.sys.post.entity.PostEntity;
import org.pkaq.eva.sys.post.vo.PostDetailVo;
import org.pkaq.eva.sys.post.vo.PostListVo;

/**
 * 在岗位资料与接口展示对象之间转换。
 * @author PKAQ
 */
@Mapper(config = MapConvertConfig.class)
public interface PostConvert {
    /**
     * 转换岗位维护参数。
     * 提取名称、上级和顺序等信息用于新增或编辑。
     */
    PostEntity aoeBoToEntity(PostAoeBo bo);

    /**
     * 输出岗位详情。
     * 整理节点资料及上级关系，供详情查看与编辑回填。
     */
    PostDetailVo entityToDetailVo(PostEntity entity);

    /**
     * 输出岗位树节点。
     * 保留标识、层级和叶子状态，供树形列表展开。
     */
    List<PostListVo> entityToListVo(List<PostEntity> entities);
}
