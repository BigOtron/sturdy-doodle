package dev.shermuhammad.ioc.beans.provider;

import dev.shermuhammad.ioc.beans.Command;
import dev.shermuhammad.ioc.beans.CommandManager;
import org.springframework.beans.factory.ObjectProvider;

/** Plain concrete class. Registered from a @Bean method in ProviderConfig, no annotations here. */
public class ProviderCommandManager implements CommandManager {

    private final ObjectProvider<Command> commands;

    public ProviderCommandManager(ObjectProvider<Command> commands) {
        this.commands = commands;
    }

    @Override
    public String process(Object state) {
        Command command = commands.getObject();
        command.setState(state);
        return command.execute();
    }
}
