package com.internhub.internships;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class InternshipConfiguration {
    @Bean
    Clock internshipClock(@Value("${internhub.business-zone:Europe/Sarajevo}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }
}
