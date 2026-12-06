/**
 * Mốc 5 – Phát hành vé: sinh mã QR có ký HMAC, gửi email qua outbox_events,
 * soát vé tại cổng (ISSUED → CHECKED_IN đúng 1 lần, chống quét 2 lần đồng thời).
 */
package com.ticketbooking.ticket;
