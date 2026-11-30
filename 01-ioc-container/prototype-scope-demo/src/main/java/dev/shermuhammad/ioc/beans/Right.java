package dev.shermuhammad.ioc.beans;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/** The other half of the prototype cycle, wired by setter. */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class Right {

    private Left left;

    @Autowired
    public void setLeft(Left left) {
        this.left = left;
    }

    public Left left() {
        return left;
    }
}
