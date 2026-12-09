package com.ticketbooking.payment;

import java.util.Map;

/**
 * Task 4.1: trừu tượng cổng thanh toán. PaymentService chỉ biết interface này,
 * muốn thêm MoMo/ZaloPay chỉ cần viết thêm 1 class, không sửa luồng IPN.
 */
interface PaymentGateway {

    String providerName();

    String createPaymentUrl(PaymentRequest request);

    /** Kiểm chữ ký + đọc kết quả. KHÔNG ném lỗi khi chữ ký sai: trả signatureValid = false. */
    VerifiedCallback verify(Map<String, String> params);
}
