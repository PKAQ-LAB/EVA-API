package org.pkaq.core.util;


import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * 在输入流和输出流之间分段复制数据。
 * @author PKAQ
 */
public class IOUtils {
    public static final int DEFAULT_BUFFER_SIZE = 2 << 12;

    /**
     * 复制流中的内容。
     * 使用固定缓冲区分段读取并写入目标流。
     */
    public static long copy(InputStream in, OutputStream out, int bufferSize) throws IOException {
        byte[] buffer = new byte[bufferSize];
        long total = 0;
        int read;

        // 按缓冲区分段复制，直到输入流结束
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
            total += read;
        }
        return total;
    }
}
