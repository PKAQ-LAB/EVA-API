package org.pkaq.core.auth.adapter.mybatis.role.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.Alias;
import org.pkaq.core.constant.AccessConstants;
import org.pkaq.core.mybatis.mvc.entity.StdEntity;

import java.util.Locale;

/**
 * 认证角色实体
 *
 * @author PKAQ
 */
@Data
@Alias("authRole")
@TableName("SYS_ROLE")
@EqualsAndHashCode(callSuper = true)
public class AuthRoleEntity extends StdEntity {

    // 编码
    private String code = "";

    // 名称
    private String name = "";

    // 数据权限范围
    private String dataScope;

    // 逗号分隔的指定组织 ID
    private String dataOrgIds;

    // 规范十进制岗位ID集合
    private String dataPostIds;


    /**
     * 规范认证角色编码。
     * 补齐缺失的权限前缀，再将编码转成大写供权限匹配。
     */
    public String getCode() {
        String authority = code.startsWith(AccessConstants.AUTH_PREFIX) ? code : AccessConstants.AUTH_PREFIX + code;
        return authority.toUpperCase(Locale.ROOT);
    }

    /**
     * 校验管理员角色的原始编码。
     * 普通角色允许补前缀和转换大小写，保留编码只接受初始化时写入的精确值。
     */
    public boolean hasValidCode() {
        // 缺失编码无法形成可靠的角色授权
        if (null == code || code.isBlank()) {
            return false;
        }
        return switch (getCode()) {
            case AccessConstants.ADMIN_ROLE_NAME -> AccessConstants.ADMIN_ROLE_NAME.equals(code);
            case AccessConstants.TENANT_ADMIN_ROLE_NAME -> "TENANT_ADMIN".equals(code);
            default -> true;
        };
    }
}
