package dev.shermuhammad.ioc.beans.notify;

public class PushNotifier implements Notifier {
    @Override
    public String channel() { return "push"; }

    @Override
    public String toString() { return channel(); }
}
