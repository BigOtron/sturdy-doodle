package dev.shermuhammad.ioc.web.beans;

import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.RequestScope;

import java.util.ArrayList;
import java.util.List;

/** The same unsynchronized ArrayList, but request-scoped: no two threads ever share an instance. */
@Component
@RequestScope
public class RequestCart {

    private final List<String> items = new ArrayList<>();

    public int addItems(String prefix, int n) {
        for (int i = 0; i < n; i++) {
            items.add(prefix + i);
        }
        return items.size();
    }
}
