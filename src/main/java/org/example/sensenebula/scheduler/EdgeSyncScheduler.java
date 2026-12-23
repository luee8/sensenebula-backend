package org.example.sensenebula.scheduler;

import org.example.sensenebula.config.AppProperties;
import org.example.sensenebula.service.EdgeSyncService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 定时边缘同步任务。
 *
 * <p>默认每 60 秒拉取最近 5 分钟的抓拍/告警，并拉取一次当天统计作为首页辅助。
 * 同步服务内部有互斥锁，上一轮未结束时本轮直接跳过，避免重复登录和重复入库。</p>
 */
@Component
public class EdgeSyncScheduler {

    private static final Logger log = LoggerFactory.getLogger(EdgeSyncScheduler.class);

    private final AppProperties properties;
    private final EdgeSyncService edgeSyncService;

    public EdgeSyncScheduler(AppProperties properties, EdgeSyncService edgeSyncService) {
        this.properties = properties;
        this.edgeSyncService = edgeSyncService;
    }

    @Scheduled(initialDelayString = "${app.sync.initial-delay-ms:15000}",
            fixedDelayString = "${app.sync.capture-fixed-delay-ms:60000}")
    public void scheduledSync() {
        if (!properties.getSync().isEnabled()) {
            return;
        }
        try {
            edgeSyncService.syncAll(null, null);
        } catch (Exception e) {
            // 不能因为定时任务异常导致应用退出；下一轮会继续重试。
            log.warn("定时边缘同步异常: {}", e.getMessage());
        }
    }
}
