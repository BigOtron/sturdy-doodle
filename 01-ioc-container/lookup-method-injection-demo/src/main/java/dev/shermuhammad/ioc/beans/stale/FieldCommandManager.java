package dev.shermuhammad.ioc.beans.stale;

import dev.shermuhammad.ioc.beans.Command;
import dev.shermuhammad.ioc.beans.CommandManager;
import org.springframework.stereotype.Component;

/** A singleton that gets its prototype Command once, through the constructor. */
@Component
public class FieldCommandManager implements CommandManager {

    private final Command command;

    public FieldCommandManager(Command command) {
        this.command = command;
    }

    @Override
    public String process(Object state) {
        command.setState(state);
        return command.execute();
    }
}
