package com.ramyelbanna.juzoor.engine.mvvm;

/**
 * Juzoor 4.5.0 — immutable result of one background engine task.
 *
 * <p>Instances are published on the main thread by {@link TaskViewModel}, so
 * the UI only ever reads finished values and never touches a worker thread.</p>
 */
public final class TaskResult {

    public final String id;
    public final String output;
    public final boolean running;
    public final Throwable error;
    public final long millis;

    private TaskResult(String id, String output, boolean running, Throwable error, long millis) {
        this.id = id;
        this.output = output;
        this.running = running;
        this.error = error;
        this.millis = millis;
    }

    public static TaskResult running(String id) {
        return new TaskResult(id, null, true, null, 0L);
    }

    public static TaskResult done(String id, String output, long millis) {
        return new TaskResult(id, output, false, null, millis);
    }

    public static TaskResult failed(String id, Throwable error, long millis) {
        return new TaskResult(id, null, false, error, millis);
    }

    public boolean isRunning() {
        return running;
    }
}
