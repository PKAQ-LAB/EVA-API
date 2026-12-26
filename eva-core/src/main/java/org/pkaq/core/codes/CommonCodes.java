package org.pkaq.core.codes;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.pkaq.core.exception.BizAssert;

/**
 * 定义跨模块通用的操作结果和校验错误，成功文案按枚举键区分。
 *
 * @author PKAQ
 */
@Getter
@AllArgsConstructor
public enum CommonCodes implements BizAssert {
    SERVER_ERROR("服务器发生错误,请联系管理员", "0x000-00000"),
    SERVER_ERROR_CONVERT("服务器发生错误,请联系管理员", "0x000-00001"),
    SERVER_ERROR_ENUM_UNKNOWN_CODE("服务器发生错误,请联系管理员", "0x000-00003"),
    SERVER_ERROR_ENUM_NOTINIT("服务器发生错误,请联系管理员", "0x000-00004"),
    SERVER_ERROR_ENUM_404("服务器发生错误,请联系管理员", "0x000-00005"),
    SERVER_ERROR_IDGET_LREM("服务器发生错误,请联系管理员", "0x000-00015"),
    SERVER_ERROR_IDGET_ISC("服务器发生错误,请联系管理员", "0x000-00016"),

    CAN_NOT_FIND_RECORD("无法找到指定记录 [{0}]", "0x000-02001"),
    CHILD_EXIST("[{0}] 存在子节点，无法删除", "0x000-02002"),
    PARENT_NOT_AVAILABLE("父节点为禁用状态，无法启用", "0x000-02"),
    NULL_ID("所需记录ID为空值", "0x001"),
    NULL_PARAM_ID("所需记录 [ {0} ] 为空值", "0x002"),

    // 成功码统一，国际化消息按操作类型匹配
    OPERATE_SUCCESS("操作成功", "0000"),
    SAVE_SUCCESS("保存成功", "0000"),
    EDIT_SUCCESS("编辑成功", "0000"),
    DELETE_SUCCESS("删除成功", "0000"),
    QUERY_SUCCESS("查询成功", "0000"),
    NULL_MSG(null, "0100"),
    OPERATE_FAILED("操作失败", "0106"),

    // 请求参数和协议校验
    PARAM_LOST("请求参数丢失", "0x0400-00001"),
    PARAM_ERROR("请求参数错误", "0x0400-00002"),
    DUPLICATE_CODE_ERROR("编码校验失败,存在重复编码", "0x0400-00003"),
    PARAM_TYPE_ERROR("参数类型错误 ", "4008"),
    PARAM_LENGTH("参数长度错误", "4009"),

    REQUEST_METHOD_ERROR("服务器不支持当前请求的方法", "4011"),
    REQUEST_TOO_MORE("当前请求过于频繁，请稍后再试", "4012"),
    REQUEST_MEDIA_ERROR("服务器不支持当前请求的类型", "4015"),

    /**
     * 权限相关 420x
     **/
    PERMISSION_DENY("请求资源所需的权限不足", "4200"),
    BLACK_IP_DENY("当前请求ip[{0}]在黑名单中，拒绝访问", "4201"),
    MID_DENY("模块信息校验不通过，拒绝访问", "4202"),

    // 历史记录校验
    CAN_NOT_INSERT_HISTORY("无法插入历史快照，[{0}]没有使用@TableName/@HistoryLog指定表名", "4319"),
    HISTORY_LOG_CAN_NOT_NULL("历史快照类不能为空", "4320");

    // 默认提示文案
    private final String msg;

    // 对外响应码
    private final String code;

    // 国际化消息编码前缀
    private final String prefix = "common";
}
