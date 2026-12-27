package org.pkaq.eva.license.server;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;

/**
 * 独立许可证签发入口。
 * 只在明确指定签发命令时写入许可文件，不启动业务服务。
 */
@SpringBootApplication
@RequiredArgsConstructor
public class LicenseBooter implements CommandLineRunner {
    // 许可证签发器
    private final LicenseGenerator licenseGenerator;

    /**
     * 启动命令行签发程序。
     * 执行完成后释放应用上下文。
     */
    public static void main(String[] args) {
        new SpringApplicationBuilder(LicenseBooter.class).web(WebApplicationType.NONE).run(args).close();
    }

    /**
     * 校验签发指令。
     * 普通启动不能覆盖已有许可证。
     */
    @Override
    public void run(String... args) throws Exception {
        // 只有明确的签发命令才允许写入文件。
        if (!java.util.Arrays.asList(args).contains("--generate")) {
            throw new IllegalArgumentException("请指定 --generate 执行许可证签发");
        }
        licenseGenerator.create();
    }
}
