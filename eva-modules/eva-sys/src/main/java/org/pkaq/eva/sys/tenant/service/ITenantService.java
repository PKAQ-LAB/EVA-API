package org.pkaq.eva.sys.tenant.service;

import java.util.Set;
import org.pkaq.eva.core.mvc.bo.SingleArray;
import org.pkaq.eva.core.mvc.vo.PageVo;
import org.pkaq.eva.sys.tenant.bo.TenantAoeBo;
import org.pkaq.eva.sys.tenant.bo.TenantCheckBo;
import org.pkaq.eva.sys.tenant.bo.TenantQueryBo;
import org.pkaq.eva.sys.tenant.vo.TenantDetailVo;
import org.pkaq.eva.sys.tenant.vo.TenantListVo;

/**
 * 定义租户创建、资料维护和授权管理的业务接口。
 * @author PKAQ
 */
public interface ITenantService {

    /**
     * 批量切换冻结状态
     * 内部按当前 frozen 翻转：FROZEN ↔ UN_FROZEN，READ_ONLY 保护跳过；
     * 翻转为 FROZEN 时同步冻结该租户下所有用户并踢下线
     */
    void switchFrozen(SingleArray<Long> ids);

    /**
     * 批量删除租户：同步软删该租户下所有用户并踢下线
     * 核实只读限制并同步处理私有账号和已有登录。
     */
    void delete(Set<Long> ids);

    /**
     * 新增 / 编辑租户。新增时一并创建管理员账号，user.id = tenant.adminId
     * 校验授权期限和账号限额，维护租户资料及资源授权。
     */
    void edit(TenantAoeBo editBo);

    /**
     * 获取详情（含管理员账号信息）
     * 按编号返回租户配置及已分配的授权来源。
     */
    TenantDetailVo get(Long id);

    /**
     * 分页查询
     * 应用平台筛选条件并转换为管理列表。
     */
    PageVo<TenantListVo> listPage(TenantQueryBo queryBo);

    /**
     * 校验 code / name 唯一性
     * 排除当前记录后检查编码等租户标识是否已被占用。
     */
    boolean checkUnique(TenantCheckBo checkBo);
}
