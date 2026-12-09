package org.pkaq.core.util;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Arrays;

/**
 * 将异常调用栈转换为诊断日志所需的文本。
 */
public final class ExceptionUtils {

    /**
     * 限制异常工具类的实例化。
     * 调用方直接使用静态方法格式化异常堆栈。
     */
    private ExceptionUtils() {
    }

    /**
     * 将异常堆栈转换为字符串
     * 将异常及其原因整理为便于日志检索的堆栈文本。
     */
    public static String stackTraceToString(Throwable e) {
        // 没有异常时不输出堆栈
        if (e == null) {
            return "";
        }
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        e.printStackTrace(pw);
        return sw.toString();
    }

    /**
     * 将异常堆栈转换为字符串，只包含指定包名前缀的堆栈
     * 将异常及其原因整理为便于日志检索的堆栈文本。
     *
     * @param e             异常对象
     * @param packagePrefix 需要保留的包名前缀（如 "com.myapp"）
     * @return 过滤后的堆栈字符串
     */
    public static String stackTraceToString(Throwable e, String packagePrefix) {
        // 空异常不产生原因链
        if (e == null) {
            return "";
        }

        StringBuilder sb = new StringBuilder();
        sb.append(e.toString()).append("\n");

        Arrays.stream(e.getStackTrace())
                .filter(ste -> ste.getClassName().startsWith(packagePrefix))
                .forEach(ste -> sb.append("\tat ").append(ste).append("\n"));

        // 递归输出 cause
        Throwable cause = e.getCause();

        // 仅展开非自身的异常原因，防止递归回到原异常
        if (cause != null && cause != e) {
            sb.append("Caused by: ").append(stackTraceToString(cause, packagePrefix));
        }

        return sb.toString();
    }
}
