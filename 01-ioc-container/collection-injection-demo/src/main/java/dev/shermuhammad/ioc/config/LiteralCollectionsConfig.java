package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.literal.Database;
import dev.shermuhammad.ioc.beans.literal.ServerSettings;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Collections whose contents you write yourself: plain Java inside a @Bean method. */
@Configuration
public class LiteralCollectionsConfig {
    @Bean
    public Database myDataSource() {
        return new Database();
    }

    @Bean
    public ServerSettings serverSettings(Database myDataSource) {
        Properties adminEmails = new Properties();
        adminEmails.setProperty("administrator", "administrator@example.org");
        adminEmails.setProperty("support", "support@example.org");
        adminEmails.setProperty("development", "development@example.org");

        List<Object> someList = List.of("a list element followed by a reference", myDataSource);

        Map<String, Object> someMap = new LinkedHashMap<>();   // keeps insertion order
        someMap.put("an entry", "just some string");
        someMap.put("a ref", myDataSource);

        Set<Object> someSet = new LinkedHashSet<>();
        someSet.add("just some string");
        someSet.add(myDataSource);

        return new ServerSettings(adminEmails, someList, someMap, someSet);
    }
}
