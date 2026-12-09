package com.ticketbooking.ticket;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Size;

/** Secret ký mã vé – KHÁC JWT secret: lộ 1 cái không kéo theo cái kia. */
@Validated
@ConfigurationProperties(prefix = "app.ticket")
record TicketProperties(@Size(min = 32, message = "app.ticket.signing-secret phải >= 32 ký tự") String signingSecret) {
}