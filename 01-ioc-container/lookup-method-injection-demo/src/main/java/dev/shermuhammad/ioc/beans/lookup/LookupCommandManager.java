package dev.shermuhammad.ioc.beans.lookup;

import dev.shermuhammad.ioc.beans.Command;
import dev.shermuhammad.ioc.beans.CommandManager;
import org.springframework.beans.factory.annotation.Lookup;
import org.springframework.stereotype.Component;

/** Abstract, no Spring API except the annotation. Spring generates the subclass. */
@Component
public abstract class LookupCommandManager implements CommandManager {

    @Override
    public String process(Object state) {
        Command command = createCommand();
        command.setState(state);
        return command.execute();
    }

    @Lookup
    protected abstract Command createCommand();
}
