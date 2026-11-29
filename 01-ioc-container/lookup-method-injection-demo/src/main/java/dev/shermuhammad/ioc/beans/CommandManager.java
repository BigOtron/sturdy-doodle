package dev.shermuhammad.ioc.beans;

/** What every variant in this module offers: process some state with a Command. */
public interface CommandManager {

    String process(Object state);
}
