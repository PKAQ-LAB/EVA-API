package org.pkaq.eva.access.context;

import java.io.Serializable;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;
import org.pkaq.eva.access.constant.AccessConstants;

/**
 * 保存一次业务调用的执行人、租户和授权信息。
 * 认证组件根据已校验的账号状态构建身份，后台任务可直接指定执行人。
 *
 * @author PKAQ
 */
@Data
@Accessors(chain = true)
public class CurrentUser implements Serializable {
    // 用户id
    private long userId;

    // 用户账号
    private String account;

    // 用户手机号
    private String tel;

    // 用户名称
    private String name;

    // 已授予角色的标识字符串
    private String[] roles;

    // 用户拥有的角色
    private Map<Long, GrantedRoles> rolesMap;

    // 用户的租户id
    private long tenantId;

    // 认证服务绑定的部署模式，后台执行人默认仅适用单体范围
    private String applicationMode = AccessConstants.MODE_STANDALONE;

    // 用户的租户code
    private String tenantCode;

    // 当前用户操作的模块id
    private long moduleId;

    // 当前用户操作的模块code
    private String moduleCode;

    // 当前用户部门id
    private long deptId;

    // 当前用户岗位id
    private long postId;

    // 当前用户角色对应的数据权限范围
    private List<DataScope> dataScopes;

    // 角色对应的资源权限，未加载资源授权时可能为空
    private Map<Long, List<Long>> rolePermissonMap;

    // 当前用户的设备类型
    private String device;

    // 当前用户的应用版本
    private String version;

    // 当前用户的平台能力
    private Set<String> capabilities;

    /**
     * 保存已授予用户的角色标识和角色资料。
     */
    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class GrantedRoles {
        // 角色名称
        private String name;

        // 角色编码
        private String code;
    }

    /**
     * 角色数据权限快照。
     * 保存组织范围和岗位准入结果，供业务查询限制可见数据。
     */
    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class DataScope implements Serializable {
        // 角色授予的数据可见范围编码
        private String code;

        // 授权组织 ID 集合
        private List<Long> orgIds;

        // 授权岗位 ID 集合
        private List<Long> postIds;

        // 当前用户是否满足指定岗位准入条件
        private boolean postEligible;

        /**
         * 初始化数据范围。
         * 先记录范围编码与授权组织，岗位准入信息由权限服务补充。
         */
        public DataScope(String code, List<Long> orgIds) {
            this.code = code;
            this.orgIds = orgIds;
        }
    }
}
