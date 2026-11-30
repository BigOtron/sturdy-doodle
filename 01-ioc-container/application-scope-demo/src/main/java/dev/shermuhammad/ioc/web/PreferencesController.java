package dev.shermuhammad.ioc.web;

import dev.shermuhammad.ioc.web.beans.AppPreferences;
import dev.shermuhammad.ioc.web.beans.PreferencesService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
public class PreferencesController {

    private final AppPreferences preferences;   // the singleton proxy
    private final PreferencesService service;

    public PreferencesController(AppPreferences preferences, PreferencesService service) {
        this.preferences = preferences;
        this.service = service;
    }

    @GetMapping("/ping")
    public String ping() {
        return "pong";
    }

    @GetMapping("/prefs")
    public Map<String, Object> prefs(HttpServletRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("controllerSees", preferences.describe());
        body.put("serviceSees", service.current());
        body.put("session", request.getSession(false) == null ? "none" : "created");
        return body;
    }

    @GetMapping("/prefs/theme")
    public String theme(@RequestParam("value") String value) {
        preferences.setTheme(value);
        return preferences.describe();
    }
}
