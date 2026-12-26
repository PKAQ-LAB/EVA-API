package org.pkaq.core.account.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import lombok.RequiredArgsConstructor;
import org.pkaq.core.account.AccountCreationCommand;
import org.pkaq.core.account.AccountCreationException;
import org.pkaq.core.account.IAccountCreation;
import org.pkaq.core.account.entity.AccountEntity;
import org.pkaq.core.account.mapper.AccountMapper;
import org.pkaq.core.enums.FrozenEnumm;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;

/**
 * 统一账号校验、密码哈希和创建，不写管理档案或授权关系。
 *
 * @author PKAQ
 * @date 2026-10-08
 */
@Service
@RequiredArgsConstructor
public class AccountCreationService implements IAccountCreation {
    // 沿用登录校验使用的 BCrypt 格式，直接保存无算法前缀的摘要。
    private static final BCryptPasswordEncoder PASSWORD_ENCODER = new BCryptPasswordEncoder();

    private static final Set<String> ILLEGAL_ACCOUNTS =
            Set.of("null", "undefined", "true", "false", "admin", "root", "");

    // 账号数据访问接口
    private final AccountMapper accountMapper;

    /**
     * 沿用管理端账号保留字校验。
     * 检查账号是否满足创建要求，失败时阻止继续创建。
     */
    @Override
    public void validateAccount(String account) {
        // 阻止空账号和保留账号进入创建流程
        if (account == null || ILLEGAL_ACCOUNTS.contains(account.trim().toLowerCase(Locale.ROOT))) {
            throw new AccountCreationException(AccountCreationException.Reason.INVALID_ACCOUNT);
        }
    }

    /**
     * 创建登录账号。
     * 检查账号、密码和重复记录，插入成功后返回账号标识。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(AccountCreationCommand command) {
        // 没有创建指令时拒绝写入
        if (command == null) {
            throw new AccountCreationException(AccountCreationException.Reason.INVALID_ACCOUNT);
        }
        validateAccount(command.getAccount());

        // 缺少有效密码时不能创建登录凭据
        if (command.getPassword() == null || command.getPassword().isBlank()) {
            throw new AccountCreationException(AccountCreationException.Reason.MISSING_PASSWORD);
        }
        IAccountCreation.validatePasswordLength(command.getPassword());
        Long existing = accountMapper.countActiveAccount(command.getAccount());

        // 已有有效同名账号时阻止重复创建
        if (existing != null && existing > 0L) {
            throw new AccountCreationException(AccountCreationException.Reason.DUPLICATE_ACCOUNT);
        }
        AccountEntity entity = new AccountEntity();
        entity.setId(command.getId() == null || command.getId() == 0L ? IdWorker.getId() : command.getId());
        entity.setAccount(command.getAccount());
        entity.setPassword(PASSWORD_ENCODER.encode(command.getPassword()));
        entity.setAvatar(command.getAvatar());
        entity.setNickName(command.getNickName());
        entity.setTel(command.getTel());
        entity.setEmail(command.getEmail());
        entity.setLastIp(command.getLastIp());
        entity.setLastLogin(command.getLastLogin());
        entity.setFrozen(command.getFrozen() == null ? FrozenEnumm.UN_FROZEN : command.getFrozen());
        entity.setRemark(command.getRemark());
        entity.setSort(command.getSort());
        entity.setRevision(0);
        entity.setPermVer(0L);
        try {
            // 只有实际写入一条账号记录才返回主键，避免拦截或存储失败造成虚假创建成功。
            if (1 != accountMapper.insert(entity)) {
                throw new IllegalStateException("账号创建失败");
            }
        } catch (DuplicateKeyException exception) {
            // 数据库唯一索引兜住并发创建，不向调用者暴露 SQL 和明文凭据。
            throw new AccountCreationException(AccountCreationException.Reason.DUPLICATE_ACCOUNT);
        }
        return entity.getId();
    }
}
