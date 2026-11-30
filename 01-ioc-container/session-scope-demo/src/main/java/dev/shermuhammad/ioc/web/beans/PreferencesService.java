package dev.shermuhammad.ioc.web.beans;

import org.springframework.stereotype.Service;

/** A singleton that injects the session-scoped UserPreferences (really: the scoped proxy). */
@Service
public class PreferencesService {

    private final UserPreferences preferences;

    public PreferencesService(UserPreferences preferences) {
        this.preferences = preferences;
    }

    public String describe() {
        return preferences.label() + " theme=" + preferences.getTheme();
    }
}
