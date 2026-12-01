package ru.secureoverlay.secure_overlay.experiment;

public record RoutingBucketMetric(

        String topology,

        String nodeId,

        int bucketIndex,

        int bucketSize,

        String contactNodeId,

        String host,

        Integer port

) {
}