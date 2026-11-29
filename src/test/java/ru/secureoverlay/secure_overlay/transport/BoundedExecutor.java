package ru.secureoverlay.secure_overlay.transport;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class BoundedExecutorTest {

    @Test
    void shouldRejectWhenWorkersAndQueueAreFull()
            throws Exception {

        BoundedExecutor executor =
                new BoundedExecutor(
                        2,
                        2
                );


        CountDownLatch started =
                new CountDownLatch(2);

        CountDownLatch release =
                new CountDownLatch(1);


        Runnable blockingTask = () -> {

            started.countDown();

            try {

                release.await(
                        5,
                        TimeUnit.SECONDS
                );

            } catch (InterruptedException e) {

                Thread.currentThread()
                        .interrupt();
            }
        };


        assertTrue(
                executor.tryExecute(
                        blockingTask
                )
        );

        assertTrue(
                executor.tryExecute(
                        blockingTask
                )
        );


        assertTrue(
                started.await(
                        2,
                        TimeUnit.SECONDS
                )
        );


        /*
         * Два worker заняты.
         * Следующие две задачи занимают очередь.
         */

        assertTrue(
                executor.tryExecute(
                        () -> {
                        }
                )
        );

        assertTrue(
                executor.tryExecute(
                        () -> {
                        }
                )
        );


        assertEquals(
                2,
                executor.queuedCount()
        );


        /*
         * Workers заняты,
         * очередь заполнена.
         *
         * Пятая задача должна быть
         * отклонена без исключения наружу.
         */

        assertFalse(
                executor.tryExecute(
                        () -> {
                        }
                )
        );


        /*
         * Сам executor при этом
         * остаётся жив.
         */

        assertFalse(
                executor.isShutdown()
        );


        release.countDown();

        executor.close();
    }


    @Test
    void shouldRejectInvalidConfiguration() {

        assertThrows(
                IllegalArgumentException.class,
                () ->
                        new BoundedExecutor(
                                0,
                                10
                        )
        );


        assertThrows(
                IllegalArgumentException.class,
                () ->
                        new BoundedExecutor(
                                4,
                                0
                        )
        );
    }
}