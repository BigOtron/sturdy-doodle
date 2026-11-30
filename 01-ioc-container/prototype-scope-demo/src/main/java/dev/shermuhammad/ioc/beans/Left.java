package dev.shermuhammad.ioc.beans;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/** One half of a prototype cycle, wired by setter. */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class Left {

    private Right right;

    @Autowired
    public void setRight(Right right) {
        this.right = right;
    }

    public Right right() {
        return right;
    }
}
