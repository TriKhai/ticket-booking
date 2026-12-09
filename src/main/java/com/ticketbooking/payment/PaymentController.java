package com.ticketbooking.payment;


import java.util.Map;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;

@RestController
class PaymentController {
    private final PaymentService service;
    private final PaymentFacade facade;
    private final PaymentGateway gateway;

    PaymentController(PaymentService service, PaymentFacade facade, PaymentGateway gateway) {
        this.service = service;
        this.facade = facade;
        this.gateway = gateway;
    }

    record PaymentUrlResponse(String paymentUrl) {}

    /** Task 4.2: FE nhận link rồi chuyển trình duyệt sang trang VNPay. */
    @PostMapping("/api/v1/bookings/{id}/payment-url")
    PaymentUrlResponse paymentUrl(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                  HttpServletRequest request) {
        // Sau reverse proxy (nginx) cần cấu hình server.forward-headers-strategy để getRemoteAddr() ra IP thật.
        String url = service.createPaymentUrl(UUID.fromString(jwt.getSubject()), id, request.getRemoteAddr());
        return new PaymentUrlResponse(url);
    }

    /** Task 4.3: VNPay gọi server-to-server. permitAll (VNPay không có JWT) – an toàn nhờ kiểm chữ ký. */
    @GetMapping("/api/v1/payments/vnpay/ipn")
    IpnResponse ipn(@RequestParam Map<String, String> params) {
        return facade.handleIpn(params);
    }

    record ReturnResponse(boolean signatureValid, boolean success, String bookingRef, String responseCode) {}

    /**
     * Trình duyệt quay về sau khi thanh toán. CHỈ để hiển thị – KHÔNG đổi trạng thái:
     * người dùng có thể tự gõ URL này, hoặc tắt trình duyệt trước khi quay về.
     */
    @GetMapping("/api/v1/payments/vnpay/return")
    ReturnResponse vnpReturn(@RequestParam Map<String, String> params) {
        VerifiedCallback cb = gateway.verify(params);
        return new ReturnResponse(cb.signatureValid(), cb.signatureValid() && cb.success(), cb.txnRef(),
                cb.responseCode());
    }
}