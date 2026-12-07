package com.ticketbooking.user;

import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;

@Service 
class UserAdminService {
    private final UserRepository users;
    private final ApplicationEventPublisher events;
    
    UserAdminService(UserRepository users, ApplicationEventPublisher events) {
        this.users = users;
        this.events = events;
    }

    @Transactional 
    UserResponse changeRole(UUID userId, Role newRole) {
        if (newRole == Role.ADMIN) {
            throw new BusinessException(ErrorCode.ROLE_NOT_ASSIGNABLE, "Không cấp quyền cho ADMIN qua API");
        }

        User user = users.findById(userId)
            .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        
        if (user.getRole() == Role.ADMIN) {
            throw new BusinessException(ErrorCode.ROLE_NOT_ASSIGNABLE, "Không đổi role của ADMIN qua API");
        }

        Role oldRole = user.getRole();
        if (oldRole != newRole) {
            user.changeRole(newRole);
            events.publishEvent(new UserRoleChanged(userId, oldRole, newRole));
        }

        return UserResponse.from(user);
    }
}
