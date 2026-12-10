package com.ticketbooking.user;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;
import com.ticketbooking.common.web.PageResponse;

@Service 
class UserAdminService {
    private final UserRepository users;
    private final ApplicationEventPublisher events;
    
    UserAdminService(UserRepository users, ApplicationEventPublisher events) {
        this.users = users;
        this.events = events;
    }

    /** Lọc động: tham số nào null/rỗng thì bỏ qua điều kiện đó. */
    @Transactional(readOnly = true)
    PageResponse<AdminUserResponse> search(String q, Role role, Boolean enabled, Pageable pageable) {
        List<Specification<User>> specs = new ArrayList<>();
        if (q != null && !q.isBlank()) specs.add(UserSpecifications.emailOrNameContains(q));
        if (role != null) specs.add(UserSpecifications.hasRole(role));
        if (enabled != null) specs.add(UserSpecifications.isEnabled(enabled));
        return PageResponse.from(users.findAll(Specification.allOf(specs), pageable).map(AdminUserResponse::from));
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

    /**
     * Khoá / mở khoá. Không khoá được ADMIN qua API (tránh admin tự khoá mình hoặc khoá lẫn nhau).
     * Khoá → module auth đá mọi phiên ngay (UserEnabledChanged). Mở khoá → user phải đăng nhập lại.
     */
    @Transactional
    AdminUserResponse setEnabled(UUID userId, boolean enabled) {
        User user = users.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        if (user.getRole() == Role.ADMIN) {
            throw new BusinessException(ErrorCode.USER_NOT_MODIFIABLE, "Không khoá tài khoản ADMIN qua API");
        }
        if (user.isEnabled() != enabled) {
            user.setEnabled(enabled);
            events.publishEvent(new UserEnabledChanged(userId, enabled));
        }
        return AdminUserResponse.from(user);
    }
}
