package org.pkaq.eva.core.codes;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.pkaq.eva.core.exception.BizAssert;

/**
 * 定义跨模块通用的操作结果和校验错误，成功文案按枚举键区分。
 *
 * @author PKAQ
 */
@Getter
@AllArgsConstructor
public enum CommonCodes implements BizAssert {
    SERVER_ERROR("操作失败，请稍后重试。若问题持续，请联系管理员", "0x00101-00001"),
    SERVER_ERROR_CONVERT("无法处理这条信息，请联系管理员", "0x00101-00002"),
    SERVER_ERROR_ENUM_UNKNOWN_CODE("所选内容无效，请重新选择", "0x00101-00003"),
    SERVER_ERROR_ENUM_NOTINIT("暂时无法加载选项，请联系管理员", "0x00101-00004"),
    SERVER_ERROR_ENUM_404("之前保存的选项已不可用，请联系管理员", "0x00101-00005"),
    SERVER_ERROR_IDGET_LREM("系统设置有误，无法完成操作，请联系管理员", "0x00101-00006"),
    SERVER_ERROR_IDGET_ISC("操作暂时无法完成，请稍后重试", "0x00101-00007"),

    CAN_NOT_FIND_RECORD("无法找到指定记录 [{0}]", "0x00102-00001"),
    CHILD_EXIST("[{0}] 下还有其他记录，无法删除", "0x00102-00002"),
    PARENT_NOT_AVAILABLE("请先启用上级，再启用当前项", "0x00102-00003"),
    NULL_ID("请选择要操作的记录", "0x00102-00004"),
    NULL_PARAM_ID("请选择要操作的记录 [{0}]", "0x00102-00005"),

    // 按操作区分成功码与国际化消息
    OPERATE_SUCCESS("操作成功", "0x00100-00001"),
    SAVE_SUCCESS("保存成功", "0x00100-00002"),
    EDIT_SUCCESS("编辑成功", "0x00100-00003"),
    DELETE_SUCCESS("删除成功", "0x00100-00004"),
    QUERY_SUCCESS("查询成功", "0x00100-00005"),
    NULL_MSG(null, "0x00103-00001"),
    OPERATE_FAILED("操作失败", "0x00103-00002"),

    // 请求参数和协议校验
    PARAM_LOST("提交的信息不完整，请检查后再试", "0x00104-00001"),
    PARAM_ERROR("提交的信息有误，请检查后再试", "0x00104-00002"),
    DUPLICATE_CODE_ERROR("编码重复，请使用其他编码", "0x00104-00003"),
    PARAM_TYPE_ERROR("填写的内容格式不正确，请检查后再试", "0x00104-00004"),
    PARAM_LENGTH("填写的内容长度不符合要求，请检查后再试", "0x00104-00005"),

    REQUEST_METHOD_ERROR("当前操作不受支持，请刷新页面后再试", "0x00105-00001"),
    REQUEST_TOO_MORE("操作过于频繁，请稍后再试", "0x00105-00002"),
    REQUEST_MEDIA_ERROR("无法识别提交的内容，请检查格式后再试", "0x00105-00003"),

    /**
     * 访问权限
     **/
    PERMISSION_DENY("你没有权限执行此操作", "0x00106-00001"),
    BLACK_IP_DENY("IP 地址 [{0}] 已被禁止访问", "0x00106-00002"),
    MID_DENY("无法访问此功能，请联系管理员", "0x00106-00003"),

    // 历史记录校验
    CAN_NOT_INSERT_HISTORY("无法保存变更记录，请联系管理员", "0x00107-00001"),
    HISTORY_LOG_CAN_NOT_NULL("变更记录功能尚未设置，请联系管理员", "0x00107-00002");

    // 默认提示文案
    private final String msg;

    // 对外响应码
    private final String code;

    // 国际化消息编码前缀
    private final String prefix = "common";
}
