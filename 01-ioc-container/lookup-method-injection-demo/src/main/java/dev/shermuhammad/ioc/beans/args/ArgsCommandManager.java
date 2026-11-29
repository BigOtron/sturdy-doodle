package dev.shermuhammad.ioc.beans.args;

import dev.shermuhammad.ioc.beans.Command;
import org.springframework.beans.factory.annotation.Lookup;
import org.springframework.stereotype.Component;

/** A lookup method with a parameter: the arguments are passed on to getBean(..). */
@Component
public abstract class ArgsCommandManager {

    public String process(String label, Object state) {
        Command command = createCommand(label);
        command.setState(state);
        return command.execute();
    }

    @Lookup
    protected abstract Command createCommand(String label);
}
