package dev.shermuhammad.ioc.beans;

/** A singleton that receives a prototype once, in its constructor. */
public class TaskRunner {

    private final Task task;

    public TaskRunner(Task task) {
        this.task = task;
    }

    public Task task() {
        return task;
    }
}
