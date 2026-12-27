package org.pkaq.eva.sys.dict.cache;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.pkaq.eva.access.context.UserContext;
import org.pkaq.eva.sys.dict.service.IDictService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 负责启动阶段的字典初始化。
 * @author PKAQ
 */
@Slf4j
@Component
@RequiredArgsConstructor
@Order(2)
public class DictInit implements CommandLineRunner {
    // 字典查询与维护服务
    private final IDictService dictService;

    /**
     * 启动时准备字典数据。
     * 在应用初始化阶段调用字典装载服务。
     */
    @Override
    public void run(String... args) {
        // 缺少用户上下文时不预加载字典
        if (UserContext.currentOrNull() == null) {
            return;
        }
        dictService.init();
        log.info("------------------ 字典初始化完成[order - 2] ------------------ ");
    }
}
