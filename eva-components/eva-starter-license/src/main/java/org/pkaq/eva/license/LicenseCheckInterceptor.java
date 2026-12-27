package org.pkaq.eva.license;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.pkaq.eva.core.i18n.I18NHelper;
import org.pkaq.eva.core.mvc.vo.Response;
import org.pkaq.eva.core.util.json.JsonUtil;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.AsyncHandlerInterceptor;
import org.springframework.web.servlet.support.RequestContextUtils;

/**
 * license 验证拦截器
 *
 * @author PKAQ
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "eva.license", name = "enable", havingValue = "true")
public class LicenseCheckInterceptor implements AsyncHandlerInterceptor {

    // 许可证验证器
    private final LicenseVerify licenseVerify;

    /**
     * 检查请求所需的许可证。
     * 在业务处理前验证当前许可证是否满足访问条件。
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {

        //校验证书是否有效
        boolean verifyResult = licenseVerify.vertify();

        // 许可证核验通过才允许继续处理请求
        if (verifyResult) {
            return true;
        } else {
            response.setCharacterEncoding(StandardCharsets.UTF_8);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setStatus(HttpServletResponse.SC_OK);

            var code = LicenseCodes.LICENSE_LICENSEHASEXPIRED;
            var body = Response.failure(code);
            var context = RequestContextUtils.findWebApplicationContext(request);

            // 拦截器直接写响应，按当前请求的语言解析许可提示。
            if (context != null) {
                body.setMessage(I18NHelper.resolve(context, code, RequestContextUtils.getLocale(request)));
            }
            try (PrintWriter printWriter = response.getWriter()) {
                printWriter.write(Objects.requireNonNull(JsonUtil.toJson(body)));
                printWriter.flush();
            }
            return false;
        }
    }

}
