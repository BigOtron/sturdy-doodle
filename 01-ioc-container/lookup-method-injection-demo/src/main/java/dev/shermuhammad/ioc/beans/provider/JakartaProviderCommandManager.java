package dev.shermuhammad.ioc.beans.provider;

import dev.shermuhammad.ioc.beans.Command;
import dev.shermuhammad.ioc.beans.CommandManager;
import jakarta.inject.Provider;

/** Same idea with the JSR-330 type: no Spring import at all. */
public class JakartaProviderCommandManager implements CommandManager {

    private final Provider<Command> commands;

    public JakartaProviderCommandManager(Provider<Command> commands) {
        this.commands = commands;
    }

    @Override
    public String process(Object state) {
        Command command = commands.get();
        command.setState(state);
        return command.execute();
    }
}
