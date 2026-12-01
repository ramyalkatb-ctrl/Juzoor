package com.ramyelbanna.juzoor.engine.mvvm;

import android.content.Context;

import com.ramyelbanna.juzoor.engine.PremiumToolkit;
import com.ramyelbanna.juzoor.engine.ProToolkit;

import java.io.File;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Juzoor 4.5.0 — the single place that runs an engine off the main thread.
 *
 * <p>The repository owns one daemon executor.  It never keeps a reference to
 * an Activity: callers hand it an application context and a plain {@link File},
 * which is exactly the discipline MVVM asks for and what keeps the process
 * free of leaked windows.</p>
 */
public final class TaskRepository {

    private static final TaskRepository INSTANCE = new TaskRepository();

    private final ExecutorService io = Executors.newFixedThreadPool(2, new java.util.concurrent.ThreadFactory() {
        @Override
        public Thread newThread(Runnable runnable) {
            Thread t = new Thread(runnable, "juzoor-io");
            t.setDaemon(true);
            return t;
        }
    });

    private TaskRepository() {
    }

    public static TaskRepository get() {
        return INSTANCE;
    }

    /** Runs a premium tool (4.3.0 suite or 4.5.0 reversing suite). */
    public TaskResult runTool(Context appContext, String id, File input) {
        long start = System.currentTimeMillis();
        try {
            String report = isPro(id)
                    ? ProToolkit.run(appContext, id, input)
                    : PremiumToolkit.run(appContext, id, input);
            return TaskResult.done(id, report, System.currentTimeMillis() - start);
        } catch (Throwable t) {
            return TaskResult.failed(id, t, System.currentTimeMillis() - start);
        }
    }

    /** Submits any callable and blocks the worker, never the caller. */
    public <T> T submit(Callable<T> work) throws Exception {
        return io.submit(work).get();
    }

    private static boolean isPro(String id) {
        if (id == null) return false;
        for (String pro : ProToolkit.IDS) {
            if (pro.equals(id)) return true;
        }
        return false;
    }
}
