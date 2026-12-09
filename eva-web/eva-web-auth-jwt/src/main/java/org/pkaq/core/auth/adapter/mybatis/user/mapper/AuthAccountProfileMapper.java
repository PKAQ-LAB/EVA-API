package org.pkaq.core.auth.adapter.mybatis.user.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.pkaq.core.auth.spi.model.AccountProfileSnapshot;

/**
 * 可选管理资料只读查询，与账号凭据查询隔离。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
@Mapper
public interface AuthAccountProfileMapper {
    /**
     * 获取有效账号对应的可选管理资料。
     * 按账号标识取得可见的姓名、组织等资料，供构建登录身份。
     * @param accountId 账号编号
     * @param schema 可信路由绑定的库名，防止租户缺表时读取核心库同编号的档案
     * @return 可选资料
     */
    @Select("""
            <script>
            SELECT profile.ACCOUNT_ID, profile.CODE, profile.NAME, profile.DEPT_ID
            FROM SYS_ACCOUNT_PROFILE profile
            JOIN SYS_ACCOUNT account ON account.ID = profile.ACCOUNT_ID
            WHERE profile.ACCOUNT_ID = #{accountId} AND COALESCE(account.DELETED, 0) = 0
            <if test="schema != null">
                AND pg_catalog.current_schema() = #{schema}
                AND pg_catalog.to_regclass('sys_account') =
                    pg_catalog.to_regclass(pg_catalog.quote_ident(#{schema}) || '.sys_account')
                AND pg_catalog.to_regclass('sys_account_profile') =
                    pg_catalog.to_regclass(pg_catalog.quote_ident(#{schema}) || '.sys_account_profile')
            </if>
            </script>
            """)
    AccountProfileSnapshot findProfile(@Param("accountId") Long accountId, @Param("schema") String schema);
}
