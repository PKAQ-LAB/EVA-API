package org.pkaq.core.upload.minio;

import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import org.junit.jupiter.api.Test;
import org.pkaq.core.exception.BizException;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 验证 MinIO 文件探测和本地缩略图使用边界。
 */
class MinIOFileUtilTest {
    /**
     * 验证已识别类型也不能误报上传成功。
     * 旧实现没有临时对象写入契约，不能返回空标识或创建无效桶。
     */
    @Test
    void rejectsIncompleteUpload() throws IOException {
        var client = mock(MinioClient.class);
        var file = mock(MultipartFile.class);
        when(file.getInputStream()).thenReturn(new ByteArrayInputStream(new byte[]{(byte) 137, 80, 78, 71}));
        assertThrows(UnsupportedOperationException.class, () -> new MinIOFileUtil(client).upload(file, ""));
        verifyNoInteractions(client);
    }

    /**
     * 验证对象访问失败能传回调用方。
     * 模拟上传失败和无效桶，避免保存或下载被错误判定为完成。
     */
    @Test
    void propagatesFailures() throws Exception {
        var client = mock(MinioClient.class);
        var provider = new MinIOFileUtil(client);
        when(client.putObject(any(PutObjectArgs.class))).thenThrow(new IllegalStateException());
        var data = new ByteArrayInputStream(new byte[]{1});
        assertThrows(BizException.class, () -> provider.uploadObject(data, "test-bucket", "input.png"));
        verify(client).putObject(any(PutObjectArgs.class));
        assertThrows(BizException.class, () -> provider.downLoad("?", OutputStream.nullOutputStream()));
        assertThrows(BizException.class, () -> provider.storage("?"));
    }

    /**
     * 验证未知类型不发起存储操作。
     * 结束探测时必须关闭输入流，禁止按空类型创建存储桶。
     */
    @Test
    void closesUnknownInput() throws IOException {
        var client = mock(MinioClient.class);
        var file = mock(MultipartFile.class);
        var input = spy(new ByteArrayInputStream(new byte[]{1, 2}));
        when(file.getInputStream()).thenReturn(input);
        assertThrows(IOException.class, () -> new MinIOFileUtil(client).upload(file, "test"));
        verify(input).close();
        verifyNoInteractions(client);
    }

    /**
     * 验证本地缩略图入口被拒绝。
     * 两个文件重载均不能直接交给对象存储实现。
     */
    @Test
    void rejectsLocalThumbnailOperations() {
        MinIOFileUtil fileUtil = new MinIOFileUtil(mock(MinioClient.class));
        File source = new File("source.png");
        File destination = new File("thumbnail.png");
        assertThrows(UnsupportedOperationException.class, () -> fileUtil.thumbnail(source, 0.5F));
        assertThrows(UnsupportedOperationException.class, () -> fileUtil.thumbnail(source, destination, 0.5F));
    }
}
