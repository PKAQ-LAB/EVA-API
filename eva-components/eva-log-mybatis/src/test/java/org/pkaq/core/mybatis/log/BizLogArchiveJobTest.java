package org.pkaq.core.mybatis.log;

import org.junit.jupiter.api.Test;
import org.pkaq.core.mybatis.log.mapper.BusinessLogMapper;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.TaskScheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证业务日志归档配置、任务装配和分批处理。
 */
class BizLogArchiveJobTest {
    // 使用独立的存储与调度替身验证装配，避免启动真实归档任务
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ConfigurationPropertiesAutoConfiguration.class))
            .withUserConfiguration(BizLogArchiveProperties.class, BizLogArchiveJob.class)
            .withBean(BusinessLogMapper.class, () -> mock(BusinessLogMapper.class))
            .withBean(TaskScheduler.class, () -> mock(TaskScheduler.class));

    /**
     * 验证归档默认独立启用。
     * 即使关闭日志采集，归档任务也应按原有批次和时间参数装配。
     */
    @Test
    void enablesArchiveWithoutCollection() {
        runner.withPropertyValues("eva.bizlog.enabled=false").run(context -> {
            assertThat(context).hasSingleBean(BizLogArchiveProperties.class).hasSingleBean(BizLogArchiveJob.class);
            BizLogArchiveProperties archive = context.getBean(BizLogArchiveProperties.class);
            assertThat(archive.isEnabled()).isTrue();
            assertThat(archive.getAfterMonths()).isEqualTo(6);
            assertThat(archive.getBatchSize()).isEqualTo(1000);
            assertThat(archive.getMaxBatches()).isEqualTo(100);
            assertThat(archive.getCron()).isEqualTo("0 20 2 * * *");
            assertThat(archive.getZone()).isEqualTo("Asia/Shanghai");
        });
    }

    /**
     * 验证归档策略可独立关闭。
     * 保留所有旧配置键，采集开启时仍须遵守归档开关。
     */
    @Test
    void bindsArchiveSettingsWithoutStartingJob() {
        runner.withPropertyValues("eva.bizlog.enabled=true", "eva.bizlog.archive.enabled=false",
                "eva.bizlog.archive.after-months=4", "eva.bizlog.archive.batch-size=50",
                "eva.bizlog.archive.max-batches=7", "eva.bizlog.archive.cron=0 0 3 * * *",
                "eva.bizlog.archive.zone=UTC").run(context -> {
            assertThat(context).hasSingleBean(BizLogArchiveProperties.class).doesNotHaveBean(BizLogArchiveJob.class);
            BizLogArchiveProperties archive = context.getBean(BizLogArchiveProperties.class);
            assertThat(archive.isEnabled()).isFalse();
            assertThat(archive.getAfterMonths()).isEqualTo(4);
            assertThat(archive.getBatchSize()).isEqualTo(50);
            assertThat(archive.getMaxBatches()).isEqualTo(7);
            assertThat(archive.getCron()).isEqualTo("0 0 3 * * *");
            assertThat(archive.getZone()).isEqualTo("UTC");
        });
    }

    /**
     * 验证其他实例持有归档锁时跳过处理。
     * 模拟抢锁失败并核对没有执行归档写入。
     */
    @Test
    void skipsWhenAnotherInstanceOwnsArchiveLock() {
        BusinessLogMapper mapper = mock(BusinessLogMapper.class);
        BizLogArchiveProperties config = archiveConfig();
        when(mapper.tryArchiveLock()).thenReturn(false);

        new BizLogArchiveJob(mapper, config).archive();

        verify(mapper, never()).archiveBefore(anyString(), eq(10));
    }

    /**
     * 验证分批处理的结束条件。
     * 归档数量不足一批时停止继续读取。
     */
    @Test
    void archivesInStableBatchesUntilLastPartialBatch() {
        BusinessLogMapper mapper = mock(BusinessLogMapper.class);
        BizLogArchiveProperties config = archiveConfig();
        when(mapper.tryArchiveLock()).thenReturn(true);
        when(mapper.archiveBefore(anyString(), eq(10))).thenReturn(10, 3);

        new BizLogArchiveJob(mapper, config).archive();

        verify(mapper, org.mockito.Mockito.times(2)).archiveBefore(anyString(), eq(10));
    }

    /**
     * 创建归档任务的测试策略。
     * 缩小每批数量和批次上限，便于核对实际调用次数。
     */
    private BizLogArchiveProperties archiveConfig() {
        BizLogArchiveProperties archive = new BizLogArchiveProperties();
        archive.setAfterMonths(6);
        archive.setBatchSize(10);
        archive.setMaxBatches(3);
        return archive;
    }
}
