package ru.secureoverlay.secure_overlay.experiment;

import ru.secureoverlay.secure_overlay.dht.Contact;
import ru.secureoverlay.secure_overlay.dht.RoutingTable;
import ru.secureoverlay.secure_overlay.identity.NodeId;
import ru.secureoverlay.secure_overlay.transport.TcpServer;
import ru.secureoverlay.secure_overlay.transport.TunnelRpcClient;
import ru.secureoverlay.secure_overlay.tunnel.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public class TunnelExperimentRunner {

    private static final int NORMAL_RUNS = 30;
    private static final int FAILURE_RUNS = 5;


    public static void main(String[] args)
            throws Exception {

        TunnelExperimentRunner runner =
                new TunnelExperimentRunner();

        List<TunnelMetric> metrics =
                runner.run();

        Path output =
                Path.of(
                        "experiments",
                        "tunnel-results.csv"
                );

        TunnelMetricsWriter.write(
                output,
                metrics
        );

        printSummary(
                metrics
        );

        System.out.println(
                "[EXPERIMENT] Results written to: "
                        + output.toAbsolutePath()
        );
    }


    public List<TunnelMetric> run()
            throws Exception {

        List<TunnelMetric> metrics =
                new ArrayList<>();


        /*
         * Первая группа:
         * 30 обычных передач.
         */
        for (int i = 1;
             i <= NORMAL_RUNS;
             i++) {

            metrics.add(
                    runNormal(
                            i,
                            13_000
                                    + i * 10
                    )
            );
        }


        /*
         * Вторая группа:
         * минимум 5 отказов relay.
         */
        for (int i = 1;
             i <= FAILURE_RUNS;
             i++) {

            metrics.add(
                    runFailure(
                            i,
                            15_000
                                    + i * 10
                    )
            );
        }


        return metrics;
    }


    private TunnelMetric runNormal(
            int run,
            int basePort
    ) throws Exception {

        ExperimentEnvironment env =
                createEnvironment(
                        basePort
                );


        try {

            env.start();


            TunnelClient client =
                    env.initiator.tunnels();


            TunnelBuildMetric buildMetric =
                    client.buildMeasured(
                            env.primaryRoute()
                    );


            long sendStart =
                    System.nanoTime();


            var ack =
                    client.send(
                            buildMetric.tunnel(),
                            (
                                    "NORMAL-MESSAGE-"
                                            + run
                            )
                                    .getBytes(
                                            StandardCharsets.UTF_8
                                    )
                    );


            long latency =
                    (
                            System.nanoTime()
                                    - sendStart
                    )
                            / 1_000_000;


            return new TunnelMetric(
                    run,
                    "normal",
                    ack.delivered(),
                    buildMetric.buildTimeMs(),
                    latency,
                    0
            );


        } finally {

            env.close();
        }
    }


    private TunnelMetric runFailure(
            int run,
            int basePort
    ) throws Exception {

        ExperimentEnvironment env =
                createEnvironment(
                        basePort
                );


        try {

            env.start();


            TunnelClient baseClient =
                    env.initiator.tunnels();


            ResilientTunnelClient client =
                    new ResilientTunnelClient(
                            baseClient,
                            env.primaryRoute(),
                            env.backupRoute()
                    );


            TunnelBuildMetric build =
                    client.connect();


            /*
             * Проверяем рабочий tunnel
             * до отказа.
             */
            ResilientSendResult first =
                    client.send(
                            (
                                    "BEFORE-FAILURE-"
                                            + run
                            )
                                    .getBytes(
                                            StandardCharsets.UTF_8
                                    )
                    );


            if (!first.delivered()) {

                return new TunnelMetric(
                        run,
                        "relay-failure",
                        false,
                        build.buildTimeMs(),
                        0,
                        0
                );
            }


            /*
             * Ломаем второй relay
             * активного туннеля.
             */
            env.primaryRelay2()
                    .stop();


            Thread.sleep(
                    100
            );


            long sendStart =
                    System.nanoTime();


            ResilientSendResult recovered =
                    client.send(
                            (
                                    "AFTER-FAILURE-"
                                            + run
                            )
                                    .getBytes(
                                            StandardCharsets.UTF_8
                                    )
                    );


            long totalLatency =
                    (
                            System.nanoTime()
                                    - sendStart
                    )
                            / 1_000_000;


            return new TunnelMetric(
                    run,
                    "relay-failure",
                    recovered.delivered(),
                    build.buildTimeMs(),
                    totalLatency,
                    recovered.recoveryTimeMs()
            );


        } finally {

            env.close();
        }
    }


    private ExperimentEnvironment createEnvironment(int basePort) {
        return new ExperimentEnvironment(basePort);
    }

    private static void printSummary(
            List<TunnelMetric> metrics
    ) {

        List<Long> normalLatency =
                metrics.stream()
                        .filter(
                                m ->
                                        m.scenario()
                                                .equals(
                                                        "normal"
                                                )
                        )
                        .map(
                                TunnelMetric
                                        ::endToEndLatencyMs
                        )
                        .toList();


        List<Long> buildTimes =
                metrics.stream()
                        .map(
                                TunnelMetric
                                        ::buildTimeMs
                        )
                        .toList();


        List<Long> recoveryTimes =
                metrics.stream()
                        .filter(
                                m ->
                                        m.scenario()
                                                .equals(
                                                        "relay-failure"
                                                )
                        )
                        .map(
                                TunnelMetric
                                        ::recoveryTimeMs
                        )
                        .toList();


        long delivered =
                metrics.stream()
                        .filter(
                                TunnelMetric::delivered
                        )
                        .count();


        System.out.println();
        System.out.println(
                "========== TUNNEL EXPERIMENT =========="
        );

        System.out.println(
                "Total observations: "
                        + metrics.size()
        );

        System.out.println(
                "Delivered: "
                        + delivered
                        + "/"
                        + metrics.size()
        );


        printStatistics(
                "Tunnel build",
                buildTimes
        );


        printStatistics(
                "E2E latency",
                normalLatency
        );


        printStatistics(
                "Recovery",
                recoveryTimes
        );


        System.out.println(
                "======================================="
        );
    }


    private static void printStatistics(
            String name,
            List<Long> values
    ) {

        if (values.isEmpty()) {
            return;
        }


        System.out.println();
        System.out.println(
                name + ":"
        );


        System.out.printf(
                "  mean   = %.2f ms%n",
                Statistics.mean(
                        values
                )
        );


        System.out.printf(
                "  median = %.2f ms%n",
                Statistics.median(
                        values
                )
        );


        System.out.println(
                "  min    = "
                        + Statistics.min(
                        values
                )
                        + " ms"
        );


        System.out.println(
                "  max    = "
                        + Statistics.max(
                        values
                )
                        + " ms"
        );


        /*
         * p95 выводим только при N >= 20.
         */
        if (values.size() >= 20) {

            System.out.println(
                    "  p95    = "
                            + Statistics
                            .percentile95(
                                    values
                            )
                            + " ms"
            );
        }
    }


    /*
     * Вспомогательный класс одного
     * экспериментального стенда.
     */
    private static class ExperimentEnvironment implements AutoCloseable {
        private final ru.secureoverlay.secure_overlay.node.OverlayNode initiator;
        private final List<ru.secureoverlay.secure_overlay.node.OverlayNode> nodes;
        ExperimentEnvironment(int basePort) {
            try {
                var root=java.nio.file.Path.of("experiments","node-state");
                java.nio.file.Files.createDirectories(root);
                var state=java.nio.file.Files.createTempDirectory(root,"tunnel-");
                nodes=new ArrayList<>();
                for(int i=0;i<6;i++) {
                    var config=new ru.secureoverlay.secure_overlay.config.OverlayProperties();
                    config.setPort(basePort+i);
                    nodes.add(new ru.secureoverlay.secure_overlay.node.OverlayNode(config,state.resolve("node-"+i)));
                }
                initiator=nodes.get(0);
            } catch(java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        }
        void start() throws java.io.IOException { for(var node:nodes) node.start(); }
        List<Contact> primaryRoute() { return List.of(nodes.get(1).contact(),nodes.get(2).contact(),nodes.get(5).contact()); }
        List<Contact> backupRoute() { return List.of(nodes.get(3).contact(),nodes.get(4).contact(),nodes.get(5).contact()); }
        TcpServer primaryRelay2() { return nodes.get(2).server(); }
        @Override public void close() { for(var node:nodes) node.close(); }
    }
}
