package org.pkaq.eva.license.server;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 验证签发命令的触发条件，不产生真实证书。
 */
class LicenseBooterTest {
    /**
     * 区分普通启动和显式签发。
     * 无命令时拒绝写入，有命令时仅调用一次签发器。
     */
    @Test
    void requiresGenerateCommand() throws Exception {
        LicenseGenerator generator = mock(LicenseGenerator.class);
        LicenseBooter booter = new LicenseBooter(generator);
        assertThrows(IllegalArgumentException.class, booter::run);
        verifyNoInteractions(generator);
        booter.run("--generate");
        verify(generator).create();
    }
}
