package com.ticketbooking.user;

import com.ticketbooking.common.error.BusinessException;
import com.ticketbooking.common.error.ErrorCode;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Controller không gọi repository trực tiếp: mọi truy cập dữ liệu đi qua service. */
@Service
class UserService {

    private final UserRepository users;

    UserService(UserRepository users) {
        this.users = users;
    }

    @Transactional(readOnly = true)
    UserResponse profile(UUID userId) {
        return users.findById(userId)
                .map(UserResponse::from)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
    }

    @Transactional
    UserResponse updateProfile(UUID userId, String fullName) {
        User user = users.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        user.rename(fullName);
        return UserResponse.from(user);
    }
}
