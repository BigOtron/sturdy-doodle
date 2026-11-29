package dev.shermuhammad.ioc.beans.concrete;

import dev.shermuhammad.ioc.beans.Command;
import dev.shermuhammad.ioc.beans.CommandManager;
import org.springframework.beans.factory.annotation.Lookup;
import org.springframework.stereotype.Component;

/** A concrete class with a concrete lookup method. The body only runs if Spring didn't override it. */
@Component
public class ConcreteLookupCommandManager implements CommandManager {

    @Override
    public String process(Object state) {
        Command command = createCommand();
        command.setState(state);
        return command.execute();
    }

    @Lookup
    protected Command createCommand() {
        throw new UnsupportedOperationException("createCommand() was not overridden by Spring");
    }
}
