package dev.shermuhammad.ioc.config;

import dev.shermuhammad.ioc.beans.Command;
import dev.shermuhammad.ioc.beans.provider.JakartaProviderCommandManager;
import dev.shermuhammad.ioc.beans.provider.ProviderCommandManager;
import jakarta.inject.Provider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Both managers come from @Bean methods: this is where @Lookup can't help and providers can. */
@Configuration
public class ProviderConfig {

    @Bean
    public ProviderCommandManager providerManager(ObjectProvider<Command> commands) {
        return new ProviderCommandManager(commands);
    }

    @Bean
    public JakartaProviderCommandManager jakartaManager(Provider<Command> commands) {
        return new JakartaProviderCommandManager(commands);
    }
}
