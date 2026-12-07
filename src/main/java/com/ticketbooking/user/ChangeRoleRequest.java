package com.ticketbooking.user;

import jakarta.validation.constraints.NotNull;

record ChangeRoleRequest (@NotNull Role role) {
    
}
