package dev.shermuhammad.ioc.web.beans;

import dev.shermuhammad.ioc.support.Events;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** A @Scheduled job: runs on the scheduler thread, with no HTTP request bound to it. */
@Component
public class NightlyJob {

    private final AppPreferences preferences;
    private final SessionNote note;

    public NightlyJob(AppPreferences preferences, SessionNote note) {
        this.preferences = preferences;
        this.note = note;
    }

    @Scheduled(initialDelayString = "${demo.job.initial-delay:PT2S}", fixedDelayString = "PT1H")
    public void run() {
        try {
            Events.record("job: application bean -> " + preferences.describe());
        } catch (RuntimeException ex) {
            Events.record("job: application bean -> " + ex.getClass().getSimpleName());
        }
        try {
            Events.record("job: session bean     -> '" + note.getText() + "'");
        } catch (RuntimeException ex) {
            Events.record("job: session bean     -> " + ex.getClass().getSimpleName());
        }
    }
}
