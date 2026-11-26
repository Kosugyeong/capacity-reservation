package io.github.kosugyeong.reservation;

import org.springframework.boot.SpringApplication;

public class TestCapacityReservationApplication {

	public static void main(String[] args) {
		SpringApplication.from(CapacityReservationApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
