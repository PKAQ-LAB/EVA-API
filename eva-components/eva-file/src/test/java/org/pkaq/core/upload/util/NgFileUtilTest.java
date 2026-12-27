package org.pkaq.core.upload.util;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.pkaq.core.exception.BizException;
import org.pkaq.core.upload.UploadProperties;
import org.pkaq.core.upload.ctrl.FileUploadCtrl;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证本地上传、转正、下载以及头像替换与事务结果的一致性。
 */
class NgFileUtilTest {
    // 用例独享目录
    @TempDir
    Path root;

    // 临时上传区
    private Path temporary;

    // 转正文件区
    private Path stored;

    // 使用真实目录的存储实现
    private NgFileUtil provider;

    /**
     * 隔离文件目录和缓存。
     * 仅允许测试图片和文本后缀，不访问宿主文件存储。
     */
    @BeforeEach
    void prepare() throws IOException {
        temporary = Files.createDirectory(root.resolve("temporary"));
        stored = Files.createDirectory(root.resolve("stored"));
        var upload = new UploadProperties();
        upload.setTempPath(temporary.toString());
        upload.setStoragePath(stored.toString());
        upload.setAllowSuffixName("png, txt");
        provider = new NgFileUtil(new ConcurrentMapCacheManager(), upload);
    }

    /**
     * 验证控制器上传结果可直接用于正式存储和下载。
     * 比较原始字节和返回标识，覆盖无事务下的立即删除。
     */
    @Test
    void roundTrip() throws Exception {
        byte[] content = {1, 2, 3};
        var input = new MockMultipartFile("file", "data.TXT", "text/plain", content);
        var response = new FileUploadCtrl(provider).upload(input, "../unused");
        String name = (String) ((Map<?, ?>) response.getData()).get("pname");
        assertThat(name).endsWith(".txt");
        assertThat(provider.storage(name)).containsExactly(name);
        assertThat(temporary.resolve(name)).doesNotExist();
        var output = new ByteArrayOutputStream();
        provider.downLoad(name, output);
        assertThat(output.toByteArray()).containsExactly(content);
        provider.delFromStorage(name);
        assertThat(stored.resolve(name)).doesNotExist();
        assertThatThrownBy(() -> provider.downLoad(name, output)).isInstanceOf(BizException.class);
    }

    /**
     * 验证文件名和类型边界。
     * 完整后缀以外的输入、含路径的文件和目录均不得用于文件操作。
     */
    @Test
    void rejectsInvalidNames() throws IOException {
        var input = new MockMultipartFile("file", "bad.ng", "image/png", new byte[]{1});
        assertThatThrownBy(() -> provider.upload(input, "")).isInstanceOf(BizException.class);
        Path outside = Files.writeString(root.resolve("other.txt"), "outside");
        assertThatThrownBy(() -> provider.downLoad("../other.txt", new ByteArrayOutputStream()))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> provider.delFromStorage("..\\other.txt")).isInstanceOf(BizException.class);
        assertThatThrownBy(() -> provider.storage(outside.toString())).isInstanceOf(BizException.class);
        Files.createDirectory(stored.resolve("folder.txt"));
        assertThatThrownBy(() -> provider.delFromStorage("folder.txt")).isInstanceOf(BizException.class);
        assertThat(outside).hasContent("outside");
    }

    /**
     * 验证转正失败时不会丢失临时文件或覆盖正式文件。
     * 缺图、格式错误和重名失败均保留原始输入，清理中间结果。
     */
    @Test
    void rejectsPartialPromotion() throws IOException {
        Path source = Files.writeString(temporary.resolve("sample.png"), "not-an-image");
        assertThatThrownBy(() -> provider.storageWithThumbnail(0.5F, "missing.png")).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> provider.storage("sample.png", "missing.png")).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> provider.storageWithThumbnail(0.5F, "sample.png")).isInstanceOf(BizException.class);
        assertThat(source).hasContent("not-an-image");
        assertThat(stored.resolve("thumbnail_sample.png")).doesNotExist();
        Path original = Files.writeString(stored.resolve("sample.png"), "original");
        assertThatThrownBy(() -> provider.storage("sample.png")).isInstanceOf(IOException.class);
        assertThat(original).hasContent("original");
    }

    /**
     * 验证头像替换的回滚与提交。
     * 第一次回滚后旧图仍可用且新图回到临时区，再次提交后才移除旧图。
     */
    @Test
    void replaceAvatar() throws IOException {
        Path old = Files.writeString(stored.resolve("old.png"), "old");
        Path oldThumbnail = Files.writeString(stored.resolve("thumbnail_old.png"), "old-thumb");
        Path source = temporary.resolve("new.png");
        ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", source.toFile());
        replace(false);
        assertThat(old).exists();
        assertThat(oldThumbnail).exists();
        assertThat(source).exists();
        assertThat(stored.resolve("new.png")).doesNotExist();
        assertThat(stored.resolve("thumbnail_new.png")).doesNotExist();
        replace(true);
        assertThat(old).doesNotExist();
        assertThat(oldThumbnail).doesNotExist();
        assertThat(source).doesNotExist();
        assertThat(stored.resolve("new.png")).exists();
        assertThat(ImageIO.read(stored.resolve("thumbnail_new.png").toFile()).getWidth()).isEqualTo(2);
    }

    /**
     * 模拟账号保存事务的文件操作。
     * 事务结束前原图仍应完整，按指定结果触发 Spring 同步回调。
     */
    private void replace(boolean commit) throws IOException {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            provider.delFromStorage("old.png");
            provider.storageWithThumbnail(0.5F, "new.png");
            assertThat(stored.resolve("old.png")).exists();
            var callbacks = TransactionSynchronizationManager.getSynchronizations();

            // 仅成功提交才允许触发原头像删除。
            if (commit) {
                callbacks.forEach(TransactionSynchronization::afterCommit);
            }
            int status = commit ? TransactionSynchronization.STATUS_COMMITTED
                    : TransactionSynchronization.STATUS_ROLLED_BACK;
            callbacks.forEach(callback -> callback.afterCompletion(status));
        } finally {
            TransactionSynchronizationManager.clear();
        }
    }
}
