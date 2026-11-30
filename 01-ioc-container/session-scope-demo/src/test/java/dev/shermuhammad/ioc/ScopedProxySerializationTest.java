package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.web.SessionScopeApplication;
import dev.shermuhammad.ioc.web.beans.SessionNote;
import dev.shermuhammad.ioc.web.beans.UserPreferences;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.NotSerializableException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** What happens when a session (or something in it) holding scoped beans is serialized. */
@SpringBootTest(classes = SessionScopeApplication.class)
class ScopedProxySerializationTest {

    @Autowired
    UserPreferences preferences;      // proxy

    @Autowired
    SessionNote note;

    @Autowired
    ConfigurableApplicationContext ctx;                 // proxy of a class that is not Serializable

    @AfterEach
    void unbind() {
        RequestContextHolder.resetRequestAttributes();
    }

    private static MockHttpSession bindNewSession() {
        var session = new MockHttpSession();
        var request = new MockHttpServletRequest();
        request.setSession(session);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        return session;
    }

    @Test
    void aDeserializedProxyReconnectsToTheCurrentSessionsTargetByName() throws Exception {
        bindNewSession();
        String inA = preferences.label();

        UserPreferences copy = roundTrip(preferences);
        assertNotSame(preferences, copy, "a new proxy object ...");
        assertEquals(inA, copy.label(), "... that looks up 'scopedTarget.userPreferences' again");

        bindNewSession();
        assertEquals(preferences.label(), copy.label(), "it follows whichever session is bound now");
    }

    @Test
    void theProxyIsSerializableEvenWhenTheBeanClassIsNot() throws Exception {
        bindNewSession();
        note.setText("hi");

        assertFalse(Serializable.class.isAssignableFrom(SessionNote.class));
        assertInstanceOf(Serializable.class, note, "the generated proxy class implements Serializable itself");
        SessionNote copy = roundTrip(note);
        assertEquals("hi", copy.getText(), "the copy reconnects to the current session's target");
    }

    @Test
    void theProxyFindsItsBeanFactoryAgainThroughTheSerializationId() {
        assertEquals(ctx.getId(), ((DefaultListableBeanFactory) ctx.getBeanFactory()).getSerializationId());
    }

    @Test
    void theSessionAttributeItselfMustBeSerializable() throws Exception {
        MockHttpSession session = bindNewSession();
        preferences.setTheme("dark");
        note.setText("hi");

        UserPreferences target = (UserPreferences) roundTrip(session.getAttribute("scopedTarget.userPreferences"));
        assertEquals("dark", target.getTheme());
        assertThrows(NotSerializableException.class, () -> roundTrip(session.getAttribute("scopedTarget.sessionNote")));
    }

    @SuppressWarnings("unchecked")
    static <T> T roundTrip(Object o) throws Exception {
        var bytes = new ByteArrayOutputStream();
        try (var out = new ObjectOutputStream(bytes)) {
            out.writeObject(o);
        }
        try (var in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            return (T) in.readObject();
        }
    }
}
