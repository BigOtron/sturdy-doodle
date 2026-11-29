package dev.shermuhammad.ioc.beans.aware;

import dev.shermuhammad.ioc.beans.Command;
import dev.shermuhammad.ioc.beans.CommandManager;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.stereotype.Component;

/** Works, but the business class now depends on the Spring API and does its own lookup. */
@Component
public class AwareCommandManager implements CommandManager, ApplicationContextAware {

    private ApplicationContext applicationContext;

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    @Override
    public String process(Object state) {
        Command command = applicationContext.getBean(Command.class);
        command.setState(state);
        return command.execute();
    }
}
