package dev.shermuhammad.ioc.web.beans;

import dev.shermuhammad.ioc.support.Events;
import dev.shermuhammad.ioc.support.Ids;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.SessionScope;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/** The docs' example: one instance per HttpSession, behind a CGLIB scoped proxy. */
@Component
@SessionScope
public class UserPreferences implements Serializable {

    private final int id = Ids.next(UserPreferences.class);
    private String theme = "light";
    private final List<String> items = new ArrayList<>();   // deliberately not thread-safe

    public UserPreferences() {
        Events.record("new " + label());
    }

    @PostConstruct
    void init() {
        Events.record("@PostConstruct " + label());
    }

    @PreDestroy
    void destroy() {
        Events.record("@PreDestroy " + label() + " theme=" + theme);
    }

    public String label() {
        return "UserPreferences#" + id;
    }

    public String getTheme() {
        return theme;
    }

    public void setTheme(String theme) {
        this.theme = theme;
    }

    /** One proxy call, then n unsynchronized ArrayList.add calls on the shared target. */
    public int addItems(String prefix, int n) {
        for (int i = 0; i < n; i++) {
            items.add(prefix + i);
        }
        return items.size();
    }

    public int itemCount() {
        return items.size();
    }
}
