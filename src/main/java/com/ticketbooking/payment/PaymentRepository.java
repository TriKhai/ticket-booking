package com.ticketbooking.payment;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface PaymentRepository extends JpaRepository<Payment, UUID> {

    boolean existsByProviderAndProviderTxnId(String provider, String providerTxnId);

    /** Booking bị hoàn tiền → đánh dấu các khoản đã thu của nó là REFUNDED (chờ hoàn). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE payments SET status = 'REFUNDED' WHERE booking_id = :bookingId AND status = 'SUCCEEDED'",
            nativeQuery = true)
    int markRefunded(UUID bookingId);
}