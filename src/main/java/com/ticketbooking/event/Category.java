package com.ticketbooking.event;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Dữ liệu tham chiếu, nạp sẵn bằng migration V3. Không có API thêm/sửa. */
@Entity 
@Table(name = "categories")
public class Category {
    @Id 
    private Short id; // SMALLINT ↔ Short. Dùng Integer thì Hibernate validate báo lỗi

    @Column(nullable = false, unique = true, length = 30)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;
    
    protected Category() {}

    public Short getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
}
