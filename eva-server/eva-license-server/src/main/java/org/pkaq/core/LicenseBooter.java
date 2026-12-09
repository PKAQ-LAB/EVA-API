package org.pkaq.core;

import lombok.extern.slf4j.Slf4j;
import org.pkaq.core.license.LicenseGenerator;
import org.pkaq.core.license.LicenseVerify;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;

/**
 * 启动类
 *
 * @author PKAQ
 */
@Slf4j
@SpringBootApplication
@ComponentScan(basePackages = {"org.pkaq.*"})
public class LicenseBooter implements CommandLineRunner {

    // 许可证签发器
    @Autowired
    private LicenseGenerator licenseGenerator;

    // 许可证验证器
    @Autowired
    private LicenseVerify licenseVerify;

    /**
     * 启动应用。
     * 将命令行参数传入 Spring Boot 启动流程。
     */
    public static void main(String[] args) {
        SpringApplication.run(LicenseBooter.class, args);
    }

    /**
     * 启动许可证签发流程。
     * 在启动阶段调用签发器创建许可文件。
     */
    @Override
    public void run(String... args) throws Exception {
        log.info(" ---- License Application Started ---- ");
        licenseGenerator.create();
        log.info(" ---- License Application Generated ---- ");
//        licenseVerify.install();
//        if (!licenseVerify.vertify()) {
//            log.error("授权已过期, 请更新授权文件");
//            Runtime.getRuntime().halt(1);
//        }
    }
}
