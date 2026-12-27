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
    SERVER_ERROR("服务暂时无法处理请求，请稍后重试。如问题持续，请联系管理员", "0x00101-00001"),
    SERVER_ERROR_CONVERT("数据转换失败，请联系管理员", "0x00101-00002"),
    SERVER_ERROR_ENUM_UNKNOWN_CODE("无法识别选项编码，请检查所选值", "0x00101-00003"),
    SERVER_ERROR_ENUM_NOTINIT("选项配置尚未初始化，请联系管理员", "0x00101-00004"),
    SERVER_ERROR_ENUM_404("已保存的选项值与当前配置不匹配，请联系管理员", "0x00101-00005"),
    SERVER_ERROR_IDGET_LREM("生成编号失败，节点 ID 超出有效范围，请联系管理员", "0x00101-00006"),
    SERVER_ERROR_IDGET_ISC("服务器时间回拨，暂时无法生成编号，请联系管理员", "0x00101-00007"),

    CAN_NOT_FIND_RECORD("无法找到指定记录 [{0}]", "0x00102-00001"),
    CHILD_EXIST("[{0}] 存在子节点，无法删除", "0x00102-00002"),
    PARENT_NOT_AVAILABLE("父节点为禁用状态，无法启用", "0x00102-00003"),
    NULL_ID("请提供记录 ID", "0x00102-00004"),
    NULL_PARAM_ID("请提供记录 [{0}] 的 ID", "0x00102-00005"),

    // 按操作区分成功码与国际化消息
    OPERATE_SUCCESS("操作成功", "0x00100-00001"),
    SAVE_SUCCESS("保存成功", "0x00100-00002"),
    EDIT_SUCCESS("编辑成功", "0x00100-00003"),
    DELETE_SUCCESS("删除成功", "0x00100-00004"),
    QUERY_SUCCESS("查询成功", "0x00100-00005"),
    NULL_MSG(null, "0x00103-00001"),
    OPERATE_FAILED("操作失败", "0x00103-00002"),

    // 请求参数和协议校验
    PARAM_LOST("缺少必要的请求参数", "0x00104-00001"),
    PARAM_ERROR("请求参数错误", "0x00104-00002"),
    DUPLICATE_CODE_ERROR("编码重复，请使用其他编码", "0x00104-00003"),
    PARAM_TYPE_ERROR("参数类型错误", "0x00104-00004"),
    PARAM_LENGTH("参数长度错误", "0x00104-00005"),

    REQUEST_METHOD_ERROR("当前接口不支持该请求方法", "0x00105-00001"),
    REQUEST_TOO_MORE("请求过于频繁，请稍后再试", "0x00105-00002"),
    REQUEST_MEDIA_ERROR("当前接口不支持该请求内容类型", "0x00105-00003"),

    /**
     * 访问权限
     **/
    PERMISSION_DENY("请求资源所需的权限不足", "0x00106-00001"),
    BLACK_IP_DENY("IP 地址 [{0}] 已被禁止访问", "0x00106-00002"),
    MID_DENY("模块信息校验不通过，拒绝访问", "0x00106-00003"),

    // 历史记录校验
    CAN_NOT_INSERT_HISTORY("无法插入历史快照，[{0}]没有使用@TableName/@HistoryLog指定表名", "0x00107-00001"),
    HISTORY_LOG_CAN_NOT_NULL("历史快照类不能为空", "0x00107-00002");

    // 默认提示文案
    private final String msg;

    // 对外响应码
    private final String code;

    // 国际化消息编码前缀
    private final String prefix = "common";
}
