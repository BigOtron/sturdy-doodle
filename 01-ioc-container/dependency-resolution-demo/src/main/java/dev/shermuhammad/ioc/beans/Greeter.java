package dev.shermuhammad.ioc.beans;

// Registered by hand with constructor-argument *values* in its BeanDefinition (see App).
public class Greeter {
    private final String greeting;
    private final int times;
    private String suffix = "";

    public Greeter(String greeting, int times) {
        this.greeting = greeting;
        this.times = times;
        System.out.printf("  %-27s created%n", "Greeter(\"" + greeting + "\", " + times + ")");
    }

    public void setSuffix(String suffix) { this.suffix = suffix; }

    public String getGreeting() { return greeting; }
    public int getTimes() { return times; }

    public String greet() {
        return (greeting + suffix + " ").repeat(times).trim();
    }
}
