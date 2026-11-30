package dev.shermuhammad.ioc.web;

import dev.shermuhammad.ioc.support.Events;
import jakarta.servlet.http.HttpSessionAttributeListener;
import jakarta.servlet.http.HttpSessionBindingEvent;
import jakarta.servlet.http.HttpSessionEvent;
import jakarta.servlet.http.HttpSessionListener;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * A servlet listener bean (Boot registers it with the embedded container) that records what the
 * container does with the session, so the output shows when Spring writes the scoped bean back.
 * MockMvc's MockHttpSession does not call these listeners; only the real Tomcat run does.
 */
@Component
public class SessionAttributeLog implements HttpSessionListener, HttpSessionAttributeListener {

    private static final String CALLBACK_PREFIX = ServletRequestAttributes.DESTRUCTION_CALLBACK_NAME_PREFIX;

    @Override
    public void sessionCreated(HttpSessionEvent se) {
        Events.record("session created " + shortId(se.getSession().getId()));
    }

    @Override
    public void sessionDestroyed(HttpSessionEvent se) {
        Events.record("session destroyed " + shortId(se.getSession().getId()));
    }

    @Override
    public void attributeAdded(HttpSessionBindingEvent e) {
        Events.record("  session.attributeAdded    " + shortName(e.getName()));
    }

    @Override
    public void attributeReplaced(HttpSessionBindingEvent e) {
        Events.record("  session.attributeReplaced " + shortName(e.getName()));
    }

    @Override
    public void attributeRemoved(HttpSessionBindingEvent e) {
        Events.record("  session.attributeRemoved  " + shortName(e.getName()));
    }

    static String shortName(String name) {
        return name.startsWith(CALLBACK_PREFIX) ? "...DESTRUCTION_CALLBACK." + name.substring(CALLBACK_PREFIX.length()) : name;
    }

    public static String shortId(String id) {
        return id.length() > 6 ? id.substring(0, 6) : id;
    }
}
