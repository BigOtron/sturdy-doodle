package dev.shermuhammad.ioc.beans;

/** A prototype bean. */
public class Task {

    private final int id = Ids.next(Task.class);

    public Task() {
        System.out.println("  new " + this);
    }

    @Override
    public String toString() {
        return "Task#" + id;
    }
}
