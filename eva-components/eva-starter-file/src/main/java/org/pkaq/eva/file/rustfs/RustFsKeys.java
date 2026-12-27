package org.pkaq.eva.file.rustfs;

import java.util.regex.Pattern;
import org.pkaq.eva.access.constant.AccessConstants;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.tenant.TenantContext;
import org.pkaq.eva.core.exception.BizException;
import org.pkaq.eva.file.UploadCodes;

/**
 * 依据可信的执行人生成 RustFS 对象键，隔离租户和上传人的临时文件。
 */
record RustFsKeys(long tenantId, long userId) {
    // 仅接受上传服务签发的随机文件名，不接受目录、桶名或外部链接
    private static final Pattern NAME = Pattern.compile("[0-9a-f]{32}\\.[a-z0-9]{1,16}");

    /**
     * 读取当前执行人的存储范围。
     * 匿名、无效身份和跨租户切换均不能借用其他租户的文件空间。
     */
    static RustFsKeys current() {
        CurrentUser actor = UserContext.currentOrNull();
        Long bound = TenantContext.tenantId();

        // 上传控制器可能未进入数据库路由，此时使用认证完成后绑定的身份。
        if (null == actor || actor.getUserId() <= 0 || actor.getTenantId() < 0
                || (AccessConstants.MODE_SAAS.equalsIgnoreCase(actor.getApplicationMode()) && 0 == actor.getTenantId())
                || (null != bound && bound.longValue() != actor.getTenantId())
                || (null == bound && null != TenantContext.schemaName())) {
            throw new BizException("当前身份不能访问文件存储");
        }
        return new RustFsKeys(actor.getTenantId(), actor.getUserId());
    }

    /**
     * 校验外部传入的文件标识。
     * 先过滤可能改变对象前缀的输入，再由服务端构造完整键。
     */
    static void validate(String name) {
        // 目录分隔符、编码路径和非本服务生成的名称均无效。
        if (null == name || !NAME.matcher(name).matches()) {
            throw new BizException(UploadCodes.FILENAME_ERROR);
        }
    }

    /**
     * 获取本人的临时文件键。
     * 相同租户中的其他用户不能将本人的临时对象转正。
     */
    String temporary(String name) {
        validate(name);
        return "temp/" + tenantId + "/" + userId + "/" + name;
    }

    /**
     * 获取当前租户的正式文件键。
     * 正式文件可由同租户内经业务授权的执行人访问。
     */
    String stored(String name) {
        validate(name);
        return "storage/" + tenantId + "/" + name;
    }

    /**
     * 获取正式文件对应的缩略图键。
     * 沿用头像业务的缩略图命名并固定在原租户目录下。
     */
    String thumbnail(String name) {
        validate(name);
        return "storage/" + tenantId + "/thumbnail_" + name;
    }
}
