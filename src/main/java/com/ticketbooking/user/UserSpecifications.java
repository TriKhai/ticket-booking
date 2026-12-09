package com.ticketbooking.user;

import com.ticketbooking.common.util.LikePatterns;
import org.hibernate.query.criteria.HibernateCriteriaBuilder;
import org.springframework.data.jpa.domain.Specification;

/**
 * Các điều kiện lọc user, ghép bằng Specification.allOf(...). Public để module event dùng
 * (organizer tìm STAFF để phân công) mà không phải viết lại câu truy vấn.
 */
public final class UserSpecifications {

    private UserSpecifications() {
    }

    /** Email HOẶC họ tên chứa từ khoá, không phân biệt hoa thường. % và _ trong từ khoá là ký tự thường. */
    public static Specification<User> emailOrNameContains(String q) {
        String pattern = LikePatterns.contains(q.trim());
        return (root, query, cb) -> {
            HibernateCriteriaBuilder hcb = (HibernateCriteriaBuilder) cb;
            return cb.or(hcb.ilike(root.get("email"), pattern, LikePatterns.ESCAPE),
                         hcb.ilike(root.get("fullName"), pattern, LikePatterns.ESCAPE));
        };
    }

    public static Specification<User> hasRole(Role role) {
        return (root, query, cb) -> cb.equal(root.get("role"), role);
    }

    public static Specification<User> isEnabled(boolean enabled) {
        return (root, query, cb) -> cb.equal(root.get("enabled"), enabled);
    }
}
