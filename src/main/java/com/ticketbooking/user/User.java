package com.ticketbooking.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "users")
public class User {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Column(nullable = false)
    private boolean enabled;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /**
     * updatable = false: Hibernate KHÔNG BAO GIỜ ghi cột này khi flush entity.
     * Chỉ UserRepository.incrementTokenVersion (UPDATE nguyên tử) được đổi nó.
     * Không có getter: giá trị trong entity có thể đã cũ, muốn đọc thì hỏi DB (findTokenVersion).
     */
    @Column(name = "token_version", nullable = false, updatable = false)
    private int tokenVersion;

    protected User() {
    }

    private User(String email, String passwordHash, String fullName, Role role) {
        this.id = UUID.randomUUID();
        this.email = normalizeEmail(email);
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.role = role;
        this.enabled = true;
    }

    /** Đăng ký công khai luôn là CUSTOMER – role không bao giờ lấy từ request. */
    public static User newCustomer(String email, String passwordHash, String fullName) {
        return new User(email, passwordHash, fullName, Role.CUSTOMER);
    }

    public static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
    
    /** Đổi role. Quy tắc "được đổi sang role nào" nằm ở UserAdminService. */
    public void changeRole(Role newRole) {
        this.role = Objects.requireNonNull(newRole);
    }
    
    /** Chỉ dùng cho AdminBootstrap. API công khai không bao giờ tạo được ADMIN. */
    public static User newAdmin(String email, String passwordHash, String fullName) {
        return new User(email, passwordHash, fullName, Role.ADMIN);
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getFullName() {
        return fullName;
    }

    public Role getRole() {
        return role;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
