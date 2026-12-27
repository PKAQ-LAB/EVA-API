package org.pkaq.sys;


import lombok.Getter;
import org.pkaq.core.exception.BizAssert;

/**
 * @author PKAQ
 */

/**
 * 系统错误码。
 */
@Getter
public enum SysCodes implements BizAssert {
    /**
     * 用户相关 0x000-01
     **/
    ACCOUNT_ALREADY_EXIST("用户账号已存在", "0x00300-00001"),
    BAD_ORG_PASSWORD("密码为空或不正确，请检查后重试", "0x00300-00002"),
    CANNOT_FIND_USER("权限不足或无法查询到该用户", "0x00300-00003"),
    CHECKFIELD_ALREADY_EXIST("请填写用户账号或用户编码", "0x00304-00001"),
    CODE_ALREADY_EXIST("用户编码已存在", "0x00304-00002"),
    ACCOUNT_OR_CODE_ALREADY_EXIST("用户账号或编码已存在", "0x00300-00004"),
    USER_ACCOUNT_LIMIT("暂时无法新增用户，请联系管理员核对租户的用户配额", "0x00300-00005"),
    USER_ACCOUNT_ILLEGAL("非法的用户名", "0x00300-00006"),
    READ_ONLY_RECORD("系统内置数据不可编辑", "0x00304-00003"),

    /**
     * 租户相关 0100x-02
     **/
    TENANT_CODE_ALREADY_EXIST("租户编码已被占用，请更换编码", "0x00301-00001"),
    TENANT_CODE_INVALID("租户编码须以小写字母开头，包含1至6位小写字母、数字或下划线", "0x00301-00002"),
    TENANT_CODE_IMMUTABLE("租户编码创建后不可更改", "0x00301-00003"),
    TENANT_SCHEMA_OCCUPIED("目标租户 Schema 已存在或归属不明，禁止复用", "0x00301-00004"),
    TENANT_NAME_ALREADY_EXIST("租户名称已存在", "0x00301-00005"),
    TENANT_CODE_OR_NAME_ALREADY_EXIST("租户编码或名称已存在", "0x00301-00006"),
    /**
     * 租户相关 0100x-03
     **/
    MODULE_RESOURCE_USED("模块下存在已经被引用的资源，无法删除", "0x00302-00001"),
    /**
     *
     */
    DICT_CODE_EXISTS("字典或字典项编码重复，请使用其他编码", "0x00303-00001"),
    DICT_SNAPSHOT_INVALID("字典快照来源或结构不可用", "0x00303-00002"),
    FILE_TYPE_ERROR("文件上传格式有误，请选择支持的格式", "0x00304-00004"),
    MISS_CODE_OR_NAME("请填写编码或名称", "0x00304-00005"),
    DUPLICATE_CODE_OR_NAME("同一上级下已存在相同的岗位编码或名称", "0x00304-00006"),
    DELETE_LIMIT("超过最大限制,最多仅允许同时删除100条记录", "0x00304-00007"),
    RECORD_NOT_FOUND("记录未找到或已删除", "0x00304-00008"),
    UNABLE_TO_DELETE("该部门下已存在多个用户，无法删除", "0x00304-00009"),
    DELETE_EXISTENCE_CHILD_NODE("删除记录中存在子节点,请检查数据", "0x00304-00010"),
    EMAIL_ALREADY_EXIST("邮箱已存在", "0x00300-00007"),
    TEL_ALREADY_EXIST("手机号已存在", "0x00300-00008"),
    JOB_NUMBER_ALREADY_EXIST("工号已存在", "0x00300-00009"),
    WARE_FILE_NOT_TYPE("文件类型不存在", "0x00304-00011"),
    WARE_IMPORT_DOWNLOAD_ERROR("导出数据有误", "0x00304-00012"),
    WARE_IMPORT_IS_EMPTY_ERROR("导入数据为空", "0x00304-00013"),
    USER_IMPORT_DUPLICATE_CODE_OR_NAME("[{0}] 用户账号、工号或手机号已存在", "0x00305-00001"),
    USER_IMPORT_CODE_OR_NAME_NOT_EMITY("[{0}] 请填写用户账号、工号和手机号", "0x00305-00002"),
    USER_IMPORT_NAME_NOT_EMITY("[{0}] 请填写用户姓名", "0x00305-00003"),
    USER_IMPORT_ACCOUNT_NOT_EMITY("[{0}] 请填写用户账号", "0x00305-00004"),
    USER_IMPORT_JOB_NUMBER_NOT_EMITY("[{0}] 请填写工号", "0x00305-00005"),
    USER_IMPORT_POST_NOT_EMITY("[{0}] 请填写岗位编码", "0x00305-00006"),
    USER_IMPORT_DEPT_NOT_EMITY("[{0}] 请填写部门编码", "0x00305-00007"),
    USER_IMPORT_TEL_NOT_EMITY("[{0}] 请填写手机号", "0x00305-00008"),

    USER_IMPORT_POST_NOT_FIND("[{0}] 用户的岗位编码不存在，请核对岗位信息", "0x00305-00009"),
    USER_IMPORT_DEPT_NOT_FIND("[{0}] 用户的部门编码不存在，请核对部门信息", "0x00305-00010"),

    POST_IMPORT_TITLE_NOT_FIND("[{0}] 找不到对应的岗位名称", "0x00306-00001"),
    POST_IMPORT_CODE_NOT_FIND("[{0}] 岗位编码不存在", "0x00306-00002"),
    POST_IMPORT_LEVE_NOT_FIND("[{0}] 找不到对应的岗位职级", "0x00306-00003"),
    POST_IMPORT_DUPLICATE_CODE("[{0}] 岗位编码已存在", "0x00306-00004"),

    DEPT_IMPORT_TITLE_NOT_FIND("[{0}] 找不到对应的部门名称", "0x00307-00001"),
    DEPT_IMPORT_CODE_NOT_FIND("[{0}] 部门编码不存在", "0x00307-00002"),

    DEPT_IMPORT_DUPLICATE_CODE("[{0}] 部门编码已存在", "0x00307-00003"),
    MODULE_RESOURCE_COED_EXIST("资源编码已存在", "0x00302-00002"),
    TENANT_COED_NAME_EXIST("请使用其他租户编码或名称", "0x00301-00007"),

    PATH_ALREADY_EXIST("模块路径已经存在", "0x00302-00003"),

    CODE_EXIST("编码 [{0}] 已存在", "0x00304-00014"),
    ROLE_CODE_EXIST("权限编码已经存在", "0x00308-00001"),
    RESOURCE_USED("资源已经被引用，无法删除", "0x00302-00004"),

    ORG_CODE_EXIST("同一上级下已存在相同的组织编码或名称", "0x00309-00001"),

    ORG_TYPE_INVALID("不能在 [{0}] 下添加 [{1}]", "0x00309-00002"),
    DICT_CODE_EXIST("字典编码已存在", "0x00303-00003"),
    ORG_TYPE_NO_EXIST("所属组织类型[{0}]没有定义，请稍后再试", "0x00309-00003"),
    NO_CHANGE_ORG("不能修改所属组织", "0x00309-00004");

    // 业务提示消息模板
    private final String msg;

    // 业务响应码
    private final String code;

    // 国际化消息编码前缀
    private final String prefix = "sys";

    /**
     * 保存业务错误的对外定义。
     * 将提示文本与稳定错误码配对，供异常处理和国际化使用。
     */
    SysCodes(String msg, String code) {
        this.msg = msg;
        this.code = code;
    }
}
