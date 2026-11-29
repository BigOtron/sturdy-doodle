package dev.shermuhammad.ioc.beans.notify;

public class SlackNotifier implements Notifier {
    @Override
    public String channel() { return "slack"; }

    @Override
    public String toString() { return channel(); }
}
