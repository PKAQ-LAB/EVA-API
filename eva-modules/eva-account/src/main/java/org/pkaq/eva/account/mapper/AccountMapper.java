package org.pkaq.eva.account.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.pkaq.eva.account.entity.AccountEntity;
import org.pkaq.eva.core.annotation.Ignore;

/**
 * 账号存储操作。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
@Mapper
public interface AccountMapper extends BaseMapper<AccountEntity> {
    /**
     * 唯一性覆盖当前租户全部有效账号，不受管理端数据可见范围缩小。
     * 统计仍有效的同名账号，用于检查重复注册。
     */
    @Ignore
    @Select("SELECT COUNT(*) FROM SYS_ACCOUNT WHERE ACCOUNT = #{account} AND COALESCE(DELETED, 0) = 0")
    Long countActiveAccount(@Param("account") String account);
}
