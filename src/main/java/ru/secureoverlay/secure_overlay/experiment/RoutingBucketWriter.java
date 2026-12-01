package ru.secureoverlay.secure_overlay.experiment;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class RoutingBucketWriter {

    private RoutingBucketWriter() {
    }


    public static void writeCsv(
            Path file,
            List<RoutingBucketMetric> metrics
    ) throws IOException {

        createParent(
                file
        );


        StringBuilder csv =
                new StringBuilder();


        csv.append(
                "topology,"
                        + "node_id,"
                        + "bucket_index,"
                        + "bucket_size,"
                        + "contact_node_id,"
                        + "host,"
                        + "port\n"
        );


        for (RoutingBucketMetric metric :
                metrics) {

            csv.append(
                    metric.topology()
            );

            csv.append(",");

            csv.append(
                    metric.nodeId()
            );

            csv.append(",");

            csv.append(
                    metric.bucketIndex()
            );

            csv.append(",");

            csv.append(
                    metric.bucketSize()
            );

            csv.append(",");

            csv.append(
                    nullable(
                            metric.contactNodeId()
                    )
            );

            csv.append(",");

            csv.append(
                    nullable(
                            metric.host()
                    )
            );

            csv.append(",");

            csv.append(
                    metric.port() == null
                            ? ""
                            : metric.port()
            );

            csv.append("\n");
        }


        Files.writeString(
                file,
                csv.toString()
        );
    }


    public static void writeJson(
            Path file,
            List<RoutingBucketMetric> metrics
    ) throws IOException {

        createParent(
                file
        );


        StringBuilder json =
                new StringBuilder();


        json.append("[\n");


        for (int i = 0;
             i < metrics.size();
             i++) {

            RoutingBucketMetric metric =
                    metrics.get(i);


            json.append("  {");

            json.append(
                    "\"topology\":\""
                            + escape(
                            metric.topology()
                    )
                            + "\""
            );

            json.append(
                    ",\"node_id\":\""
                            + escape(
                            metric.nodeId()
                    )
                            + "\""
            );

            json.append(
                    ",\"bucket_index\":"
                            + metric.bucketIndex()
            );

            json.append(
                    ",\"bucket_size\":"
                            + metric.bucketSize()
            );


            json.append(
                    ",\"contact_node_id\":"
                            + jsonString(
                            metric.contactNodeId()
                    )
            );


            json.append(
                    ",\"host\":"
                            + jsonString(
                            metric.host()
                    )
            );


            json.append(
                    ",\"port\":"
                            + (
                            metric.port() == null
                                    ? "null"
                                    : metric.port()
                    )
            );


            json.append("}");


            if (i + 1 < metrics.size()) {

                json.append(",");
            }


            json.append("\n");
        }


        json.append("]\n");


        Files.writeString(
                file,
                json.toString()
        );
    }


    private static void createParent(Path file) throws IOException {

        if (file.getParent() != null) {

            Files.createDirectories(
                    file.getParent()
            );
        }
    }


    private static String nullable(String value) {

        return value == null
                ? ""
                : value;
    }


    private static String jsonString(
            String value
    ) {

        if (value == null) {

            return "null";
        }


        return "\"" + escape(value) + "\"";
    }


    private static String escape(String value) {

        return value
                .replace(
                        "\\",
                        "\\\\"
                )
                .replace(
                        "\"",
                        "\\\""
                );
    }
}