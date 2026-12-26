package org.pkaq.core.advice;

import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.pkaq.core.codes.BizCode;
import org.pkaq.core.codes.CommonCodes;
import org.pkaq.core.i18n.I18NHelper;
import org.pkaq.core.mvc.ctrl.Ctrl;
import org.pkaq.core.mvc.vo.Response;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import java.text.MessageFormat;
import java.util.Objects;

/**
 * 统一处理返回值
 *
 * @author PKAQ
 */
@RestControllerAdvice
@RequiredArgsConstructor
public class CommonResponseAdvice implements ResponseBodyAdvice {
    // 多语言消息解析器
    private final I18NHelper i18NHelper;

    // 当前服务版本号
    @Value("${project.version}")
    private String version;

    /**
     * 判断是否要执行 beforeBodyWrite 方法，true为执行，false不执行，有注解标记的时候处理返回值
     * 这里整合swagger出现了问题，swagger相关的不拦截
     */
    @Override
    public boolean supports(MethodParameter returnType, Class converterType) {
        return !returnType.getDeclaringClass().getName().contains("OpenApi") &&
                !returnType.getDeclaringClass().getName().contains("Swagger") &&
                !returnType.getDeclaringClass().getName().contains("swagger");
    }

    /**
     * 前置正文写入。
     * 在消息转换器写出正文前处理响应内容。
     */
    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
                                  Class selectedConverterType, ServerHttpRequest request, ServerHttpResponse response) {
        response.getHeaders().set("version", StringUtils.isNotBlank(version) ? version : "unknown");

        var res = new Response<>();

        // 返回的是BizCode类型
        if (body instanceof BizCode biz) {
            res.setCode(biz.getCode());

            var msg = i18NHelper.getMsg(biz);
            res.setMessage(msg);
            return res;
        }

        // 自定义response返回类型
        if (body instanceof Response) {
            res = (Response) body;

            var mtype = res.getMtype();

            String code = StringUtils.defaultIfBlank(res.getCode(), "");
            String message = StringUtils.defaultIfBlank(res.getMessage(), "");

            String key;

            // 通用成功码共享同一数值，须使用枚举键区分不同操作的文案
            if (mtype instanceof BizCode biz) {
                code = biz.getCode();
                message = biz.getMsg();
                key = CommonCodes.OPERATE_SUCCESS.getCode().equals(code) ? biz.getKey() : code;
            }
            // 去掉资源键外围的大括号
            else if (message.startsWith("{") && message.endsWith("}")) {
                // 花括号包裹的
                code = message.substring(1, message.length() - 1);
                message = code;
                key = code;
            }

            // 保护显式文案，防止通用码覆盖具体操作或无独立错误码的失败提示
            else if (CommonCodes.OPERATE_SUCCESS.getCode().equals(code)) {
                key = res.isSuccess() && message.isEmpty() ? CommonCodes.OPERATE_SUCCESS.getKey() : null;
            } else {
                key = code;
            }

            // 消息源负责翻译和默认模板的参数替换，避免对已替换的值重复格式化
            if (key != null) {
                message = i18NHelper.getMessage(key, res.getArgs(), message);
            } else if (res.getArgs() != null && res.getArgs().length > 0) {
                message = MessageFormat.format(message, res.getArgs());
            }

            res.setCode(code);
            res.setMessage(message);

        } else {
            // 只处理继承Ctrl类的响应，第三方接口不需要处理
            if (!Objects.equals(Ctrl.class, returnType.getMethod().getDeclaringClass().getSuperclass())) {
                return body;
            }

            var msg = i18NHelper.getMsg(CommonCodes.OPERATE_SUCCESS);
            res.setCode(CommonCodes.OPERATE_SUCCESS.getCode());
            res.setMessage(msg);
            res.setData(body);
        }

        // 统一成功响应码，保留失败时的业务码
        if (res.isSuccess()) {
            res.setCode(CommonCodes.OPERATE_SUCCESS.getCode());
        }

        return res;
    }
}
