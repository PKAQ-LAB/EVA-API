package org.pkaq.eva.license;

import de.schlichtherle.license.LicenseManager;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 验证安装来源与失败处理，不读写真实许可存储。
 */
class LicenseInstallTest {
    /**
     * 核对预安装模式与外部文件模式。
     * 只有显式配置了文件时才调用安装入口。
     */
    @Test
    void usesConfiguredSource(@TempDir Path directory) throws Exception {
        LicenseManager manager = mock(LicenseManager.class);
        LicenseProperties properties = new LicenseProperties();
        LicenseVerify verifier = new LicenseVerify(properties, manager);
        verifier.init();
        verifyNoInteractions(manager);
        File source = Files.createFile(directory.resolve("sample.lic")).toFile();
        properties.setLicense(source.getPath());
        verifier.init();
        verify(manager).install(source);
    }

    /**
     * 模拟从类路径安装无效许可。
     * 安装失败应向宿主抛出异常并清理临时副本。
     */
    @Test
    void cleansTemporaryCopyOnFailure() throws Exception {
        LicenseProperties properties = new LicenseProperties();
        properties.setLicense("classpath:org/pkaq/eva/license/LicenseInstallTest.class");
        LicenseManager manager = mock(LicenseManager.class);
        when(manager.install(any(File.class))).thenAnswer(invocation -> {
            File copy = invocation.getArgument(0);
            assertTrue(copy.length() > 0);
            throw new IllegalArgumentException("模拟安装失败");
        });
        assertThrows(IllegalStateException.class, () -> new LicenseVerify(properties, manager).init());
        var path = org.mockito.ArgumentCaptor.forClass(File.class);
        verify(manager).install(path.capture());
        assertFalse(path.getValue().exists());
    }
}
