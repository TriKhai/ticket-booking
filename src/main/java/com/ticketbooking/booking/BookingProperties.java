package com.ticketbooking.booking;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** Đọc app.booking.* trong application.yml (hold-ttl → holdTtl, "10m" → Duration). */
@Validated
@ConfigurationProperties(prefix = "app.booking")
record BookingProperties(@NotNull Duration holdTtl, @Positive int maxTicketsPerUser) {}
