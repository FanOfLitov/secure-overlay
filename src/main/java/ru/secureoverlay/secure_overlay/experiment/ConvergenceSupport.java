package ru.secureoverlay.secure_overlay.experiment;

import ru.secureoverlay.secure_overlay.dht.lookup.NodeLookupResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class ConvergenceSupport {

    public static final double
            REQUIRED_SUCCESS_RATE =
            0.95;

    public static final double
            MAX_CONTACT_CHANGE =
            0.10;


    private ConvergenceSupport() {
    }


    public static List<ConvergenceMetric>
    awaitConvergence(
            ExperimentCluster cluster,
            ExperimentTopology topology,
            int run,
            long seed,
            int maxRounds,
            int controlLookups
    ) throws InterruptedException {

        if (cluster == null) {
            throw new IllegalArgumentException(
                    "Cluster must not be null"
            );
        }

        if (controlLookups <= 0) {
            throw new IllegalArgumentException(
                    "controlLookups must be positive"
            );
        }

        if (maxRounds < 2) {
            throw new IllegalArgumentException(
                    "At least two rounds are required"
            );
        }


        List<ControlPair> pairs =
                createControlPairs(
                        cluster.size(),
                        controlLookups,
                        seed
                );


        List<ConvergenceMetric> metrics =
                new ArrayList<>();


        int previousContacts =
                -1;


        double previousSuccessRate =
                -1.0;


        long start =
                System.nanoTime();


        for (int round = 1;
             round <= maxRounds;
             round++) {

            int successes =
                    0;


            /*
             * Один и тот же заранее сформированный
             * control set используется во всех rounds.
             */
            for (ControlPair pair :
                    pairs) {

                ExperimentNode source =
                        cluster.get(
                                pair.sourceIndex()
                        );


                ExperimentNode target =
                        cluster.get(
                                pair.targetIndex()
                        );


                try {

                    NodeLookupResult result =
                            source.lookup(
                                    target.nodeId()
                            );


                    boolean success =
                            result.isFound()
                                    &&
                                    result
                                            .found()
                                            .nodeId()
                                            .equals(
                                                    target.nodeId()
                                            );


                    if (success) {
                        successes++;
                    }

                } catch (Exception ignored) {
                }
            }


            double successRate =
                    successes
                            / (double)
                            controlLookups;


            int contacts =
                    totalContacts(
                            cluster
                    );


            double contactChange =
                    previousContacts < 0
                            ? Double.NaN
                            :
                            Math.abs(
                                    contacts
                                            - previousContacts
                            )
                                    /
                            (double)
                                    Math.max(
                                            previousContacts,
                                            1
                                    );


            /*
             * ТЗ:
             *
             * два последовательных rounds >=95%
             * +
             * изменение общего числа contacts <=10%.
             */
            boolean converged =
                    previousSuccessRate
                            >= REQUIRED_SUCCESS_RATE

                            &&

                    successRate
                            >= REQUIRED_SUCCESS_RATE

                            &&

                    !Double.isNaN(
                            contactChange
                    )

                            &&

                    contactChange
                            <= MAX_CONTACT_CHANGE;


            long elapsedMs =
                    (
                            System.nanoTime()
                                    - start
                    )
                            / 1_000_000;


            ConvergenceMetric metric =
                    new ConvergenceMetric(
                            topology.name(),
                            run,
                            round,
                            elapsedMs,
                            successes,
                            controlLookups,
                            successRate,
                            contacts,
                            contactChange,
                            converged
                    );


            metrics.add(
                    metric
            );


            System.out.printf(
                    "[CONVERGENCE] topology=%s run=%d round=%d "
                            + "success=%d/%d (%.2f%%), contacts=%d, "
                            + "delta=%s, converged=%s%n",
                    topology,
                    run,
                    round,
                    successes,
                    controlLookups,
                    successRate * 100.0,
                    contacts,
                    Double.isNaN(contactChange)
                            ? "n/a"
                            : String.format(
                                    java.util.Locale.ROOT,
                                    "%.2f%%",
                                    contactChange * 100.0
                            ),
                    converged
            );


            if (converged) {

                return metrics;
            }


            previousSuccessRate =
                    successRate;


            previousContacts =
                    contacts;


            Thread.sleep(
                    100
            );
        }


        throw new IllegalStateException(
                "Operational convergence not reached for "
                        + topology
                        + ", run="
                        + run
                        + " after "
                        + maxRounds
                        + " rounds"
        );
    }


    private static int totalContacts(
            ExperimentCluster cluster
    ) {

        return cluster.nodes()
                .stream()
                .mapToInt(
                        node ->
                                node.routingTable()
                                        .totalContacts()
                )
                .sum();
    }


    private static List<ControlPair>
    createControlPairs(
            int nodeCount,
            int count,
            long seed
    ) {

        Random random =
                new Random(
                        seed
                );


        List<ControlPair> result =
                new ArrayList<>(
                        count
                );


        while (result.size() < count) {

            int source =
                    random.nextInt(
                            nodeCount
                    );


            int target =
                    random.nextInt(
                            nodeCount
                    );


            if (source == target) {
                continue;
            }


            result.add(
                    new ControlPair(
                            source,
                            target
                    )
            );
        }


        return List.copyOf(
                result
        );
    }


    private record ControlPair(
            int sourceIndex,
            int targetIndex
    ) {
    }
}
