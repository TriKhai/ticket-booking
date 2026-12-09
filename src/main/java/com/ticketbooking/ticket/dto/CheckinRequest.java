package com.ticketbooking.ticket.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** eventId: cổng đang soát cho sự kiện nào – vé của sự kiện khác bị từ chối. */
public record CheckinRequest(@NotNull UUID eventId, @NotBlank @Size(max = 64) String code) {}