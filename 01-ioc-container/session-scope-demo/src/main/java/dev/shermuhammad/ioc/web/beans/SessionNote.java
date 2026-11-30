package dev.shermuhammad.ioc.web.beans;

import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.SessionScope;

/** A session-scoped bean that forgot to implement Serializable. */
@Component
@SessionScope
public class SessionNote {

    private String text = "";

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }
}
