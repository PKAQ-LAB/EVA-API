package org.pkaq.eva.core.util.file;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
        assertThat(FileToolCodes.FILEDEL_ERROR.getCode()).isEqualTo("0x00108-00001");
    }

    /**
     * 验证文件头分段读取。
     * 每次只返回一个字节，探测结束时恢复原始位置。
     */
    @Test
    void detectsShortReads() throws IOException {
        byte[] bytes = {1, (byte) 0x89, 0x50, 0x4E, 0x47};
        try (var input = new FilterInputStream(new ByteArrayInputStream(bytes)) {
            /**
             * 限制批量读取的长度。
             * 每次仅读取一个字节以模拟短读。
             */
            @Override
            public int read(byte[] buffer, int offset, int length) throws IOException {
                return super.read(buffer, offset, Math.min(1, length));
            }
        }) {
            assertThat(input.read()).isEqualTo(1);
            assertThat(FileTypeUtils.getType(input)).isEqualTo("png");
            assertThat(input.read()).isEqualTo(0x89);
        }
    }

    /**
     * 验证不可复位的普通文件流。
     * 探测后仍可读取八字节文件头之后的数据。
     */
    @Test
    void readsFileStream(@TempDir Path directory) throws IOException {
        var source = Files.writeString(directory.resolve("sample"), "%PDFabcd!");
        try (var input = Files.newInputStream(source)) {
            assertThat(FileTypeUtils.getType(input)).isEqualTo("pdf");
            assertThat(input.read()).isEqualTo((int) '!');
        }
    }

    /**
     * 验证禁止覆盖时的移动。
     * 目标存在时保留两边原文，目标不存在时正常移动。
     */
    @Test
    void protectsExistingTarget(@TempDir Path directory) throws IOException {
        var source = Files.writeString(directory.resolve("source"), "新");
        var target = Files.writeString(directory.resolve("target"), "旧");
        assertThatThrownBy(() -> FileUtils.move(source.toFile(), target.toFile(), false))
                .isInstanceOf(FileAlreadyExistsException.class);
        assertThat(Files.readString(source)).isEqualTo("新");
        assertThat(Files.readString(target)).isEqualTo("旧");

        var fresh = directory.resolve("fresh");
        FileUtils.move(source.toFile(), fresh.toFile(), false);
        assertThat(source).doesNotExist();
        assertThat(Files.readString(fresh)).isEqualTo("新");
    }

    /**
     * 验证目录清理范围。
     * 重复清理指定目录时不得删除同级文件。
     */
    @Test
    void cleansOnlySelectedTree(@TempDir Path directory) throws IOException {
        var sibling = Files.createFile(directory.resolve("keep"));
        var root = directory.resolve("temporary");
        Files.createFile(Files.createDirectories(root.resolve("nested")).resolve("item"));
        assertThat(FileUtils.isDirEmpty(root.toFile())).isFalse();
        assertThat(FileUtils.del(root.toFile())).isTrue();
        assertThat(root).doesNotExist();
        assertThat(FileUtils.del(root.toFile())).isTrue();
        assertThat(sibling).exists();
    }

    /**
     * 验证流复制的缓冲区大小。
     * 非正值立即拒绝，单字节缓冲仍能复制完整内容。
     */
    @Test
    void validatesCopyBuffer() throws IOException {
        byte[] bytes = {1, 2, 3};
        var input = new ByteArrayInputStream(bytes);
        var output = new ByteArrayOutputStream();
        assertThatThrownBy(() -> IOUtils.copy(input, output, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> IOUtils.copy(input, output, -1)).isInstanceOf(IllegalArgumentException.class);
        assertThat(IOUtils.copy(input, output, 1)).isEqualTo(bytes.length);
        assertThat(output.toByteArray()).isEqualTo(bytes);
    }
}
