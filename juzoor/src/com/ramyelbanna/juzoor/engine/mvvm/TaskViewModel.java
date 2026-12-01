package com.ramyelbanna.juzoor.engine.mvvm;

import android.app.Application;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/**
 * 4.5.0 — MVVM view-model for the reversing tool screens.
 *
 * <p>Owns the observable state of a single tool run and dispatches the heavy
 * engine work to {@link TaskRepository}'s IO pool. All callbacks are marshalled
 * back onto the main thread before touching {@link MutableLiveData}, which keeps
 * the UI reactive and free of leaks: the executor is daemon-backed and shut down
 * with the view-model.</p>
 */
public class TaskViewModel extends AndroidViewModel {

    private final MutableLiveData<TaskResult> state = new MutableLiveData<>(null);
    private final ExecutorService ui = Executors.newSingleThreadExecutor(new ThreadFactory() {
        @Override
        public Thread newThread(@NonNull Runnable r) {
            Thread t = new Thread(r, "juzoor-vm-ui");
            t.setDaemon(true);
            return t;
        }
    });
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean cancelled;

    public TaskViewModel(@NonNull Application application) {
        super(application);
    }

    /** Observable result stream — running, done or failed. */
    public LiveData<TaskResult> getState() {
        return state;
    }

    /** True while a tool is in flight. */
    public boolean isBusy() {
        TaskResult current = state.getValue();
        return current != null && current.isRunning();
    }

    /**
     * Runs a tool off the UI thread. The id is a {@code ProToolkit.IDS} or
     * {@code PremiumToolkit.IDS} entry; the input may be null for tools that
     * synthesise their own data.
     */
    public void run(final String id, final File input) {
        if (isBusy()) {
            return;
        }
        cancelled = false;
        final Context app = getApplication().getApplicationContext();
        state.setValue(TaskResult.running(id));
        final long started = System.currentTimeMillis();
        ui.execute(new Runnable() {
            @Override
            public void run() {
                TaskResult result;
                try {
                    result = TaskRepository.get().runTool(app, id, input);
                } catch (Throwable t) {
                    result = TaskResult.failed(id, t, System.currentTimeMillis() - started);
                }
                final TaskResult finalResult = result;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!cancelled) {
                            state.setValue(finalResult);
                        }
                    }
                });
            }
        });
    }

    /** Marks the current run as abandoned so late results are dropped. */
    public void cancel() {
        cancelled = true;
        TaskResult current = state.getValue();
        if (current != null && current.isRunning()) {
            state.setValue(null);
        }
    }

    @Override
    protected void onCleared() {
        cancelled = true;
        ui.shutdownNow();
        super.onCleared();
    }
}
