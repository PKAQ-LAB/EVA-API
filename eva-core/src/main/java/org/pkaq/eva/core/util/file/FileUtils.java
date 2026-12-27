package org.pkaq.eva.core.util.file;

import java.io.File;
import java.io.IOException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.springframework.util.FileSystemUtils;

/**
 * 处理文件移动、空目录判断和文件删除。
 */
public class FileUtils {
    /**
     * 移动文件到目标位置。
     * 根据源路径和目标路径执行文件迁移。
     */
    public static void move(File src, File target, boolean isOverride) throws IOException {
        // 仅显式允许覆盖时才替换已有目标文件
        if (isOverride) {
            Files.move(src.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } else {
            Files.move(src.toPath(), target.toPath());
        }
    }

    /**
     * 判断目录是否为空。
     * 读取首个目录项即可判定，无法列举时沿用不执行清理的约定。
     */
    public static boolean isDirEmpty(File folder) {
        // 路径为空或并非目录时没有可清理的目录项
        if (null == folder || !folder.isDirectory()) {
            return true;
        }
        try (var entries = Files.newDirectoryStream(folder.toPath())) {
            return !entries.iterator().hasNext();
        } catch (IOException | DirectoryIteratorException ex) {
            return true;
        }
    }

    /**
     * 删除文件或目录树。
     * 使用 Spring 按子项在前的顺序清理，不跟随目录符号链接。已不存在的路径视为成功。
     */
    public static boolean del(File file) {
        // 未指定文件时无需清理
        if (null == file) {
            return true;
        }
        Path path = file.toPath();
        try {
            // 只删除链接本身，即使目标已失效也不能沿链接清理目标目录
            if (Files.isSymbolicLink(path)) {
                Files.deleteIfExists(path);
                return true;
            }
            return FileSystemUtils.deleteRecursively(path) || Files.notExists(path, LinkOption.NOFOLLOW_LINKS);
        } catch (IOException | SecurityException ex) {
            return false;
        }
    }
}
