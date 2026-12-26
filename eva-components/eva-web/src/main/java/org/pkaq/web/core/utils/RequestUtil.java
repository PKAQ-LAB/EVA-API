package org.pkaq.web.core.utils;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.core.constant.WebConstants;
import org.pkaq.core.constant.CommonConstant;
import org.pkaq.core.util.StrUtils;


/**
 * 请求处理工具类
 */
@Slf4j
public class RequestUtil {

    /**
     * 获取请求设备类型
     * 提取约定的设备请求头并处理缺失值。
     *
     * @param request
     * @return
     */
    public static String getDeivce(HttpServletRequest request) {
        String device = request.getHeader(WebConstants.DEVICE);

        return StrUtils.isBlank(device) ? CommonConstant.UNKNOWN : device;
    }

    /**
     * 获取请求版本号
     * 提取版本请求头并统一缺省值。
     *
     * @param request
     * @return
     */
    public static String getVersion(HttpServletRequest request) {
        String version = request.getHeader(WebConstants.VERSION);

        return StrUtils.isBlank(version) ? CommonConstant.UNKNOWN : version;
    }

    /**
     * 根据给定的字符串格式化返回设备类型和版本号
     * 按指定格式组合设备类型与应用版本。
     *
     * @param request
     * @param format
     * @return
     */
    public static String formatDeivceAndVersion(HttpServletRequest request, String format) {
        return String.format(format, getDeivce(request), getVersion(request));
    }

    /**
     * 获取请求模块id
     * 从模块标识请求头提取编号。
     *
     * @param request
     * @return
     */
    public static long getModuleId(HttpServletRequest request) {
        String moduleId = request.getHeader(WebConstants.MODULE_ID);
        return StrUtils.isBlank(moduleId) ? 0 : Long.parseLong(moduleId);
    }

    /**
     * 获取请求模块code
     * 从模块编码请求头识别业务入口。
     *
     * @param request
     * @return
     */
    public static String getModuleCode(HttpServletRequest request) {
        String mcdoe = request.getHeader(WebConstants.MODULE_CODE);
        return StrUtils.isBlank(mcdoe) ? "" : mcdoe;
    }
}
