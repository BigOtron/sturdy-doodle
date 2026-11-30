package dev.shermuhammad.ioc.web.beans;

import org.springframework.stereotype.Service;

/** A singleton service that injects the application-scoped bean (really: its proxy). */
@Service
public class PreferencesService {

    private final AppPreferences preferences;

    public PreferencesService(AppPreferences preferences) {
        this.preferences = preferences;
    }

    public String current() {
        return preferences.describe();
    }
}
