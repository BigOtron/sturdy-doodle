package dev.shermuhammad.ioc.beans.named;

import dev.shermuhammad.ioc.beans.Command;
import dev.shermuhammad.ioc.beans.CommandManager;
import org.springframework.beans.factory.annotation.Lookup;
import org.springframework.stereotype.Component;

/** Looks up the bean named "urgentCommand", whatever other Command beans exist. */
@Component
public abstract class NamedLookupCommandManager implements CommandManager {

    @Override
    public String process(Object state) {
        Command command = createCommand();
        command.setState(state);
        return command.execute();
    }

    @Lookup("urgentCommand")
    protected abstract Command createCommand();
}
