package org.pkaq.eva.core.mvc.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.Accessors;
import org.pkaq.eva.core.codes.BizCode;
import org.pkaq.eva.core.codes.CommonCodes;

/**
 * 统一响应对象
 *
 * @param <T> 响应数据类型
 * @author PKAQ
 */
@Data
@ToString(onlyExplicitlyIncluded = true)
@Accessors(chain = true)
@NoArgsConstructor
public class Response<T> {

    // 业务处理是否成功
    @ToString.Include
    private boolean success = true;
    // 默认成功状态码
    @ToString.Include
    private String code = CommonCodes.OPERATE_SUCCESS.getCode();

    // 返回给调用方的业务提示
    private String message;
    // 业务代码
    @JsonIgnore
    private Object mtype;
    // 格式化参数
    @JsonIgnore
    private Object[] args;
    // 响应数据
    private T data;

    /**
     * 静态方法：创建成功的响应对象
     * 将成功结果封装成客户端约定的统一响应。
     *
     * @param <T> 响应数据类型
     * @return 成功的响应对象
     */
    public static <T> Response<T> success() {
        return new Response<T>().setSuccess(true).setMtype(CommonCodes.OPERATE_SUCCESS);
    }

    /**
     * 静态方法：创建成功的响应对象并设置数据
     * 将成功结果封装成客户端约定的统一响应。
     *
     * @param data 响应数据
     * @param <T>  响应数据类型
     * @return 成功的响应对象
     */
    public static <T> Response<T> success(T data) {
        return new Response<T>().setSuccess(true).setData(data);
    }

    /**
     * 静态方法：创建成功的响应对象并设置消息和参数
     * 将成功结果封装成客户端约定的统一响应。
     *
     * @param msg  消息
     * @param args 格式化参数
     * @param <T>  响应数据类型
     * @return 成功的响应对象
     */
    public static <T> Response<T> success(String msg, Object... args) {
        return new Response<T>().setSuccess(true).setMessage(msg).setArgs(args);
    }

    /**
     * 静态方法：创建成功的响应对象并设置数据与业务代码
     * 将成功结果封装成客户端约定的统一响应。
     *
     * @param data    响应数据
     * @param bizCode 业务代码
     * @param <T>     响应数据类型
     * @return 成功的响应对象
     */
    public static <T> Response<T> success(T data, BizCode bizCode) {
        return new Response<T>().setSuccess(true).setData(data)
                .setCode(bizCode.getCode()).setMtype(bizCode);
    }

    /**
     * 静态方法：创建成功的响应对象并设置数据、消息和状态码
     * 将成功结果封装成客户端约定的统一响应。
     *
     * @param data 响应数据
     * @param msg  消息
     * @param code 状态码
     * @param <T>  响应数据类型
     * @return 成功的响应对象
     */
    public static <T> Response<T> success(T data, String msg, String code) {
        return new Response<T>().setSuccess(true).setData(data).setMessage(msg).setCode(code);
    }

    /**
     * 静态方法：创建成功的响应对象并设置数据、业务代码和参数
     * 将成功结果封装成客户端约定的统一响应。
     *
     * @param data    响应数据
     * @param bizCode 业务代码
     * @param args    格式化参数
     * @param <T>     响应数据类型
     * @return 成功的响应对象
     */
    public static <T> Response<T> success(T data, BizCode bizCode, Object... args) {
        return new Response<T>().setSuccess(true).setData(data)
                .setCode(bizCode.getCode()).setMtype(bizCode).setArgs(args);
    }

    /**
     * 静态方法：创建失败的响应对象并设置状态码和消息
     * 在统一响应中返回失败状态和业务错误信息。
     *
     * @param code    状态码
     * @param message 消息
     * @param <T>     响应数据类型
     * @return 失败的响应对象
     */
    public static <T> Response<T> failure(String code, String message) {
        return new Response<T>().setSuccess(false).setCode(code).setMessage(message);
    }

    /**
     * 静态方法：创建失败的响应对象并设置消息
     * 在统一响应中返回失败状态和业务错误信息。
     *
     * @param message 消息
     * @param <T>     响应数据类型
     * @return 失败的响应对象
     */
    public static <T> Response<T> failure(String message) {
        return new Response<T>().setSuccess(false).setCode(CommonCodes.OPERATE_FAILED.getCode()).setMessage(message);
    }

    /**
     * 静态方法：创建失败的响应对象并设置业务代码
     * 在统一响应中返回失败状态和业务错误信息。
     *
     * @param bizCode 业务代码
     * @param <T>     响应数据类型
     * @return 失败的响应对象
     */
    public static <T> Response<T> failure(BizCode bizCode) {
        return new Response<T>().setSuccess(false).setCode(bizCode.getCode()).setMessage(bizCode.getMsg()).setMtype(bizCode);
    }

    /**
     * 静态方法：创建失败的响应对象并设置业务代码和数据
     * 在统一响应中返回失败状态和业务错误信息。
     *
     * @param bizCode 业务代码
     * @param data    响应数据
     * @param <T>     响应数据类型
     * @return 失败的响应对象
     */
    public static <T> Response<T> failure(BizCode bizCode, T data) {
        return new Response<T>().setSuccess(false).setCode(bizCode.getCode()).setMessage(bizCode.getMsg()).setMtype(bizCode).setData(data);
    }

    /**
     * 静态方法：创建失败的响应对象并设置业务代码、数据和参数
     * 在统一响应中返回失败状态和业务错误信息。
     *
     * @param bizCode 业务代码
     * @param data    响应数据
     * @param args    格式化参数
     * @param <T>     响应数据类型
     * @return 失败的响应对象
     */
    public static <T> Response<T> failure(BizCode bizCode, T data, Object... args) {
        return new Response<T>().setSuccess(false).setCode(bizCode.getCode()).setMessage(bizCode.getMsg()).setMtype(bizCode).setData(data).setArgs(args);
    }

    /**
     * 静态方法：创建失败的响应对象并设置状态码、消息、数据和参数
     * 在统一响应中返回失败状态和业务错误信息。
     *
     * @param code    状态码
     * @param message 消息
     * @param data    响应数据
     * @param args    格式化参数
     * @param <T>     响应数据类型
     * @return 失败的响应对象
     */
    public static <T> Response<T> failure(String code, String message, T data, Object... args) {
        return new Response<T>().setSuccess(false).setCode(code).setMessage(message).setData(data).setArgs(args);
    }

    /**
     * 静态方法：创建失败的响应对象并设置状态码、消息和数据
     * 在统一响应中返回失败状态和业务错误信息。
     *
     * @param code    状态码
     * @param message 消息
     * @param data    响应数据
     * @param <T>     响应数据类型
     * @return 失败的响应对象
     */
    public static <T> Response<T> failure(String code, String message, T data) {
        return new Response<T>().setSuccess(false).setCode(code).setMessage(message).setData(data);
    }
}