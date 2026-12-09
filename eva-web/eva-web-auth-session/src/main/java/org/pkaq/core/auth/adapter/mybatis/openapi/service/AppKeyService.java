package org.pkaq.core.auth.adapter.mybatis.openapi.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.core.auth.adapter.mybatis.openapi.entity.AppCredentialEntity;
import org.pkaq.core.auth.adapter.mybatis.openapi.mapper.AppCredentialMapper;
import org.pkaq.core.auth.spi.IAppCredentialQuery;
import org.pkaq.core.auth.spi.model.AppCredentialSnapshot;
import org.springframework.stereotype.Service;

/**
 * OpenAPI凭证服务
 *
 * @author PKAQ
 * @date 2026-10-08
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AppKeyService implements IAppCredentialQuery {

    // 开放接口应用凭据数据访问接口
    private final AppCredentialMapper appCredentialMapper;

    /**
     * 获取无持久化依赖的应用认证快照。
     * 按应用键查询配置并转换为认证侧使用的快照。
     */
    @Override
    public AppCredentialSnapshot findCredential(String appKey) {
        AppCredentialEntity entity = getCredential(appKey);

        // 没有匹配的应用记录时不创建凭据快照
        if (entity == null) {
            return null;
        }
        AppCredentialSnapshot snapshot = new AppCredentialSnapshot();
        snapshot.setAppKey(entity.getAppKey());
        snapshot.setAppSecret(entity.getAppSecret());
        snapshot.setAppName(entity.getAppName());
        snapshot.setStatus(entity.getStatus());
        snapshot.setRateLimit(entity.getRateLimit());
        snapshot.setApiPermissions(entity.getApiPermissions());
        snapshot.setExpireTime(entity.getExpireTime());
        snapshot.setIpWhitelist(entity.getIpWhitelist());
        return snapshot;
    }

    /**
     * 获取AppKey凭证
     * 通过应用键定位凭据及其访问限制。
     *
     * @param appKey AppKey
     * @return AppCredential对象, 不存在返回null
     */
    public AppCredentialEntity getCredential(String appKey) {
        log.debug("获取AppKey凭证 - appKey: {}", appKey);

        AppCredentialEntity credential = appCredentialMapper.findByAppKey(appKey);

        // 查到应用凭据后记录加载结果
        if (credential != null) {
            log.debug("数据库加载凭证 - appKey: {}, appName: {}", appKey, credential.getAppName());
        } else {
            log.debug("数据库中未找到AppKey: {}", appKey);
        }

        return credential;
    }

    /**
     * 创建AppKey凭证
     * 将新的调用方及鉴权配置写入凭据表。
     *
     * @param credential AppCredential对象
     * @return 创建后的对象
     */
    public AppCredentialEntity createCredential(AppCredentialEntity credential) {
        log.info("创建AppKey凭证 - 应用: {}, appKey: {}", credential.getAppName(), credential.getAppKey());

        try {
            appCredentialMapper.insert(credential);
            log.info("凭证创建成功 - appKey: {}, id: {}", credential.getAppKey(), credential.getId());
            return credential;
        } catch (Exception e) {
            log.error("创建凭证失败 - 应用: {}", credential.getAppName(), e);
            throw e;
        }
    }

    /**
     * 更新AppKey凭证
     * 按凭据标识保存调整后的认证和授权设置。
     *
     * @param credential AppCredential对象
     * @return 是否更新成功
     */
    public boolean updateCredential(AppCredentialEntity credential) {
        log.info("更新AppKey凭证 - appKey: {}", credential.getAppKey());

        try {
            boolean success = appCredentialMapper.updateById(credential) > 0;

            // 仅在凭据更新成功后记录变更
            if (success) {
                log.info("凭证更新成功 - appKey: {}", credential.getAppKey());
            } else {
                log.warn("凭证更新失败 - appKey: {}", credential.getAppKey());
            }

            return success;
        } catch (Exception e) {
            log.error("更新凭证异常 - appKey: {}", credential.getAppKey(), e);
            throw e;
        }
    }

    /**
     * 检查AppKey是否存在
     * 委托凭据查询判断该标识是否已经注册。
     *
     * @param appKey AppKey
     * @return 是否存在
     */
    public boolean exists(String appKey) {
        return appCredentialMapper.existsByAppKey(appKey);
    }
}
