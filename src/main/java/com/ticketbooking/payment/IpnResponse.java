package com.ticketbooking.payment;


import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Body trả cho VNPay theo đúng tài liệu: {"RspCode":"00","Message":"Confirm Success"}.
 * VNPay chỉ ngừng gọi lại khi nhận RspCode 00 hoặc 02; mã khác (vd 99) → VNPay gọi lại sau.
 */
record IpnResponse(@JsonProperty("RspCode") String rspCode, @JsonProperty("Message") String message) {

    static final IpnResponse CONFIRMED = new IpnResponse("00", "Confirm Success");
    static final IpnResponse ORDER_NOT_FOUND = new IpnResponse("01", "Order not found");
    static final IpnResponse ALREADY_CONFIRMED = new IpnResponse("02", "Order already confirmed");
    static final IpnResponse INVALID_AMOUNT = new IpnResponse("04", "Invalid amount");
    static final IpnResponse INVALID_SIGNATURE = new IpnResponse("97", "Invalid signature");
    static final IpnResponse UNKNOWN_ERROR = new IpnResponse("99", "Unknown error");
}