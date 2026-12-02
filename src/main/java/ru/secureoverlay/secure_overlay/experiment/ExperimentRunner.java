package ru.secureoverlay.secure_overlay.experiment;

import ru.secureoverlay.secure_overlay.dht.Contact;
import ru.secureoverlay.secure_overlay.dht.KBucket;
import ru.secureoverlay.secure_overlay.dht.lookup.NodeLookupResult;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class ExperimentRunner {

    private static final double
            REQUIRED_NON_DEGENERATE_RATIO =
            0.80;


    private final ExperimentConfig config;


    public ExperimentRunner() {

        this(
                ExperimentConfig.standard()
        );
    }


    public ExperimentRunner(
            ExperimentConfig config
    ) {

        if (config == null) {
            throw new IllegalArgumentException(
                    "Experiment config must not be null"
            );
        }


        this.config =
                config;
    }


    /*
     * Старый API для ScaleExperimentTest.
     */
    public List<LookupMetric> run(
            ExperimentTopology topology,
            int basePort
    ) throws Exception {

        return runDetailed(
                topology,
                basePort
        ).metrics();
    }


    public ExperimentRunResult runDetailed(
            ExperimentTopology topology,
            int basePort
    ) throws Exception {

        List<LookupMetric> metrics =
                new ArrayList<>();


        List<RoutingBucketMetric> buckets =
                new ArrayList<>();


        int nonDegenerateNodes;


        try (ExperimentCluster cluster =
                     new ExperimentCluster(
                             config,
                             basePort,
                             topology
                     )) {


            printConfiguration(
                    topology
            );


            cluster.start();


            metrics.addAll(
                    runLookups(
                            cluster,
                            topology,
                            "normal",
                            config.lookups(),
                            12345
                    )
            );


            buckets.addAll(
                    snapshotRoutingTables(
                            cluster,
                            topology
                    )
            );


            nonDegenerateNodes =
                    verifyNonDegenerate(
                            cluster,
                            topology
                    );



            int failedNode =
                    6;


            cluster.stopNode(
                    failedNode
            );


            Thread.sleep(
                    config.failureWaitMs()
            );


            metrics.addAll(
                    runLookups(
                            cluster,
                            topology,
                            "one-node-failed",
                            config.lookups(),
                            54321
                    )
            );
        }


        return new ExperimentRunResult(
                metrics,
                buckets,
                nonDegenerateNodes,
                config.nodeCount()
        );
    }


    private List<LookupMetric> runLookups(
            ExperimentCluster cluster,
            ExperimentTopology topology,
            String scenario,
            int count,
            long seed
    ) {

        List<LookupMetric> result =
                new ArrayList<>();


        Random random =
                new Random(seed);


        List<ExperimentNode> alive =
                cluster.aliveNodes();


        /*
         * Нам нужны ровно count контрольных lookup,
         * причём target НЕ должен быть известен
         * source до начала поиска.
         */
        int attempts =
                0;


        int maxAttempts =
                count * 500;


        while (result.size() < count) {

            attempts++;


            if (attempts > maxAttempts) {

                throw new IllegalStateException(
                        "Cannot find enough control lookup pairs "
                                + "with target absent from source routing table: "
                                + result.size()
                                + "/"
                                + count
                );
            }


            ExperimentNode source =
                    alive.get(
                            random.nextInt(
                                    alive.size()
                            )
                    );


            ExperimentNode target =
                    alive.get(
                            random.nextInt(
                                    alive.size()
                            )
                    );


            if (source == target) {

                continue;
            }


            /*
             * ==========================================
             * REQUIRED PRECONDITION:
             *
             * target отсутствует в routing table
             * инициатора ДО lookup.
             * ==========================================
             */

            boolean targetKnownBefore =
                    source.routingTable()
                            .getBucket(
                                    source.routingTable()
                                            .bucketIndexFor(
                                                    target.nodeId()
                                            )
                            )
                            .contains(
                                    target.nodeId()
                            );


            /*
             * Такой lookup не подходит для
             * контрольной выборки E6-3/E6-4.
             */
            if (targetKnownBefore) {

                continue;
            }


            long start =
                    System.nanoTime();


            NodeLookupResult lookupResult;


            try {

                lookupResult =
                        source.lookup(
                                target.nodeId()
                        );


            } catch (Exception e) {

                long latency =
                        (
                                System.nanoTime()
                                        - start
                        )
                                / 1_000_000;


                result.add(
                        new LookupMetric(
                                topology.name(),
                                scenario,
                                result.size() + 1,
                                shortId(source),
                                shortId(target),

                                /*
                                 * Всегда false для
                                 * контрольной выборки.
                                 */
                                false,

                                /*
                                 * RPC не завершился успешно,
                                 * но попытка обращения
                                 * к intermediate была.
                                 */
                                true,

                                false,
                                latency,
                                0,
                                0
                        )
                );


                continue;
            }


            long latency =
                    (
                            System.nanoTime()
                                    - start
                    )
                            / 1_000_000;


            boolean success =
                    lookupResult.isFound()
                            && lookupResult
                            .found()
                            .nodeId()
                            .equals(
                                    target.nodeId()
                            );


            /*
             * Так как target отсутствовал у source,
             * поиск обязан выполнить хотя бы один RPC
             * к промежуточному DHT peer.
             */
            boolean intermediateUsed =
                    lookupResult.rpcCount()
                            > 0;


            if (!intermediateUsed) {

                throw new IllegalStateException(
                        "Lookup violated DHT experiment condition: "
                                + "target was absent before lookup, "
                                + "but no intermediate RPC was executed"
                );
            }


            result.add(
                    new LookupMetric(
                            topology.name(),
                            scenario,
                            result.size() + 1,
                            shortId(source),
                            shortId(target),
                            false,
                            true,
                            success,
                            latency,
                            lookupResult.rpcCount(),
                            lookupResult.iterations()
                    )
            );
        }


        return result;
    }


    private List<RoutingBucketMetric>
    snapshotRoutingTables(
            ExperimentCluster cluster,
            ExperimentTopology topology
    ) {

        List<RoutingBucketMetric> result =
                new ArrayList<>();


        for (ExperimentNode node :
                cluster.nodes()) {

            for (int bucketIndex = 0;
                 bucketIndex
                         < node.routingTable()
                         .bucketCount();
                 bucketIndex++) {

                KBucket bucket =
                        node.routingTable()
                                .getBucket(
                                        bucketIndex
                                );


                List<Contact> contacts =
                        bucket.contacts();


                /*
                 * Пишем даже пустые buckets:
                 * преподаватель увидит
                 * полное заполнение таблицы.
                 */
                if (contacts.isEmpty()) {

                    result.add(
                            new RoutingBucketMetric(
                                    topology.name(),
                                    node.nodeId()
                                            .toHex(),
                                    bucketIndex,
                                    0,
                                    null,
                                    null,
                                    null
                            )
                    );


                    continue;
                }


                for (Contact contact :
                        contacts) {

                    result.add(
                            new RoutingBucketMetric(
                                    topology.name(),
                                    node.nodeId()
                                            .toHex(),
                                    bucketIndex,
                                    contacts.size(),
                                    contact.nodeId()
                                            .toHex(),
                                    contact.host(),
                                    contact.port()
                            )
                    );
                }
            }
        }


        return result;
    }


    private int verifyNonDegenerate(
            ExperimentCluster cluster,
            ExperimentTopology topology
    ) {

        int limit =
                cluster.size() - 1;


        int passing =
                0;


        System.out.println(
                "\n[NON-DEGENERATE] "
                        + topology
        );


        for (ExperimentNode node :
                cluster.nodes()) {

            int contacts =
                    node.routingTable()
                            .totalContacts();


            boolean nonDegenerate =
                    contacts < limit;


            if (nonDegenerate) {

                passing++;
            }


            System.out.println(
                    "  node="
                            + shortId(node)
                            + ", contacts="
                            + contacts
                            + "/"
                            + limit
                            + ", pass="
                            + nonDegenerate
            );
        }


        double ratio =
                (double) passing
                        / cluster.size();


        System.out.printf(
                "  result=%d/%d (%.2f%%)%n",
                passing,
                cluster.size(),
                ratio * 100.0
        );


        if (ratio
                < REQUIRED_NON_DEGENERATE_RATIO) {

            throw new IllegalStateException(
                    "Degenerate DHT detected for "
                            + topology
                            + ": only "
                            + String.format(
                            "%.2f%%",
                            ratio * 100.0
                    )
                            + " nodes have fewer than N-1 contacts"
            );
        }


        return passing;
    }


    private void printConfiguration(
            ExperimentTopology topology
    ) {

        System.out.println(
                "[CONFIG] topology="
                        + topology
                        + ", N="
                        + config.nodeCount()
                        + ", K="
                        + config.bucketCapacity()
                        + ", ALPHA="
                        + config.alpha()
                        + ", resultLimit="
                        + config.resultLimit()
                        + ", lookups="
                        + config.lookups()
        );
    }


    private String shortId(
            ExperimentNode node
    ) {

        return node.nodeId()
                .toHex()
                .substring(
                        0,
                        12
                );
    }


    public ExperimentConfig config() {

        return config;
    }


    public static void main(
            String[] args
    ) throws Exception {

        ExperimentConfig config =
                ExperimentConfig.standard();


        ExperimentRunner runner =
                new ExperimentRunner(
                        config
                );


        System.out.println(
                "======================================"
        );

        System.out.println(
                " SHARED DHT EXPERIMENT CONFIG"
        );

        System.out.println(
                "======================================"
        );

        System.out.println(
                "N             = "
                        + config.nodeCount()
        );

        System.out.println(
                "K             = "
                        + config.bucketCapacity()
        );

        System.out.println(
                "ALPHA         = "
                        + config.alpha()
        );

        System.out.println(
                "resultLimit   = "
                        + config.resultLimit()
        );

        System.out.println(
                "lookups       = "
                        + config.lookups()
        );


        /*
         * =======================================
         * RING
         * =======================================
         */

        System.out.println(
                "\n=== RING experiment ==="
        );


        ExperimentRunResult ring =
                runner.runDetailed(
                        ExperimentTopology.RING,
                        10_000
                );


        ExperimentSummary.print(
                ring.metrics()
        );


        /*
         * =======================================
         * STAR
         * =======================================
         */

        System.out.println(
                "\n=== STAR experiment ==="
        );


        ExperimentRunResult star =
                runner.runDetailed(
                        ExperimentTopology.STAR,
                        11_000
                );


        ExperimentSummary.print(
                star.metrics()
        );


        List<LookupMetric> allMetrics =
                new ArrayList<>();


        allMetrics.addAll(
                ring.metrics()
        );

        allMetrics.addAll(
                star.metrics()
        );


        List<RoutingBucketMetric> allBuckets =
                new ArrayList<>();


        allBuckets.addAll(
                ring.routingBuckets()
        );

        allBuckets.addAll(
                star.routingBuckets()
        );


        Path lookupOutput =
                Path.of(
                        "experiments",
                        "lookup-results.csv"
                );


        Path bucketCsv =
                Path.of(
                        "experiments",
                        "routing-buckets.csv"
                );


        Path bucketJson =
                Path.of(
                        "experiments",
                        "routing-buckets.json"
                );


        CsvMetricsWriter.write(
                lookupOutput,
                allMetrics
        );


        RoutingBucketWriter.writeCsv(
                bucketCsv,
                allBuckets
        );


        RoutingBucketWriter.writeJson(
                bucketJson,
                allBuckets
        );


        System.out.println(
                "\n======================================"
        );

        System.out.println(
                " EXPERIMENT COMPLETE"
        );

        System.out.println(
                "======================================"
        );


        System.out.println(
                "Lookup results: "
                        + lookupOutput
                        .toAbsolutePath()
        );


        System.out.println(
                "Bucket CSV:     "
                        + bucketCsv
                        .toAbsolutePath()
        );


        System.out.println(
                "Bucket JSON:    "
                        + bucketJson
                        .toAbsolutePath()
        );


        System.out.printf(
                "RING non-degenerate: %d/%d (%.2f%%)%n",
                ring.nonDegenerateNodes(),
                ring.totalNodes(),
                ring.nonDegenerateRatio()
                        * 100.0
        );


        System.out.printf(
                "STAR non-degenerate: %d/%d (%.2f%%)%n",
                star.nonDegenerateNodes(),
                star.totalNodes(),
                star.nonDegenerateRatio()
                        * 100.0
        );
    }
}