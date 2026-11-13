package com.creactiva.iatutoreduadmin.operations.adapter.config;

import com.creactiva.iatutoreduadmin.operations.application.TutoringSettings;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;

@Configuration
public class TutoringConfiguration {
    @Bean
    TutoringSettings tutoringSettings(@Value("${app.tutoring.price-per-minute}") BigDecimal pricePerMinute,
                                      @Value("${app.tutoring.max-duration-minutes}") int maxDurationMinutes) {
        return new TutoringSettings(pricePerMinute, maxDurationMinutes);
    }
}
