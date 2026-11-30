package dev.shermuhammad.ioc.web.beans;

import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.SessionScope;

/** A session-scoped bean, to show what a background thread can't reach. */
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
