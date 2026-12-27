package org.pkaq.eva.core.util.file;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * 在输入流和输出流之间分段复制数据。
 * @author PKAQ
 */
public class IOUtils {
    // 默认每次读取8 KiB 数据
    public static final int DEFAULT_BUFFER_SIZE = 8 * 1024;

    /**
     * 复制流中的内容。
     * 使用固定缓冲区分段读取并写入目标流。
     */
    public static long copy(InputStream in, OutputStream out, int bufferSize) throws IOException {
        // 零长度缓冲区会使读取循环无法推进
        if (bufferSize <= 0) {
            throw new IllegalArgumentException("复制缓冲区大小必须大于零");
        }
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
