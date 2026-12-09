package com.ticketbooking.event;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Dữ liệu tham chiếu: 5 thể loại nạp bằng migration V3, admin thêm/sửa/ẩn qua /admin/categories. */
@Entity 
@Table(name = "categories")
public class Category {
    /** SMALLINT ↔ Short (dùng Integer thì Hibernate validate báo lỗi). Cột là IDENTITY từ V7. */
    @Id 
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Short id;

    /** Mã ổn định (CONCERT, SPORT...) – FE dùng trong URL lọc ?category=, nên KHÔNG cho sửa. */
    @Column(nullable = false, unique = true, length = 30, updatable = false)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false)
    private boolean active;
    
    protected Category() {}

    Category(String code, String name) {
        this.code = code;
        this.name = name;
        this.active = true;
    }

    void rename(String name) {
        this.name = name;
    }

    void setActive(boolean active) {
        this.active = active;
    }

    public Short getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public boolean isActive() { return active; }
}
