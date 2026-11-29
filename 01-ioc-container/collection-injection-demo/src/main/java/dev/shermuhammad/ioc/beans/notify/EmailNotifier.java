package dev.shermuhammad.ioc.beans.notify;

import org.springframework.core.annotation.Order;

@Order(2)
public class EmailNotifier implements Notifier {
    @Override
    public String channel() { return "email"; }

    @Override
    public String toString() { return channel(); }
}
