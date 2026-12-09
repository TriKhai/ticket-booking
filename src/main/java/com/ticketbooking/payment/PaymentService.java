package com.ticketbooking.payment;

import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ticketbooking.booking.BookingPayments;
import com.ticketbooking.booking.BookingStatus;
import com.ticketbooking.booking.PaidResult;
import com.ticketbooking.booking.dto.BookingSnapshot;
import com.ticketbooking.booking.dto.PayableBooking;

@Service
class PaymentService {
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentGateway gateway;
    private final PaymentRepository payments;
    private final BookingPayments bookings;
    private final Clock clock;

    PaymentService(PaymentGateway gateway, PaymentRepository payments, BookingPayments bookings, Clock clock) {
        this.gateway = gateway;
        this.payments = payments;
        this.bookings = bookings;
        this.clock = clock;
    }

    /** Task 4.2: chỉ chủ booking, booking HELD và chưa hết hạn (BookingPayments kiểm). */
    String createPaymentUrl(UUID userId, UUID bookingId, String clientIp) {
        PayableBooking b = bookings.requirePayable(userId, bookingId);
        String ref = TxnRef.of(b.id());
        return gateway.createPaymentUrl(
                new PaymentRequest(ref, b.totalAmount(), b.holdExpiresAt(), "Thanh toan ve don " + ref, clientIp));
    }

    /**
     * Task 4.3: thứ tự kiểm tra theo tài liệu VNPay. Cả hàm là 1 transaction:
     * ghi payments + đổi trạng thái booking (+ phát hành vé ở Mốc 5) cùng commit hoặc cùng rollback.
     */
    @Transactional
    IpnResponse handleIpn(Map<String, String> params) {
        VerifiedCallback cb = gateway.verify(params);
        if (!cb.signatureValid()) {
            log.warn("IPN sai chữ ký, txnRef={}", params.get("vnp_TxnRef"));
            return IpnResponse.INVALID_SIGNATURE;                                         // 97
        }
        Optional<BookingSnapshot> found = TxnRef.parse(cb.txnRef()).flatMap(bookings::find);
        if (found.isEmpty()) {
            return IpnResponse.ORDER_NOT_FOUND;                                           // 01
        }
        BookingSnapshot b = found.get();
        // Chữ ký đúng vẫn phải kiểm số tiền: chống trường hợp tạo link với số tiền khác (bug, sửa tham số trước khi ký...)
        if (cb.amountTimes100() != b.totalAmount().movePointRight(2).longValueExact()) {
            return IpnResponse.INVALID_AMOUNT;                                            // 04
        }
        String txnId = providerTxnId(cb);
        if (payments.existsByProviderAndProviderTxnId(gateway.providerName(), txnId)
                || b.status() == BookingStatus.PAID || b.status() == BookingStatus.REFUNDED) {
            return IpnResponse.ALREADY_CONFIRMED;                                         // 02
        }
        if (!cb.success()) {
            // Khách huỷ / thẻ bị từ chối: ghi lại, booking GIỮ NGUYÊN HELD để khách thử lại tới khi hết hạn.
            save(b, txnId, PaymentStatus.FAILED, cb);
            return IpnResponse.CONFIRMED;
        }
        // saveAndFlush: INSERT chạy NGAY. 2 IPN cùng giao dịch song song → bên thua nổ UNIQUE tại đây
        // → transaction rollback → PaymentFacade bắt lỗi, trả 02 (giống BookingFacade ở Mốc 3).
        save(b, txnId, PaymentStatus.SUCCEEDED, cb);
        PaidResult result = bookings.markPaid(b.id());
        log.info("IPN booking {} → {}", b.id(), result);
        return IpnResponse.CONFIRMED;
    }

    private void save(BookingSnapshot b, String txnId, PaymentStatus status, VerifiedCallback cb) {
        payments.saveAndFlush(new Payment(b.id(), gateway.providerName(), txnId, b.totalAmount(), status,
                cb.raw(), clock.instant()));
    }

    /**
     * Mã giao dịch phía VNPay. Giao dịch lỗi có thể có vnp_TransactionNo = "0" (trùng nhau giữa các đơn)
     * → dùng mã đơn + mã lỗi để không đụng UNIQUE của đơn khác.
     */
    private static String providerTxnId(VerifiedCallback cb) {
        String no = cb.transactionNo();
        if (no == null || no.isBlank() || "0".equals(no)) {
            return "REF-" + cb.txnRef() + "-" + cb.responseCode();
        }
        return no;
    }
}