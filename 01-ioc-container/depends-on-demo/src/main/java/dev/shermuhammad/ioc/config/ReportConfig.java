package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.db.SchemaMigrator;
import dev.shermuhammad.ioc.beans.db.SeedData;
import dev.shermuhammad.ioc.beans.report.ReportService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;

@Configuration
public class ReportConfig {

    // Declared first on purpose: without @DependsOn it would be created first.
    @Bean
    @DependsOn({"schemaMigrator", "seedData"})
    public ReportService reportService() {
        return new ReportService();
    }

    @Bean
    public SeedData seedData() {
        return new SeedData();
    }

    @Bean
    public SchemaMigrator schemaMigrator() {
        return new SchemaMigrator();
    }
}
