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

    protected Venue() {}

    Venue(String name, String address, String city, Integer capacity) {
        this.id = UUID.randomUUID();
        update(name, address, city, capacity);
    }

    void update(String name, String address, String city, Integer capacity) {
        this.name = name;
        this.address = address;
        this.city = city;
        this.capacity = capacity;
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public String getAddress() { return address; }
    public String getCity() { return city; }
    public Integer getCapacity() { return capacity; }

}
