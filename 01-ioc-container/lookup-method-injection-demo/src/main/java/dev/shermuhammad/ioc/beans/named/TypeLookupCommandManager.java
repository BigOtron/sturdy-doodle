package dev.shermuhammad.ioc.beans.named;

import dev.shermuhammad.ioc.beans.Command;
import dev.shermuhammad.ioc.beans.CommandManager;
import org.springframework.beans.factory.annotation.Lookup;
import org.springframework.stereotype.Component;

/** Looks up by return type. With two Command beans that is ambiguous, but only when it's called. */
@Component
public abstract class TypeLookupCommandManager implements CommandManager {

    @Override
    public String process(Object state) {
        Command command = createCommand();
        command.setState(state);
        return command.execute();
    }

    @Lookup
    protected abstract Command createCommand();
}
