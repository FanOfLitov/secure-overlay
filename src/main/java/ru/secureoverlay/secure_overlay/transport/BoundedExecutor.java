package ru.secureoverlay.secure_overlay.transport;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class BoundedExecutor
        implements AutoCloseable {

    private final ThreadPoolExecutor executor;

    public BoundedExecutor(int workers, int queueCapacity) {

        if (workers <= 0) {
            throw new IllegalArgumentException(
                    "workers must be > 0"
            );
        }

        if (queueCapacity <= 0) {
            throw new IllegalArgumentException(
                    "queueCapacity must be > 0"
            );
        }

        this.executor = new ThreadPoolExecutor(
                        workers,
                        workers,
                        0L,
                        TimeUnit.MILLISECONDS,
                        new ArrayBlockingQueue<>(
                                queueCapacity
                        ),
                        new ThreadPoolExecutor.AbortPolicy()
                );
    }


    public boolean tryExecute(Runnable task) {

        try {

            executor.execute(task);

            return true;

        } catch (RejectedExecutionException e) {

            return false;
        }
    }


    public int activeCount() {
        return executor.getActiveCount();
    }


    public int queuedCount() {
        return executor
                .getQueue()
                .size();
    }


    public boolean isShutdown() {
        return executor.isShutdown();
    }


    @Override
    public void close() {
        executor.shutdownNow();
    }
}