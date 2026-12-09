package com.ticketbooking.payment;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * CỐ Ý KHÔNG @Transactional (giống BookingFacade): bắt lỗi SAU KHI transaction của PaymentService đã rollback.
 * VNPay gọi IPN lặp/song song cùng 1 giao dịch → chỉ 1 lần ghi được, các lần còn lại trả 02.
 */
@Service
class PaymentFacade {
    private static final Logger log = LoggerFactory.getLogger(PaymentFacade.class);
    private final PaymentService service;

    PaymentFacade(PaymentService service) {
        this.service = service;
    }

    IpnResponse handleIpn(Map<String, String> params) {
        try {
            return service.handleIpn(params);
        } catch (DataIntegrityViolationException e) {
            return IpnResponse.ALREADY_CONFIRMED;              // thua cuộc đua UNIQUE(provider, provider_txn_id)
        } catch (RuntimeException e) {
            log.error("Lỗi xử lý IPN, VNPay sẽ gọi lại", e);
            return IpnResponse.UNKNOWN_ERROR;                  // 99 → VNPay gọi lại sau (at-least-once)
        }
    }
}