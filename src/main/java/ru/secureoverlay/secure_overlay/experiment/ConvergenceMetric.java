package ru.secureoverlay.secure_overlay.experiment;

public record ConvergenceMetric(

        String topology,

        int run,

        int round,

        long elapsedMs,

        int successfulLookups,

        int totalLookups,

        double successRate,

        int totalContacts,

        double contactChangePct,

        boolean converged

) {
}
