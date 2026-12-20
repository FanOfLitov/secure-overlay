package ru.secureoverlay.secure_overlay.experiment;

import java.util.ArrayList;
import java.util.List;

public class ExperimentCluster
        implements AutoCloseable {

    private final List<ExperimentNode> nodes =
            new ArrayList<>();

    private final ExperimentTopology topology;

    private final ExperimentConfig config;
    private final java.nio.file.Path stateRoot;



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


        try {
            java.nio.file.Path base = java.nio.file.Path.of("experiments", "node-state");
            java.nio.file.Files.createDirectories(base);
            stateRoot = java.nio.file.Files.createTempDirectory(base, topology.name().toLowerCase() + "-");
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        for (int i = 0;
             i < config.nodeCount();
             i++) {

            nodes.add(
                    new ExperimentNode(
                            i,
                            basePort + i,

                            /*
                             * ОДИНАКОВЫЙ K
                             * для RING и STAR.
                             */
                            config.bucketCapacity(),

                            config.alpha(),

                            config.resultLimit(), stateRoot.resolve("node-" + i)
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


        try {
            StringBuilder manifest=new StringBuilder("index,node_id,port,seed_index,k,alpha,result_limit\n");
            for(int i=0;i<nodes.size();i++) {
                int seed=topology==ExperimentTopology.STAR?(i==0?-1:0):(i==0?nodes.size()-1:i-1);
                var n=nodes.get(i);manifest.append(i).append(',').append(n.nodeId().toHex()).append(',').append(n.port()).append(',').append(seed)
                    .append(',').append(config.bucketCapacity()).append(',').append(config.alpha()).append(',').append(config.resultLimit()).append('\n');
            }
            java.nio.file.Files.writeString(stateRoot.resolve("stand.csv"),manifest.toString());
        } catch(java.io.IOException e) {throw new java.io.UncheckedIOException(e);}
        switch (topology) {

            case RING ->
                    buildRing();

            case STAR ->
                    buildStar();
        }
    }


    private void buildRing() {
        for (int i=1;i<nodes.size();i++) nodes.get(i).join(nodes.get(i-1));
        nodes.getFirst().join(nodes.getLast());
    }
    private void buildStar() {
        for (int i=1;i<nodes.size();i++) nodes.get(i).join(nodes.getFirst());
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


    public java.nio.file.Path stateRoot() { return stateRoot; }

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

        for (ExperimentNode node : nodes) node.stop();
        try {
            if (!java.nio.file.Files.exists(stateRoot.resolve("stand.csv"))) return;
            var evidence=java.nio.file.Path.of("experiments","stand-evidence",stateRoot.getFileName().toString());
            java.nio.file.Files.createDirectories(evidence);
            for(String file:java.util.List.of("stand.csv","convergence-run.txt")) {
                var src=stateRoot.resolve(file); if(java.nio.file.Files.exists(src))java.nio.file.Files.copy(src,evidence.resolve(file),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            for(int i=0;i<nodes.size();i++) {
                var src=stateRoot.resolve("node-"+i).resolve("node.log");
                if(java.nio.file.Files.exists(src))java.nio.file.Files.copy(src,evidence.resolve("node-"+i+".log"),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch(java.io.IOException e) {throw new java.io.UncheckedIOException(e);}
    }
}