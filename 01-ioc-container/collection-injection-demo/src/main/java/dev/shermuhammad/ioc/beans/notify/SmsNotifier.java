package dev.shermuhammad.ioc.beans.notify;

import org.springframework.core.annotation.Order;

@Order(1)
public class SmsNotifier implements Notifier {
    @Override
    public String channel() { return "sms"; }

    @Override
    public String toString() { return channel(); }
}
