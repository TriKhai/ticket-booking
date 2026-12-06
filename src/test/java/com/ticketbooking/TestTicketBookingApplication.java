package com.ticketbooking;

import org.springframework.boot.SpringApplication;

public class TestTicketBookingApplication {

	public static void main(String[] args) {
		SpringApplication.from(TicketBookingApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
