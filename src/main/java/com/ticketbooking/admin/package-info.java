/**
 * Màn tổng quan của admin: số liệu gộp từ nhiều module (user, event). Chỉ ĐỌC, bằng SQL thẳng (JdbcTemplate)
 * vì là báo cáo GROUP BY trên nhiều bảng – không cần entity, không ghi dữ liệu của module khác.
 */
package com.ticketbooking.admin;
