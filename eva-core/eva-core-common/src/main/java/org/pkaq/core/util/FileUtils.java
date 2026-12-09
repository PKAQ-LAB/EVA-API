package org.pkaq.core.util;

import org.pkaq.core.codes.CommonCodes;
import org.pkaq.core.exception.BizException;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;

/**
 * 处理文件移动、空目录判断和文件删除。
 */
public class FileUtils {
    /**
     * 移动文件到目标位置。
     * 根据源路径和目标路径执行文件迁移。
     */
    public static void move(File src, File target, boolean isOverride) throws IOException {
        Files.move(
                src.toPath(),
                target.toPath(),
                isOverride ? StandardCopyOption.REPLACE_EXISTING : StandardCopyOption.COPY_ATTRIBUTES
        );
    }

    /**
     * 判断目录中是否还有内容。
     * 先核验路径是否可列举，再检查其中的文件与子目录。
     */
    public static boolean isDirEmpty(File folder) {
        // 无有效目录可供列举时按空目录处理
        if (folder == null || !folder.exists() || !folder.isDirectory()) {
            return true;
        }
        String[] files = folder.list();
        return files == null || files.length == 0;
    }

    /**
     * 移除文件或目录。
     * 目录按先子项后父级的顺序清理，目标不存在时不重复操作。
     */
    public static boolean del(File file) {
        // 文件已不存在时无需再次删除
        if (file == null || !file.exists()) {
            return true;
        }
        Path path = file.toPath();
        try {
            // 删除目录时先处理子项，再处理父目录
            if (file.isDirectory()) {
                // 递归删除目录
                Files.walk(path)
                        // 先删子文件，再删父目录
                        .sorted(Comparator.reverseOrder())
                        .forEach(p -> {
                            try {
                                Files.deleteIfExists(p);
                            } catch (IOException e) {
                                throw new BizException(CommonCodes.FILEDEL_ERROR);
                            }
                        });
            } else {
                // 删除单个文件
                Files.deleteIfExists(path);
            }
            return true;
        } catch (RuntimeException | IOException e) {
            e.printStackTrace();
            return false;
        }
    }
}
