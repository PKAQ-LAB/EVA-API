package org.pkaq.core.upload.minio;

import io.minio.MinioClient;
import org.junit.jupiter.api.Test;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertThrows;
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
