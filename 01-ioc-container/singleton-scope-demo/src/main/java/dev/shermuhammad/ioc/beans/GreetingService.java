package dev.shermuhammad.ioc.beans;

/**
 * A singleton with mutable per-request state: the classic thread-safety bug.
 * The hook lets the demo pause between "set" and "read" to force the interleaving.
 */
public class GreetingService {

    private String currentUser; // shared by every thread that uses this bean

    public String greet(String user, Runnable betweenSetAndRead) {
        currentUser = user;
        betweenSetAndRead.run();
        return "Hello, " + currentUser;
    }

    /** The fix: keep per-call state on the stack. */
    public String greetSafely(String user, Runnable betweenSetAndRead) {
        String localUser = user;
        betweenSetAndRead.run();
        return "Hello, " + localUser;
    }
}
