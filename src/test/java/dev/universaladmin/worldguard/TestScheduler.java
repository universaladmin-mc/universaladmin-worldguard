package dev.universaladmin.worldguard;

import dev.universaladmin.scheduler.TaskScheduler;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Does everything at once and says on which thread it would have been; what is asked in the background can be held back. */
public final class TestScheduler implements TaskScheduler {

    /** Whether the code running now would be on the main thread. */
    public boolean mainThread = true;
    public boolean holdBack;
    private final Deque<Runnable> held = new ArrayDeque<>();

    @Override
    public <T> CompletableFuture<T> supplyAsync(Supplier<T> task) {
        CompletableFuture<T> future = new CompletableFuture<>();
        Runnable run = () -> on(false, () -> {
            try {
                future.complete(task.get());
            } catch (RuntimeException e) {
                future.completeExceptionally(e);
            }
        });
        if (holdBack) {
            held.add(run);
        } else {
            run.run();
        }
        return future;
    }

    /** Does what was held back. */
    public void finish() {
        while (!held.isEmpty()) {
            held.poll().run();
        }
    }

    @Override
    public CompletableFuture<Void> runAsync(Runnable task) {
        return supplyAsync(() -> {
            task.run();
            return null;
        });
    }

    @Override
    public void runOnMainThread(Runnable task) {
        on(true, task);
    }

    private void on(boolean main, Runnable task) {
        boolean before = mainThread;
        mainThread = main;
        try {
            task.run();
        } finally {
            mainThread = before;
        }
    }

    @Override
    public void close() {
    }
}
