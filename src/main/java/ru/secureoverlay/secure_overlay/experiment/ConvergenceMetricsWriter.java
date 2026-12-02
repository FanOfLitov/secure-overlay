package ru.secureoverlay.secure_overlay.experiment;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

public final class ConvergenceMetricsWriter {

    private ConvergenceMetricsWriter() {
    }


    public static void write(
            Path file,
            List<ConvergenceMetric> metrics
    ) throws IOException {

        if (file.getParent() != null) {

            Files.createDirectories(
                    file.getParent()
            );
        }


        StringBuilder csv =
                new StringBuilder();


        csv.append(
                "topology,"
                        + "run,"
                        + "round,"
                        + "elapsed_ms,"
                        + "successful_lookups,"
                        + "total_lookups,"
                        + "success_rate,"
                        + "total_contacts,"
                        + "contact_change_pct,"
                        + "converged\n"
        );


        for (ConvergenceMetric metric :
                metrics) {

            csv.append(
                    metric.topology()
            );

            csv.append(",");

            csv.append(
                    metric.run()
            );

            csv.append(",");

            csv.append(
                    metric.round()
            );

            csv.append(",");

            csv.append(
                    metric.elapsedMs()
            );

            csv.append(",");

            csv.append(
                    metric.successfulLookups()
            );

            csv.append(",");

            csv.append(
                    metric.totalLookups()
            );

            csv.append(",");

            csv.append(
                    String.format(
                            Locale.ROOT,
                            "%.6f",
                            metric.successRate()
                    )
            );

            csv.append(",");

            csv.append(
                    metric.totalContacts()
            );

            csv.append(",");


            if (!Double.isNaN(
                    metric.contactChangePct()
            )) {

                csv.append(
                        String.format(
                                Locale.ROOT,
                                "%.6f",
                                metric.contactChangePct()
                        )
                );
            }


            csv.append(",");

            csv.append(
                    metric.converged()
            );

            csv.append("\n");
        }


        Files.writeString(
                file,
                csv.toString()
        );
    }
}
