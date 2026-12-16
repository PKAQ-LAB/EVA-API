package org.pkaq.core.threaduser;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 用于trheadlocal存储用户信息的实体类
 *
 * @author PKAQ
 */
@Data
@Accessors(chain = true)
public class ThreadUser implements Serializable {
    // 用户id
    private long userId;
    // 用户账号
    private String account;
    // 用户手机号
    private String tel;
    // 用户名称
    private String name;
    // 用户名称
    private String[] roles;
    // 用户拥有的角色
    private Map<Long, GrantedRoles> rolesMap;
    // 用户的租户id
    private long tenantId;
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
    // 当前用户所有角色与其对应的path权限 当前路径是无需资源鉴权的路径||没打开资源鉴权时，该map为null（资源鉴权时才会设置角色和其权限）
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
         * 通过构造参数设置code、orgIds，供实例后续使用。
         */
        public DataScope(String code, List<Long> orgIds) {
            this.code = code;
            this.orgIds = orgIds;
        }
    }
}

