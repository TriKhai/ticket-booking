package com.ticketbooking.common.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Bật @Scheduled (job nhả vé hết hạn). Trong test đặt app.scheduling.enabled=false → job không tự chạy
 * xen vào giữa test; test gọi tay BookingExpiryService.expireBatch() → kết quả chắc chắn, không flaky.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "app.scheduling.enabled", havingValue = "true", matchIfMissing = true)
class SchedulingConfig {
}
