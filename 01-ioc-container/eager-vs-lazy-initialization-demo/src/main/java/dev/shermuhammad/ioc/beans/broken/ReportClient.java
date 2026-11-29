package dev.shermuhammad.ioc.beans.broken;

import dev.shermuhammad.ioc.Log;
import org.springframework.beans.factory.annotation.Value;

/** A bean that is broken by configuration: it refuses to start without a URL. */
public class ReportClient {
    public ReportClient(@Value("${report.url:}") String url) {
        Log.event("ReportClient(url=\"" + url + "\") called");
        if (url.isBlank()) {
            throw new IllegalStateException("report.url is not set");
        }
    }
}
