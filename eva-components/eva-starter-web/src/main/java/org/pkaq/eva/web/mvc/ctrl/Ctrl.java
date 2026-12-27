package org.pkaq.eva.web.mvc.ctrl;

import lombok.Getter;
import org.pkaq.eva.core.codes.BizCode;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.i18n.I18NHelper;
import org.pkaq.eva.core.mvc.vo.Response;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Controller 基类- 无默认CRUD方法
 *
 * @author S.PKAQ
 */
@Getter
public abstract class Ctrl {
    // 多语言消息解析器
    @Autowired
    private I18NHelper i18NHelper;

    /**
     * 根据编码获取国际化字符串
     * 把消息编码和替换参数交给国际化服务解析。
     *
     * @param code
     * @return
     */
    protected String locale(String code) {
        return this.i18NHelper.getMessage(code);
    }

    /**
     * 操作成功
     * 将成功结果封装成客户端约定的统一响应。
     *
     * @return
     */
    protected <T> Response<T> success() {
        return Response.success(null, CommonCodes.OPERATE_SUCCESS);
    }

//    protected Response exclude(Object data, String... values){
//        Response response = new Response<>();
//        response.exclude(data, values);
//        return response;
//    }


    /**
     * 返回成功结果
     * 将成功结果封装成客户端约定的统一响应。
     *
     * @param data
     * @return
     */
    protected <T> Response<T> success(T data) {
        return Response.success(data, CommonCodes.OPERATE_SUCCESS);
    }

    /**
     * 返回成功结果
     * 将成功结果封装成客户端约定的统一响应。
     *
     * @param data
     * @return
     */
    protected <T> Response<T> success(T data, String msg) {
        return Response.success(data, msg, CommonCodes.OPERATE_SUCCESS.getCode());
    }

    /**
     * 返回成功结果
     * 将成功结果封装成客户端约定的统一响应。
     *
     * @param data
     * @param bizCode
     * @return
     */
    protected <T> Response<T> success(T data, BizCode bizCode) {
        return Response.success(data, bizCode);
    }

    /**
     * 返回失败结果
     * 在统一响应中返回失败状态和业务错误信息。
     *
     * @param msg
     * @return
     */
    protected Response<Object> failure(String msg) {
        return Response.failure(msg);
    }

    /**
     * 返回失败结果
     *
     * @param failCode
     * @return
     */

    /**
     * 构建失败响应。
     * 在统一响应中返回失败状态和业务错误信息。
     */
    protected Response<Object> failure(BizCode failCode) {
        return Response.failure(failCode);
    }

    /**
     * 返回失败结果
     *
     * @param failCode
     * @param args
     * @return
     */

    /**
     * 构建失败响应。
     * 在统一响应中返回失败状态和业务错误信息。
     */
    protected Response<Object> failure(BizCode failCode, Object... args) {
        return Response.failure(failCode, args);
    }

    /**
     * 返回失败结果
     * 在统一响应中返回失败状态和业务错误信息。
     *
     * @param failCode
     * @return
     */
    protected Response<Object> failure(String failCode, String msg) {
        return Response.failure(failCode, msg);
    }

    /**
     * 返回失败结果
     * 在统一响应中返回失败状态和业务错误信息。
     *
     * @return
     */
    protected Response<Object> failure() {
        return Response.failure(CommonCodes.SERVER_ERROR);
    }
}
