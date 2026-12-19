package com.appointment.booking;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Точка входа. @SpringBootApplication = @Configuration + @EnableAutoConfiguration + @ComponentScan:
 * Spring найдёт все @Controller/@Service/@Repository внутри пакета com.appointment.booking.
 */
@SpringBootApplication
@ConfigurationPropertiesScan // находит record-ы с @ConfigurationProperties в пакете config
public class AppointmentBookingApplication {

    public static void main(String[] args) {
        SpringApplication.run(AppointmentBookingApplication.class, args);
    }
}
