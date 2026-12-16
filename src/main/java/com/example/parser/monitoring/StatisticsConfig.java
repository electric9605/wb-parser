package com.example.parser.monitoring;

import io.micrometer.core.instrument.binder.MeterBinder;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.springframework.context.annotation.*;

@Configuration
@Profile("perf")
public class StatisticsConfig {
    @Bean
    MeterBinder sqlStatements(EntityManagerFactory emf) {
        var stats = emf.unwrap(SessionFactory.class).getStatistics();
        return registry -> registry.gauge("parser.sql.prepared", stats, s -> s.getPrepareStatementCount());
    }
}
