package io.github.kosugyeong.reservation;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class CapacityReservationApplication {

	public static void main(String[] args) {
		SpringApplication.run(CapacityReservationApplication.class, args);
	}

}
