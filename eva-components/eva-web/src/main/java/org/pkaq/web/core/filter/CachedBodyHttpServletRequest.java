package org.pkaq.web.core.filter;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StreamUtils;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * 可重复读取的 HttpServletRequest
 *
 * @author PKAQ
 * @date 2026-03-17
 */
@Slf4j
public class CachedBodyHttpServletRequest extends HttpServletRequestWrapper {

    // 缓存的 Body 数据
    private final byte[] cachedBody;

    /**
     * 构造函数：立即读取并缓存 Body
     * 读取并保留请求字节，供后续多次访问。
     *
     * @param request 原始请求
     * @throws IOException 读取失败
     */
    public CachedBodyHttpServletRequest(HttpServletRequest request) throws IOException {
        super(request);
        this.cachedBody = StreamUtils.copyToByteArray(request.getInputStream());

        log.trace("缓存请求体 - 长度: {}, 方法: {}, 路径: {}",
                cachedBody.length,
                request.getMethod(),
                request.getRequestURI());
    }

    /**
     * 获取缓存的 Body（字节数组）
     * 直接使用首次读取的请求内容。
     *
     * @return Body 字节数组
     */
    public byte[] getCachedBody() {
        return cachedBody;
    }

    /**
     * 获取缓存的 Body（字符串）
     * 根据字符编码将缓存字节解码成文本。
     *
     * @return Body 字符串
     */
    public String getCachedBodyAsString() {
        return new String(cachedBody, StandardCharsets.UTF_8);
    }

    /**
     * 重建请求输入流。
     * 每次基于缓存内容创建独立的可读流。
     */
    @Override
    public ServletInputStream getInputStream() {
        return new CachedBodyServletInputStream(this.cachedBody);
    }

    /**
     * 重建请求文本读取器。
     * 按请求编码包装新的输入流。
     */
    @Override
    public BufferedReader getReader() {
        ByteArrayInputStream byteArrayInputStream = new ByteArrayInputStream(this.cachedBody);
        return new BufferedReader(new InputStreamReader(byteArrayInputStream, StandardCharsets.UTF_8));
    }

    /**
     * 自定义 ServletInputStream
     */
    private static class CachedBodyServletInputStream extends ServletInputStream {

        // 缓存请求体的字节输入流
        private final ByteArrayInputStream buffer;

        /**
         * 初始化缓存输入流。
         * 使用已保存的字节作为本次读取来源。
         */
        private CachedBodyServletInputStream(byte[] cachedBody) {
            this.buffer = new ByteArrayInputStream(cachedBody);
        }

        /**
         * 判断正文是否已读完。
         * 检查缓存流中剩余可读字节。
         */
        @Override
        public boolean isFinished() {
            return buffer.available() == 0;
        }

        /**
         * 判断缓存流能否读取。
         * 内存中的请求体无需等待网络输入。
         */
        @Override
        public boolean isReady() {
            return true;
        }

        /**
         * 接收异步读取监听设置。
         * 按缓存输入流支持的方式处理读取通知。
         */
        @Override
        public void setReadListener(ReadListener listener) {
            throw new UnsupportedOperationException("ReadListener not supported");
        }

        /**
         * 读取请求体字节。
         * 从当前缓存流位置取出正文数据。
         */
        @Override
        public int read() {
            return buffer.read();
        }
    }
}
