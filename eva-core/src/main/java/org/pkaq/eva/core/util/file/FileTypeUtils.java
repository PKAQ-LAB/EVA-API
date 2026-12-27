package org.pkaq.eva.core.util.file;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;

/**
 * 简单文件类型识别工具（基于魔数 / 文件头）
 * 仅依赖 JDK，无第三方库
 */
public class FileTypeUtils {

    // 最长的 WMV 特征占八个字节
    private static final int HEADER_SIZE = 8;

    // 常见文件魔数映射
    private static final Map<String, String> MAGIC_NUMBER_MAP = new HashMap<>();

    static {
        MAGIC_NUMBER_MAP.put("FFD8FF", "jpg");
        MAGIC_NUMBER_MAP.put("89504E47", "png");
        MAGIC_NUMBER_MAP.put("47494638", "gif");
        MAGIC_NUMBER_MAP.put("25504446", "pdf");
        MAGIC_NUMBER_MAP.put("504B0304", "zip");
        MAGIC_NUMBER_MAP.put("504B34", "zip");
        MAGIC_NUMBER_MAP.put("504B0506", "zip");
        MAGIC_NUMBER_MAP.put("504B0708", "zip");
        MAGIC_NUMBER_MAP.put("52617221", "rar");
        MAGIC_NUMBER_MAP.put("1F8B08", "gz");
        MAGIC_NUMBER_MAP.put("424D", "bmp");
        MAGIC_NUMBER_MAP.put("49492A00", "tif");
        MAGIC_NUMBER_MAP.put("000001BA", "mpg");
        MAGIC_NUMBER_MAP.put("000001B3", "mpg");
        MAGIC_NUMBER_MAP.put("66747970", "mp4");
        MAGIC_NUMBER_MAP.put("3026B2758E66CF11", "wmv");
        MAGIC_NUMBER_MAP.put("57415645", "wav");
        MAGIC_NUMBER_MAP.put("41564920", "avi");
        MAGIC_NUMBER_MAP.put("4D546864", "mid");
        MAGIC_NUMBER_MAP.put("00000020", "mp4");
        // 可继续扩展更多常用类型
    }

    /**
     * 获取文件类型（扩展名）
     * 读取文件头并与已登记的格式特征逐一匹配。
     *
     * @param inputStream 可复位的流会恢复原位置，其他流最多消耗八个字节，调用方负责关闭
     * @return 扩展名，例如 "jpg", "png", "pdf"，无法识别返回 null
     * @throws IOException 读取或复位失败
     */
    public static String getType(InputStream inputStream) throws IOException {
        // 缺少文件流时无法识别内容类型
        if (inputStream == null) {
            return null;
        }

        boolean resettable = inputStream.markSupported();

        // 仅在支持复位的流上记录探测起点
        if (resettable) {
            inputStream.mark(HEADER_SIZE);
        }

        byte[] header;
        try {
            header = inputStream.readNBytes(HEADER_SIZE);
        } finally {
            // 即使读取失败也尝试恢复调用方的读取位置
            if (resettable) {
                inputStream.reset();
            }
        }
        String fileHeader = HexFormat.of().withUpperCase().formatHex(header);

        // 依次核对已知文件格式的特征码
        for (Map.Entry<String, String> entry : MAGIC_NUMBER_MAP.entrySet()) {
            // 首次匹配文件头后返回对应类型
            if (fileHeader.startsWith(entry.getKey())) {
                return entry.getValue();
            }
        }

        return null;
    }
}
