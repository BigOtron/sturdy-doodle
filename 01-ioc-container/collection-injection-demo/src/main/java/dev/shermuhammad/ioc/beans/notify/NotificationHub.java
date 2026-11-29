package dev.shermuhammad.ioc.beans.notify;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;

/** Asks for "all Notifier beans" in every shape Spring supports. */
public class NotificationHub {
    public final List<Notifier> list;
    public final Notifier[] array;
    public final Set<Notifier> set;
    public final Map<String, Notifier> map;
    public final ObjectProvider<Notifier> provider;

    public NotificationHub(List<Notifier> list, Notifier[] array, Set<Notifier> set,
                           Map<String, Notifier> map, ObjectProvider<Notifier> provider) {
        this.list = list;
        this.array = array;
        this.set = set;
        this.map = map;
        this.provider = provider;
    }
}
