package ru.secureoverlay.secure_overlay.experiment;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class ConvergenceExperimentRunner {

    private static final int RUNS =
            5;

    private static final int MAX_ROUNDS =
            12;

    private static final int CONTROL_LOOKUPS =
            30;


    private ConvergenceExperimentRunner() {
    }


    public static void main(
            String[] args
    ) throws Exception {

        ExperimentConfig config =
                ExperimentConfig.standard();


        List<ConvergenceMetric> all =
                new ArrayList<>();


        boolean allConverged = true;
        for (ExperimentTopology topology :
                ExperimentTopology.values()) {

            for (int run = 1;
                 run <= RUNS;
                 run++) {

                int basePort =
                        basePort(
                                topology,
                                run
                        );


                long seed =
                        910_000L
                                + run;


                System.out.println();

                System.out.println(
                        "======================================"
                );

                System.out.println(
                        " CONVERGENCE "
                                + topology
                                + " RUN "
                                + run
                );

                System.out.println(
                        "======================================"
                );


                try (ExperimentCluster cluster =
                             new ExperimentCluster(
                                     config,
                                     basePort,
                                     topology
                             )) {

                    long started=System.nanoTime();
                    cluster.start();


                    var rows = ConvergenceSupport.awaitConvergence(cluster, topology, run, seed, MAX_ROUNDS, CONTROL_LOOKUPS, started);
                    all.addAll(rows);
                    java.nio.file.Files.writeString(cluster.stateRoot().resolve("convergence-run.txt"),
                            "topology="+topology+"\nrun="+run+"\nseed="+seed+"\ncontrolLookups="+CONTROL_LOOKUPS+"\n");
                    if (!rows.getLast().converged()) allConverged = false;
                    ConvergenceMetricsWriter.write(Path.of("experiments", "convergence-results.csv"), all);
                }
            }
        }


        Path output =
                Path.of(
                        "experiments",
                        "convergence-results.csv"
                );


        ConvergenceMetricsWriter.write(
                output,
                all
        );


        System.out.println();

        System.out.println(
                "Convergence results: "
                        + output
                        .toAbsolutePath()
        );
        if (!allConverged) throw new IllegalStateException("At least one cold-start run failed the convergence criterion; see CSV");
    }


    private static int basePort(
            ExperimentTopology topology,
            int run
    ) {

        int topologyBase =
                topology
                        == ExperimentTopology.RING
                        ? 15_000
                        : 17_000;


        return topologyBase
                + run * 100;
    }
}
