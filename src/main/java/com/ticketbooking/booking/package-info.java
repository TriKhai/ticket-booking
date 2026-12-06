/**
 * Mốc 3 – Giữ chỗ: trừ available_quantity bằng UPDATE có điều kiện (atomic), tạo booking HELD 10 phút,
 * Idempotency-Key chống tạo trùng, job nền nhả vé khi hết hạn. Đây là phần trọng tâm cần test đồng thời.
 */
package com.ticketbooking.booking;
