package ru.secureoverlay.secure_overlay.experiment;

import java.util.List;

public record ExperimentRunResult(

        List<LookupMetric> metrics,

        List<RoutingBucketMetric> routingBuckets,

        int nonDegenerateNodes,

        int totalNodes

) {

    public ExperimentRunResult {

        metrics = List.copyOf(
                        metrics
                );

        routingBuckets = List.copyOf(
                        routingBuckets
                );
    }


    public double nonDegenerateRatio() {

        if (totalNodes == 0) {
            return 0.0;
        }


        return (double) nonDegenerateNodes
                / totalNodes;
    }
}