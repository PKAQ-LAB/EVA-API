package org.pkaq.core.exception;

import lombok.Getter;
import org.pkaq.core.codes.BizCode;

import java.text.MessageFormat;

/**
 * 关于业务的异常
 *
 * @author PKAQ
 */
@Getter
public class BizException extends RuntimeException {
    // 消息枚举
    private BizCode bizCode;

    // 业务异常补充说明
    private String estr;

    // 业务异常附带的返回数据
    private Object data;

    // 消息格式化参数
    private Object[] args;

    /**
     * 初始化业务异常。
     * 按构造参数初始化业务异常的实例状态。
     */
    public BizException(String msg) {
        super(msg);
    }

    /**
     * 初始化业务异常。
     * 通过构造参数设置estr，供实例后续使用。
     */
    public BizException(String msg, String estr) {
        super(msg);
        this.estr = estr;
    }

    /**
     * 初始化业务异常。
     * 通过构造参数设置bizCode，供实例后续使用。
     */
    public BizException(BizCode bizCode) {
        super(bizCode.getMsg());
        this.bizCode = bizCode;
    }

    /**
     * 初始化业务异常。
     * 通过构造参数设置bizCode、data，供实例后续使用。
     */
    public BizException(BizCode bizCode, Object data) {
        super(bizCode.getMsg());
        this.bizCode = bizCode;
        this.data = data;
    }

    /**
     * 初始化业务异常。
     * 通过构造参数设置args、bizCode，供实例后续使用。
     */
    public BizException(BizCode bizCode, Throwable cause, Object... args) {
        super(MessageFormat.format(bizCode.getMsg(), args), cause);
        this.args = args;
        this.bizCode = bizCode;
    }

    /**
     * 初始化业务异常。
     * 通过构造参数设置args、bizCode，供实例后续使用。
     */
    public BizException(BizCode bizCode, Object... args) {
        super(MessageFormat.format(bizCode.getMsg(), args));
        this.args = args;
        this.bizCode = bizCode;
    }
}
