package org.pkaq.eva.sys.dict.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.pkaq.eva.core.mvc.bo.SingleArray;
import org.pkaq.eva.sys.dict.bo.DictAoeBo;
import org.pkaq.eva.sys.dict.vo.DictViewVo;

/**
 * 定义字典主项、明细及缓存读取的业务边界。
 * @author PKAQ
 */
public interface IDictService {

    /**
     * 初始化字典映射。
     * 从有效数据来源加载业务所需的字典条目。
     */
    void init();

    /**
     * 收集可见字典。
     * 按字典来源遍历主项并组织有序的编码映射。
     */
    Map<String, LinkedHashMap<String, String>> selectDict();

    /**
     * 提供客户端字典全集。
     * 汇集当前用户可读的系统和业务字典供本地展示。
     */
    Map<String, LinkedHashMap<String, String>> fetchDicts();

    /**
     * 读取一个字典的值域。
     * 按类型定位可见来源并返回编码到名称的对应关系。
     */
    Map<String, String> queryDict(String type);

    /**
     * 获取字典维护详情。
     * 根据指定条件读取主项及明细，附带只读状态。
     */
    DictViewVo getDict(DictAoeBo bo);

    /**
     * 获取字典管理列表。
     * 按当前用户可见范围返回已分类的主字典。
     */
    List<DictViewVo> listDict();

    /**
     * 校验字典选项。
     * 确认非空选项值属于指定类型的有效编码集合。
     */
    boolean validateItem(String type, String value);

    /**
     * 删除业务字典。
     * 先校验维护资格与只读保护，再处理主项和关联明细。
     */
    void delDict(Long id);

    /**
     * 保存业务字典。
     * 检查资源权限、分类和编码冲突，再按差异写入明细。
     */
    void edit(DictAoeBo dictAoeBo);

    /**
     * 检查字典编码占用。
     * 按来源和当前主项标识识别其他字典的同名编码。
     */
    boolean checkUnique(DictAoeBo bo);

    /**
     * 初始化字典映射。
     * 从有效数据来源加载业务所需的字典条目。
     */
    void init(Map<String, LinkedHashMap<String, String>> dictMap);

    /**
     * 刷新字典缓存。
     * 从数据库重新装载当前有效的字典映射。
     */
    void reload();

    /**
     * 刷新字典缓存。
     * 从数据库重新装载当前有效的字典映射。
     */
    void reload(Map<String, LinkedHashMap<String, String>> dictMap);

    /**
     * 调整字典锁定状态。
     * 校验维护权限并排除禁止更改的字典。
     */
    void switchFrozen(SingleArray<Long> ids);
}
