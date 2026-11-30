package dev.shermuhammad.ioc.web;

import dev.shermuhammad.ioc.web.beans.PreferencesService;
import dev.shermuhammad.ioc.web.beans.RequestCart;
import dev.shermuhammad.ioc.web.beans.UserPreferences;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PreferencesController {

    private final UserPreferences preferences;      // the singleton scoped proxy
    private final PreferencesService service;
    private final RequestCart cart;

    public PreferencesController(UserPreferences preferences, PreferencesService service, RequestCart cart) {
        this.preferences = preferences;
        this.service = service;
        this.cart = cart;
    }

    public record PrefsView(String controllerSees, String serviceSees, String session) {
    }

    /** Touches nothing session-scoped. */
    @GetMapping("/ping")
    String ping(HttpServletRequest request) {
        return "pong, session=" + sessionId(request);
    }

    @GetMapping("/prefs")
    PrefsView prefs(HttpServletRequest request) {
        return view(request);
    }

    @GetMapping("/prefs/theme")
    PrefsView theme(@RequestParam("value") String value, HttpServletRequest request) {
        preferences.setTheme(value);
        return view(request);
    }

    public record AddView(String thread, String result) {
    }

    @GetMapping("/prefs/add")
    AddView addToSessionList(@RequestParam("n") int n) {
        return add(() -> preferences.addItems(Thread.currentThread().getName(), n));
    }

    @GetMapping("/prefs/count")
    int count() {
        return preferences.itemCount();
    }

    @GetMapping("/cart/add")
    AddView addToRequestList(@RequestParam("n") int n) {
        return add(() -> cart.addItems(Thread.currentThread().getName(), n));
    }

    @GetMapping("/logout")
    String logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return "no session";
        }
        session.invalidate();
        return "invalidated";
    }

    @GetMapping("/prefs/expire")
    String expire(@RequestParam("seconds") int seconds, HttpServletRequest request) {
        request.getSession().setMaxInactiveInterval(seconds);
        return "maxInactiveInterval=" + seconds + "s";
    }

    private PrefsView view(HttpServletRequest request) {
        String seen = preferences.label() + " theme=" + preferences.getTheme();   // first call creates the session
        return new PrefsView(seen, service.describe(), sessionId(request));
    }

    private static AddView add(java.util.function.IntSupplier action) {
        String thread = Thread.currentThread().getName();
        try {
            return new AddView(thread, "size=" + action.getAsInt());
        } catch (RuntimeException ex) {
            return new AddView(thread, ex.getClass().getSimpleName());
        }
    }

    private static String sessionId(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session == null ? "none" : SessionAttributeLog.shortId(session.getId());
    }
}
