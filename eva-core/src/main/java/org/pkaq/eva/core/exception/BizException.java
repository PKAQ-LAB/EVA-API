package org.pkaq.eva.core.exception;

import java.text.MessageFormat;
import lombok.Getter;
import org.pkaq.eva.core.codes.BizCode;

/**
 * 保存业务错误、对外响应数据和服务端原因，供日志和异常处理器分别读取。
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
     * 保留旧版单个业务数据的构造方式。
     * 字符串和视图对象仍作为响应数据，异常对象只记录为原因。
     */
    public BizException(BizCode bizCode, Object data) {
        super(bizCode.getMsg());
        this.bizCode = bizCode;

        // 兼容已编译的旧调用和以 Object 类型传入的异常。
        if (data instanceof Throwable cause) {
            initCause(cause);
        } else {
            this.data = data;
        }
    }

    /**
     * 构造带原因的业务异常。
     * 日志保留完整原因链，消息模板只接收可公开的参数。
     */
    public BizException(BizCode bizCode, Throwable cause, Object... args) {
        this(bizCode, args);
        initCause(cause);
    }

    /**
     * 构造带消息参数的业务异常。
     * 单个参数请使用 withArgs，避免匹配旧版业务数据构造器。
     */
    public BizException(BizCode bizCode, Object... args) {
        Object[] parameters = publicArgs(args);
        super(MessageFormat.format(bizCode.getMsg(), parameters));
        this.args = parameters;
        this.bizCode = bizCode;
    }

    /**
     * 创建带消息参数的异常，供显式 throw 使用。
     * 单个字符串也作为模板参数，不会进入响应数据。
     */
    public static BizException withArgs(BizCode bizCode, Object... args) {
        return new BizException(bizCode, args);
    }

    /**
     * 创建附带业务数据的异常。
     * 数据直接用于客户端交互，调用方应仅传入可公开的内容。
     */
    public static BizException withData(BizCode bizCode, Object data) {
        return new BizException(bizCode, data);
    }

    /**
     * 获取对外消息参数。
     * 返回副本，避免业务层在记录摘要后改写客户端文案。
     */
    public Object[] getArgs() {
        return null == args ? null : args.clone();
    }

    /**
     * 隔离误传入消息参数的异常对象。
     * 保留其他参数的位置，避免将异常详情插入对外文案。
     */
    private static Object[] publicArgs(Object[] args) {
        // 未提供参数时保持原有空值语义。
        if (null == args || 0 == args.length) {
            return args;
        }
        Object[] result = args.clone();

        // 逐个检查占位符，禁止通过异常的字符串表示泄露内部消息。
        for (int i = 0; i < result.length; i++) {
            // 空值不携带异常内容，且不会改变后续参数的索引。
            if (result[i] instanceof Throwable) {
                result[i] = null;
            }
        }
        return result;
    }
}
