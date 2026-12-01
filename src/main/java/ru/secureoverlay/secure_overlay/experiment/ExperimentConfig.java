package ru.secureoverlay.secure_overlay.experiment;

public record ExperimentConfig(

        int nodeCount,

        int bucketCapacity,

        int alpha,

        int resultLimit,

        int lookups,

        long startupWaitMs,

        long failureWaitMs

) {

    public ExperimentConfig {

        if (nodeCount < 5) {
            throw new IllegalArgumentException(
                    "Experiment requires at least 5 nodes"
            );
        }

        if (bucketCapacity <= 0) {
            throw new IllegalArgumentException(
                    "Bucket capacity must be positive"
            );
        }

        if (alpha <= 0) {
            throw new IllegalArgumentException(
                    "Alpha must be positive"
            );
        }

        if (resultLimit <= 0) {
            throw new IllegalArgumentException(
                    "Result limit must be positive"
            );
        }

        if (lookups <= 0) {
            throw new IllegalArgumentException(
                    "Lookup count must be positive"
            );
        }

        if (startupWaitMs < 0 || failureWaitMs < 0) {

            throw new IllegalArgumentException(
                    "Wait times must not be negative"
            );
        }
    }


    public static ExperimentConfig standard() {

        return new ExperimentConfig(
                12,
                3,
                3,
                3,
                30,
                700,
                300
        );
    }
}