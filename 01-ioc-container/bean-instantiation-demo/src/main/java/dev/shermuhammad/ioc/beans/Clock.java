package dev.shermuhammad.ioc.beans;

// No @Component: this bean is made by a @Bean method in ClockConfig.
public class Clock {
    private final String zone;

    public Clock(String zone) {
        this.zone = zone;
    }

    public String getZone() {
        return zone;
    }
}
