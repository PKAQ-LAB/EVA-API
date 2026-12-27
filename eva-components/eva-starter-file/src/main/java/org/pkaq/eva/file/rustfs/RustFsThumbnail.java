package org.pkaq.eva.file.rustfs;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.pkaq.eva.core.exception.BizException;
import org.pkaq.eva.core.util.file.ImageUtils;
import org.pkaq.eva.file.UploadCodes;

/**
 * 为头像转正生成缩略图，限制解码前的输入大小和原始像素数。
 */
final class RustFsThumbnail {
    // 限制仅适用于缩略图处理，不改变普通文件的流式上传上限
    private static final int MAX_BYTES = 10 * 1024 * 1024;

    // 在分配像素缓冲区前拒绝超大图像
    private static final long MAX_PIXELS = 16_000_000L;

    /**
     * 限制工具类实例化。
     * 缩略图不保存请求状态。
     */
    private RustFsThumbnail() {
    }

    /**
     * 读取受限图像并生成 PNG 数据。
     * 先读取图像元信息核对尺寸，再复用通用图片工具缩放。
     */
    static byte[] create(InputStream input, float scale) throws IOException {
        byte[] data = input.readNBytes(MAX_BYTES + 1);

        // 多读一个字节以识别超出处理上限的输入。
        if (data.length > MAX_BYTES) {
            throw new BizException(UploadCodes.FILE_SIZE_EXCEEDS_LIMIT);
        }
        try (var stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
            var readers = ImageIO.getImageReaders(stream);

            // 未识别的图片禁止转正为头像。
            if (!readers.hasNext()) {
                throw new BizException(UploadCodes.FILETYPE_NOT_SUPPORTED);
            }
            var reader = readers.next();
            try {
                reader.setInput(stream);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);

                // 防止小体积压缩图片解码时申请过大的像素缓冲区。
                if (pixels > MAX_PIXELS) {
                    throw new BizException(UploadCodes.FILE_SIZE_EXCEEDS_LIMIT);
                }
            } finally {
                reader.dispose();
            }
        }
        var output = new ByteArrayOutputStream();
        ImageUtils.scale(new ByteArrayInputStream(data), output, scale);
        return output.toByteArray();
    }
}
