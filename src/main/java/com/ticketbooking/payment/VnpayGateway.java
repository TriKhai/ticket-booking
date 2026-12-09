package com.ticketbooking.payment;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

@Component
class VnpayGateway implements PaymentGateway {

    /** VNPay dùng giờ Việt Nam (GMT+7) cho vnp_CreateDate / vnp_ExpireDate. */
    private static final DateTimeFormatter VNP_TIME =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final VnpayProperties props;
    private final Clock clock;

    VnpayGateway(VnpayProperties props, Clock clock) {
        this.props = props;
        this.clock = clock;
    }

    @Override
    public String providerName() {
        return "VNPAY";
    }

    @Override
    public String createPaymentUrl(PaymentRequest req) {
        Map<String, String> p = new HashMap<>();
        p.put("vnp_Version", "2.1.0");
        p.put("vnp_Command", "pay");
        p.put("vnp_TmnCode", props.tmnCode());
        p.put("vnp_Amount", req.amount().movePointRight(2).toBigIntegerExact().toString());   // × 100
        p.put("vnp_CurrCode", "VND");
        p.put("vnp_TxnRef", req.txnRef());
        p.put("vnp_OrderInfo", req.orderInfo());
        p.put("vnp_OrderType", "other");
        p.put("vnp_Locale", "vn");
        p.put("vnp_ReturnUrl", props.returnUrl());
        p.put("vnp_IpAddr", req.clientIp());
        p.put("vnp_CreateDate", VNP_TIME.format(clock.instant()));
        p.put("vnp_ExpireDate", VNP_TIME.format(req.expiresAt()));   // link chết cùng lúc hết giữ chỗ

        String query = new TreeMap<>(p).entrySet().stream()
                .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.US_ASCII) + "="
                        + URLEncoder.encode(e.getValue(), StandardCharsets.US_ASCII))
                .collect(Collectors.joining("&"));
        return props.payUrl() + "?" + query + "&" + VnpaySigner.SECURE_HASH + "="
                + VnpaySigner.sign(p, props.hashSecret());
    }

    @Override
    public VerifiedCallback verify(Map<String, String> params) {
        boolean valid = VnpaySigner.verify(params, props.hashSecret());
        long amount;
        try {
            amount = Long.parseLong(params.getOrDefault("vnp_Amount", "-1"));
        } catch (NumberFormatException e) {
            amount = -1;
        }
        // Thành công khi CẢ HAI mã = "00" (ResponseCode: kết quả giao dịch, TransactionStatus: trạng thái ở VNPay)
        boolean success = "00".equals(params.get("vnp_ResponseCode"))
                && "00".equals(params.get("vnp_TransactionStatus"));
        return new VerifiedCallback(valid, params.get("vnp_TxnRef"), amount, params.get("vnp_TransactionNo"),
                success, params.get("vnp_ResponseCode"), Map.copyOf(params));
    }
}