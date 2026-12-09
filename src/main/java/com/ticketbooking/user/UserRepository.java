package com.ticketbooking.user;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** JpaSpecificationExecutor: lọc động cho admin tìm user và organizer tìm STAFF (UserSpecifications). */
public interface UserRepository extends JpaRepository<User, UUID>, JpaSpecificationExecutor<User> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    /**
     * Tăng NGUYÊN TỬ trong DB: 2 lần đăng nhập cùng lúc cho ra 2 version khác nhau.
     * Câu UPDATE giữ khoá dòng tới hết transaction, nên findTokenVersion ngay sau đó đọc đúng giá trị của mình.
     */
    @Modifying
    @Query("update User u set u.tokenVersion = u.tokenVersion + 1 where u.id = :id")
    int incrementTokenVersion(UUID id);

    @Query("select u.tokenVersion from User u where u.id = :id")
    int findTokenVersion(UUID id);

    @Query("select new com.ticketbooking.user.TokenState(u.tokenVersion, u.enabled) from User u where u.id = :id")
    Optional<TokenState> findTokenState(UUID id);
}
