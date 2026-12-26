package org.pkaq.core.util.file;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证文件工具分包后的类型识别、文件操作和错误码。
 */
class FileToolsTest {
    /**
     * 验证读取文件头后仍能处理原始内容。
     * 识别已知格式并保留读取位置，无法识别的内容返回空值。
     */
    @Test
    void identifiesFileHeader() throws IOException {
        var input = new ByteArrayInputStream(new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47});
        assertThat(FileTypeUtils.getType(input)).isEqualTo("png");
        assertThat(input.read()).isEqualTo(0x89);
        assertThat(FileTypeUtils.getType(new ByteArrayInputStream(new byte[]{1, 2}))).isNull();
    }

    /**
     * 验证文件移动与清理流程。
     * 在临时目录覆盖已有文件并清理，确认目录状态与删除错误码保持一致。
     */
    @Test
    void movesAndDeletesFile(@TempDir Path directory) throws IOException {
        Path source = Files.writeString(directory.resolve("source"), "新内容");
        Path target = Files.writeString(directory.resolve("target"), "原内容");
        FileUtils.move(source.toFile(), target.toFile(), true);
        assertThat(source).doesNotExist();
        assertThat(Files.readString(target)).isEqualTo("新内容");
        assertThat(FileUtils.isDirEmpty(directory.toFile())).isFalse();
        assertThat(FileUtils.del(target.toFile())).isTrue();
        assertThat(FileUtils.isDirEmpty(directory.toFile())).isTrue();
        assertThat(FileToolCodes.FILEDEL_ERROR.getCode()).isEqualTo("0x0500-00004");
    }
}
