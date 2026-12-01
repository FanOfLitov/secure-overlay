package ru.secureoverlay.secure_overlay.experiment;

import java.util.ArrayList;
import java.util.List;

public class ExperimentCluster
        implements AutoCloseable {

    private final List<ExperimentNode> nodes =
            new ArrayList<>();

    private final ExperimentTopology topology;

    private final ExperimentConfig config;


    public ExperimentCluster(
            ExperimentConfig config,
            int basePort,
            ExperimentTopology topology
    ) {

        if (config == null) {
            throw new IllegalArgumentException(
                    "Experiment config must not be null"
            );
        }

        if (topology == null) {
            throw new IllegalArgumentException(
                    "Topology must not be null"
            );
        }


        this.config =
                config;

        this.topology =
                topology;


        for (int i = 0;
             i < config.nodeCount();
             i++) {

            nodes.add(
                    new ExperimentNode(
                            i,
                            ExperimentNodeIds.forIndex(
                                    i
                            ),
                            basePort + i,

                            /*
                             * ОДИНАКОВЫЙ K
                             * для RING и STAR.
                             */
                            config.bucketCapacity(),

                            config.alpha(),

                            config.resultLimit()
                    )
            );
        }
    }


    /*
     * Backward-compatible constructor.
     */
    public ExperimentCluster(
            int nodeCount,
            int basePort,
            ExperimentTopology topology
    ) {

        this(
                new ExperimentConfig(
                        nodeCount,
                        3,
                        3,
                        3,
                        30,
                        700,
                        300
                ),
                basePort,
                topology
        );
    }


    public void start()
            throws InterruptedException {

        for (ExperimentNode node :
                nodes) {

            node.start();
        }


        Thread.sleep(
                config.startupWaitMs()
        );


        switch (topology) {

            case RING ->
                    buildRing();

            case STAR ->
                    buildStar();
        }
    }


    private void buildRing() {

        int count =
                nodes.size();


        for (int i = 0;
             i < count;
             i++) {

            ExperimentNode current =
                    nodes.get(i);


            ExperimentNode previous =
                    nodes.get(
                            (i - 1 + count)
                                    % count
                    );


            ExperimentNode next =
                    nodes.get(
                            (i + 1)
                                    % count
                    );


            ExperimentNode opposite =
                    nodes.get(
                            (i + count / 2)
                                    % count
                    );


            current.addContact(
                    previous
            );

            current.addContact(
                    next
            );

            current.addContact(
                    opposite
            );
        }
    }


    private void buildStar() {

        ExperimentNode hub =
                nodes.get(0);


        for (int i = 1;
             i < nodes.size();
             i++) {

            ExperimentNode leaf =
                    nodes.get(i);


            leaf.addContact(
                    hub
            );


            hub.addContact(
                    leaf
            );
        }
    }


    public ExperimentNode get(
            int index
    ) {

        return nodes.get(
                index
        );
    }


    public List<ExperimentNode> nodes() {

        return List.copyOf(
                nodes
        );
    }


    public List<ExperimentNode> aliveNodes() {

        return nodes.stream()
                .filter(
                        ExperimentNode::alive
                )
                .toList();
    }


    public int size() {

        return nodes.size();
    }


    public ExperimentConfig config() {

        return config;
    }


    public ExperimentTopology topology() {

        return topology;
    }


    public void stopNode(
            int index
    ) {

        nodes.get(
                index
        ).stop();
    }


    @Override
    public void close() {

        for (ExperimentNode node :
                nodes) {

            node.stop();
        }
    }
}