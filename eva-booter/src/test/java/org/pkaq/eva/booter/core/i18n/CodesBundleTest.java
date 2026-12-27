package org.pkaq.eva.booter.core.i18n;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.pkaq.eva.auth.AuthCodes;
import org.pkaq.eva.cache.CacheCodes;
import org.pkaq.eva.core.codes.BizCode;
import org.pkaq.eva.core.codes.CommonCodes;
import org.pkaq.eva.core.i18n.I18NHelper;
import org.pkaq.eva.core.i18n.I18NInit;
import org.pkaq.eva.core.util.file.FileToolCodes;
import org.pkaq.eva.file.UploadCodes;
import org.pkaq.eva.log.base.BizLogCodes;
import org.pkaq.eva.sys.SysCodes;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.MessageSourceAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.MessageSource;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 检查宿主装配的业务响应码和模块文案。
 * 只加载消息组件，按实际资源登记检查编码、翻译和参数。
 */
class CodesBundleTest {
    // 业务响应码来自当前宿主的模块，日志操作类型只参与文案检查。
    private final List<BizCode> codes = Stream.<BizCode[]>of(CommonCodes.values(), FileToolCodes.values(),
            AuthCodes.values(), CacheCodes.values(), UploadCodes.values(), SysCodes.values())
            .flatMap(Arrays::stream).toList();

    /**
     * 校验业务响应码。
     * 统一保留脚手架前缀，各模块及同模块不同操作的编码不可重复。
     */
    @Test
    void hasUniqueResponseCodes() {
        assertThat(codes).extracting(BizCode::getCode)
                .doesNotHaveDuplicates()
                .allSatisfy(code -> assertThat(code).matches("0x0[0-9]{4}-[0-9]{5}"));
    }

    /**
     * 检查中英文资源。
     * 空消息保留无文案语义，其余项都通过组件实际注册的国际化键解析。
     */
    @Test
    void resolvesModuleMessages() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(I18NInit.class, MessageSourceAutoConfiguration.class))
                .run(context -> Stream.concat(codes.stream(), Arrays.stream(BizLogCodes.values()))
                        .filter(code -> code != CommonCodes.NULL_MSG)
                        .forEach(code -> checkMessage(context, code)));
    }

    /**
     * 验证单条译文及占位参数。
     * 显式地区与仅指定语言的结果应一致，翻译时允许调整参数顺序。
     */
    private void checkMessage(MessageSource source, BizCode code) {
        String key = code.getKey();
        Object[] args = {"ARG0", "ARG1"};
        String zh = source.getMessage(key, args, Locale.CHINA);
        String en = source.getMessage(key, args, Locale.US);
        // 保证未接入消息源的调用方与中文请求看到同一份业务提示。
        assertThat(source.getMessage(key, null, Locale.CHINA)).as(key).isEqualTo(code.getMsg());
        assertThat(zh).as(key).containsPattern("\\p{IsHan}")
                .isEqualTo(I18NHelper.resolve(source, code, Locale.CHINESE, args));
        assertThat(en).as(key).isNotBlank().doesNotContainPattern("\\p{IsHan}")
                .isEqualTo(I18NHelper.resolve(source, code, Locale.ENGLISH, args));

        // 确认每个参数在两种译文中均按业务模板替换。
        for (int i = 0; i < args.length; i++) {
            boolean expected = code.getMsg().contains("{" + i + "}");
            assertThat(zh.contains("ARG" + i)).as(key).isEqualTo(expected);
            assertThat(en.contains("ARG" + i)).as(key).isEqualTo(expected);
        }
    }
}
