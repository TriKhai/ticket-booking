package com.ticketbooking.event;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity 
@Table(name = "venues")
public class Venue {
    @Id 
    private UUID id;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(nullable = false, length = 300)
    private String address;

    @Column(nullable = false, length = 100)
    private String city;

    private Integer capacity;   // cột cho phép NULL nên dùng Integer, không dùng int 

    /** false = đã ẩn: không hiện ở API công khai, không chọn được cho sự kiện MỚI. Sự kiện cũ vẫn giữ. */
    @Column(nullable = false)
    private boolean active;

    protected Venue() {}

    Venue(String name, String address, String city, Integer capacity) {
        this.id = UUID.randomUUID();
        this.active = true;
        update(name, address, city, capacity);
    }

    void update(String name, String address, String city, Integer capacity) {
        this.name = name;
        this.address = address;
        this.city = city;
        this.capacity = capacity;
    }

    void setActive(boolean active) {
        this.active = active;
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public String getAddress() { return address; }
    public String getCity() { return city; }
    public Integer getCapacity() { return capacity; }
    public boolean isActive() { return active; }

}
