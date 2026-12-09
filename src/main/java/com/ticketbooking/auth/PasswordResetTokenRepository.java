package com.ticketbooking.auth;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, UUID> {

    /** Khoá dòng: 2 request dùng cùng 1 link cùng lúc thì chỉ 1 request đổi được mật khẩu. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from PasswordResetToken t where t.tokenHash = :hash")
    Optional<PasswordResetToken> findByTokenHashForUpdate(String hash);

    /** Xin link mới → link cũ chưa dùng mất hiệu lực (chỉ link gửi gần nhất dùng được). */
    @Modifying
    @Query("delete from PasswordResetToken t where t.userId = :userId and t.usedAt is null")
    int deleteUnusedForUser(UUID userId);
}
