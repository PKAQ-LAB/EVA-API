package org.pkaq.eva.file.rustfs;

import io.minio.CopyObjectArgs;
import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.errors.MinioException;
import java.io.IOException;
import java.io.OutputStream;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.pkaq.eva.access.context.CurrentUser;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.access.tenant.TenantContext;
import org.pkaq.eva.core.exception.BizException;
import org.pkaq.eva.file.UploadProperties;
import org.pkaq.eva.file.ctrl.FileUploadCtrl;
import org.pkaq.eva.web.upload.provider.FileProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 验证 RustFS 的装配、上传身份隔离、失败语义与事务清理时机。
 */
class RustFsFileProviderTest {
    /**
     * 仅绑定测试所需的上传配置，不启动数据库和缓存。
     */
    @EnableConfigurationProperties(UploadProperties.class)
    static class Settings {
    }

    // 文件服务返回的合法文件标识
    private static final String NAME = "0123456789abcdef0123456789abcdef.png";

    // 测试桶客户端
    private final MinioClient client = mock(MinioClient.class);

    // 受限的测试文件提供者
    private final FileProvider provider = new RustFsFileProvider(client, "eva-test", "png, jpg");

    // 模拟同一租户内的上传人
    private final CurrentUser actor = new CurrentUser().setUserId(7).setTenantId(3);

    /**
     * 核对显式启用和缺少配置时的行为。
     * 使用独立的客户端凭据创建 Bean，未启用时不额外暴露文件接口。
     */
    @Test
    void selectsRustFsOnlyWhenRequested() {
        var runner = new ApplicationContextRunner()
                .withUserConfiguration(Settings.class, RustFsConfiguration.class, FileUploadCtrl.class)
                .withPropertyValues("eva.upload.allow-suffix-name=png,jpg", "eva.upload.rustfs.bucket=eva-test",
                        "eva.upload.rustfs.endpoint=http://127.0.0.1:9000", "eva.upload.rustfs.access-key=test-upload");
        runner.withPropertyValues("eva.file.type=minio").run(context -> {
            assertThat(context).doesNotHaveBean(RustFsFileProvider.class);
            assertThat(context).doesNotHaveBean(FileUploadCtrl.class);
        });
        runner.withPropertyValues("eva.file.type=rustfs").run(context ->
                assertThat(context.getStartupFailure()).hasRootCauseMessage("请配置 eva.upload.rustfs.secret-key"));
        runner.withPropertyValues("eva.file.type=rustfs", "eva.upload.rustfs.secret-key=test-storage").run(context -> {
            assertThat(context).hasSingleBean(FileProvider.class).hasSingleBean(FileUploadCtrl.class);
            assertThat(context.getBean(RustFsProperties.class).toString()).doesNotContain("test-storage", "test-upload");
        });
    }

    /**
     * 验证客户端输入不能指定对象键。
     * 上传时服务端生成随机标识，后缀必须完整匹配。
     */
    @Test
    void createsPrivateTemporaryKey() {
        UserContext.runWith(actor, () -> assertDoesNotThrow(() -> {
            var file = new MockMultipartFile("file", "photo.PNG", "image/png", new byte[]{1});
            String name = provider.upload(file, "../../foreign");
            assertThat(name).matches("[a-f0-9]{32}\\.png");
            var put = ArgumentCaptor.forClass(PutObjectArgs.class);
            verify(client).putObject(put.capture());
            assertThat(put.getValue().object()).isEqualTo("temp/3/7/" + name);
            var invalid = new MockMultipartFile("file", "x.ng", "image/png", new byte[]{1});
            assertThatThrownBy(() -> provider.upload(invalid, "")).isInstanceOf(BizException.class);
        }));
    }

    /**
     * 拒绝匿名、跨租户切换和路径输入。
     * 所有非法请求应在访问存储前失败。
     */
    @Test
    void rejectsUnsafeKeysAndIdentities() {
        assertThatThrownBy(() -> provider.storage(NAME)).isInstanceOf(BizException.class);
        UserContext.runWith(actor, () -> {
            assertThatThrownBy(() -> provider.storage(NAME, "../" + NAME)).isInstanceOf(BizException.class);
            assertThatThrownBy(() -> provider.downLoad("%2F" + NAME, OutputStream.nullOutputStream()))
                    .isInstanceOf(BizException.class);
            TenantContext.bind(4L, "foreign");
            try {
                assertThatThrownBy(() -> provider.delFromStorage(NAME)).isInstanceOf(BizException.class);
            } finally {
                TenantContext.clear();
            }
        });
        UserContext.runWith(new CurrentUser().setUserId(7).setApplicationMode("saas"), () ->
                assertThatThrownBy(() -> provider.storage(NAME)).isInstanceOf(BizException.class));
        verifyNoInteractions(client);
    }

    /**
     * 验证转正失败时不会清理原始临时文件。
     * 模拟对象复制被拒绝，确认调用方收到错误。
     */
    @Test
    void keepsSourceOnCopyFailure() throws Exception {
        when(client.copyObject(any(CopyObjectArgs.class))).thenThrow(mock(MinioException.class));
        UserContext.runWith(actor, () ->
                assertThatThrownBy(() -> provider.storage(NAME)).isInstanceOf(IOException.class));
        verify(client, times(0)).removeObject(any(RemoveObjectArgs.class));
    }

    /**
     * 验证存储异常不会进入业务响应。
     * 模拟带内部信息的请求错误，检查下载和删除都只返回固定错误。
     */
    @Test
    void hidesStorageExceptions() throws Exception {
        var failure = mock(MinioException.class);
        when(failure.getMessage()).thenReturn("private-test-header");
        when(client.getObject(any(GetObjectArgs.class))).thenThrow(failure);
        doThrow(failure).when(client).removeObject(any(RemoveObjectArgs.class));
        UserContext.runWith(actor, () -> {
            assertThatThrownBy(() -> provider.downLoad(NAME, OutputStream.nullOutputStream()))
                    .isInstanceOfSatisfying(BizException.class, error -> assertThat(error.getData()).isNull())
                    .hasNoCause().hasMessageNotContaining("private-test-header");
            assertThatThrownBy(() -> provider.delFromStorage(NAME))
                    .isInstanceOfSatisfying(BizException.class, error -> assertThat(error.getData()).isNull())
                    .hasNoCause().hasMessageNotContaining("private-test-header");
        });
    }

    /**
     * 验证提交后的清理失败不影响已经完成的业务。
     * 模拟删除请求失败，回调只留下清理提示。
     */
    @Test
    void keepsCommittedResult() throws Exception {
        doThrow(mock(MinioException.class)).when(client).removeObject(any(RemoveObjectArgs.class));
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        try {
            UserContext.runWith(actor, () -> provider.delFromStorage(NAME));
            var callback = TransactionSynchronizationManager.getSynchronizations().getFirst();
            assertDoesNotThrow(callback::afterCommit);
            verify(client).removeObject(any(RemoveObjectArgs.class));
        } finally {
            TransactionSynchronizationManager.clear();
        }
    }

    /**
     * 验证提交后才删除旧图。
     * 回滚不调用删除，提交回调脱离原身份后仍使用最初的可信对象键。
     */
    @Test
    void defersRemovalUntilCommit() throws Exception {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        try {
            UserContext.runWith(actor, () -> provider.delFromStorage(NAME));
            var callback = TransactionSynchronizationManager.getSynchronizations().getFirst();
            callback.afterCompletion(1);
            verifyNoInteractions(client);
            TransactionSynchronizationManager.clearSynchronization();
            TransactionSynchronizationManager.initSynchronization();
            UserContext.runWith(actor, () -> provider.delFromStorage(NAME));
            verifyNoInteractions(client);
            TransactionSynchronizationManager.getSynchronizations().getFirst().afterCommit();
        } finally {
            TransactionSynchronizationManager.clear();
        }
        var remove = ArgumentCaptor.forClass(RemoveObjectArgs.class);
        verify(client, times(2)).removeObject(remove.capture());
        assertThat(remove.getAllValues()).extracting(RemoveObjectArgs::object)
                .containsExactly("storage/3/thumbnail_" + NAME, "storage/3/" + NAME);
    }
}
