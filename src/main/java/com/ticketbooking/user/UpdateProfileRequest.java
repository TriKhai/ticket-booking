package com.ticketbooking.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

record UpdateProfileRequest(@NotBlank @Size(max = 100) String fullName) {
}
