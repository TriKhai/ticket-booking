/**
 * Mốc 4 – Thanh toán VNPay sandbox: tạo URL thanh toán, xử lý IPN/webhook (kiểm tra chữ ký, số tiền,
 * idempotent theo provider_txn_id), chuyển booking HELD → PAID trong cùng transaction.
 */
package com.ticketbooking.payment;
