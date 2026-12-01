package ru.secureoverlay.secure_overlay.experiment;

import ru.secureoverlay.secure_overlay.protocol.JsonPayloadCodec;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class SerializationBenchmarkRunner {

    private static final int WARMUP_ITERATIONS =
            2_000;

    private static final int MEASURE_ITERATIONS =
            20_000;

    /*
     * Не даём JIT полностью выбросить
     * результаты benchmark-операций.
     */
    private static volatile Object blackhole;


    private SerializationBenchmarkRunner() {
    }


    public static void main(
            String[] args
    ) throws Exception {

        JsonPayloadCodec jsonCodec =
                new JsonPayloadCodec();


        List<BenchmarkResult> results =
                new ArrayList<>();


        /*
         * ============================================
         * SAMPLE 1 — small DHT request
         * ============================================
         */

        FindValueSample findValue =
                new FindValueSample(
                        repeat(
                                "0123456789abcdef",
                                4
                        )
                );


        results.addAll(
                benchmark(
                        "FIND_VALUE_REQUEST",
                        findValue,
                        FindValueSample.class,
                        jsonCodec,
                        new BinaryCodec<>() {

                            @Override
                            public byte[] encode(
                                    FindValueSample value
                            ) throws IOException {

                                return encodeFindValue(
                                        value
                                );
                            }


                            @Override
                            public FindValueSample decode(
                                    byte[] payload
                            ) throws IOException {

                                return decodeFindValue(
                                        payload
                                );
                            }
                        }
                )
        );


        /*
         * ============================================
         * SAMPLE 2 — realistic NodeRecord
         * ============================================
         */

        NodeRecordSample nodeRecord =
                new NodeRecordSample(

                        repeat(
                                "abcdef0123456789",
                                4
                        ),

                        /*
                         * Реалистичный по длине
                         * Base64 X.509 Ed25519 key.
                         */
                        repeat(
                                "A1B2C3D4",
                                8
                        ),

                        List.of(
                                "tcp://192.168.10.11:9001",
                                "tcp://10.0.0.11:9001"
                        ),

                        42,

                        1_798_000_000_000L,

                        1_798_000_180_000L,

                        /*
                         * Реалистичная по длине
                         * Base64-подпись.
                         */
                        repeat(
                                "AbCdEfGh",
                                11
                        )
                );


        results.addAll(
                benchmark(
                        "NODE_RECORD",
                        nodeRecord,
                        NodeRecordSample.class,
                        jsonCodec,
                        new BinaryCodec<>() {

                            @Override
                            public byte[] encode(
                                    NodeRecordSample value
                            ) throws IOException {

                                return encodeNodeRecord(
                                        value
                                );
                            }


                            @Override
                            public NodeRecordSample decode(
                                    byte[] payload
                            ) throws IOException {

                                return decodeNodeRecord(
                                        payload
                                );
                            }
                        }
                )
        );


        Path csv =
                Path.of(
                        "experiments",
                        "serialization-benchmark.csv"
                );


        Path markdown =
                Path.of(
                        "SERIALIZATION_COMPARISON.md"
                );


        writeCsv(
                csv,
                results
        );


        writeMarkdown(
                markdown,
                results
        );


        System.out.println();

        System.out.println(
                "========================================"
        );

        System.out.println(
                " SERIALIZATION BENCHMARK"
        );

        System.out.println(
                "========================================"
        );


        for (BenchmarkResult result :
                results) {

            System.out.printf(
                    "%-20s %-8s size=%4d bytes, encode=%8.3f us, decode=%8.3f us%n",
                    result.message(),
                    result.format(),
                    result.sizeBytes(),
                    result.encodeAvgUs(),
                    result.decodeAvgUs()
            );
        }


        System.out.println();

        System.out.println(
                "CSV: "
                        + csv.toAbsolutePath()
        );

        System.out.println(
                "Report: "
                        + markdown.toAbsolutePath()
        );
    }


    private static <T> List<BenchmarkResult>
    benchmark(
            String message,
            T sample,
            Class<T> type,
            JsonPayloadCodec jsonCodec,
            BinaryCodec<T> binaryCodec
    ) throws Exception {

        /*
         * До измерений обязательно проверяем,
         * что оба формата восстанавливают
         * исходное сообщение.
         */
        byte[] jsonReference =
                jsonCodec.encode(
                        sample
                );


        T jsonRoundTrip =
                jsonCodec.decode(
                        jsonReference,
                        type
                );


        if (!sample.equals(
                jsonRoundTrip
        )) {

            throw new IllegalStateException(
                    "JSON round-trip mismatch for "
                            + message
            );
        }


        byte[] binaryReference =
                binaryCodec.encode(
                        sample
                );


        T binaryRoundTrip =
                binaryCodec.decode(
                        binaryReference
                );


        if (!sample.equals(
                binaryRoundTrip
        )) {

            throw new IllegalStateException(
                    "Binary round-trip mismatch for "
                            + message
            );
        }


        /*
         * ========================================
         * WARMUP
         * ========================================
         */

        for (int i = 0;
             i < WARMUP_ITERATIONS;
             i++) {

            byte[] json =
                    jsonCodec.encode(
                            sample
                    );


            blackhole =
                    jsonCodec.decode(
                            json,
                            type
                    );


            byte[] binary =
                    binaryCodec.encode(
                            sample
                    );


            blackhole =
                    binaryCodec.decode(
                            binary
                    );
        }


        /*
         * ========================================
         * JSON ENCODE
         * ========================================
         */

        long jsonEncodeStart =
                System.nanoTime();


        for (int i = 0;
             i < MEASURE_ITERATIONS;
             i++) {

            blackhole =
                    jsonCodec.encode(
                            sample
                    );
        }


        long jsonEncodeNs =
                System.nanoTime()
                        - jsonEncodeStart;


        /*
         * ========================================
         * JSON DECODE
         * ========================================
         */

        long jsonDecodeStart =
                System.nanoTime();


        for (int i = 0;
             i < MEASURE_ITERATIONS;
             i++) {

            blackhole =
                    jsonCodec.decode(
                            jsonReference,
                            type
                    );
        }


        long jsonDecodeNs =
                System.nanoTime()
                        - jsonDecodeStart;


        /*
         * ========================================
         * BINARY ENCODE
         * ========================================
         */

        long binaryEncodeStart =
                System.nanoTime();


        for (int i = 0;
             i < MEASURE_ITERATIONS;
             i++) {

            blackhole =
                    binaryCodec.encode(
                            sample
                    );
        }


        long binaryEncodeNs =
                System.nanoTime()
                        - binaryEncodeStart;


        /*
         * ========================================
         * BINARY DECODE
         * ========================================
         */

        long binaryDecodeStart =
                System.nanoTime();


        for (int i = 0;
             i < MEASURE_ITERATIONS;
             i++) {

            blackhole =
                    binaryCodec.decode(
                            binaryReference
                    );
        }


        long binaryDecodeNs =
                System.nanoTime()
                        - binaryDecodeStart;


        return List.of(

                new BenchmarkResult(
                        message,
                        "JSON",
                        jsonReference.length,
                        averageUs(
                                jsonEncodeNs
                        ),
                        averageUs(
                                jsonDecodeNs
                        ),
                        MEASURE_ITERATIONS
                ),

                new BenchmarkResult(
                        message,
                        "BINARY",
                        binaryReference.length,
                        averageUs(
                                binaryEncodeNs
                        ),
                        averageUs(
                                binaryDecodeNs
                        ),
                        MEASURE_ITERATIONS
                )
        );
    }


    private static double averageUs(
            long totalNs
    ) {

        return (
                (double) totalNs
                        / MEASURE_ITERATIONS
        )
                / 1_000.0;
    }


    /*
     * ============================================
     * FIND_VALUE BINARY CODEC
     * ============================================
     */

    private static byte[] encodeFindValue(
            FindValueSample value
    ) throws IOException {

        ByteArrayOutputStream bytes =
                new ByteArrayOutputStream();


        try (DataOutputStream output =
                     new DataOutputStream(
                             bytes
                     )) {

            writeString(
                    output,
                    value.key()
            );
        }


        return bytes.toByteArray();
    }


    private static FindValueSample decodeFindValue(
            byte[] payload
    ) throws IOException {

        try (DataInputStream input =
                     new DataInputStream(
                             new ByteArrayInputStream(
                                     payload
                             )
                     )) {

            return new FindValueSample(
                    readString(
                            input
                    )
            );
        }
    }


    /*
     * ============================================
     * NODE RECORD BINARY CODEC
     * ============================================
     */

    private static byte[] encodeNodeRecord(
            NodeRecordSample value
    ) throws IOException {

        ByteArrayOutputStream bytes =
                new ByteArrayOutputStream();


        try (DataOutputStream output =
                     new DataOutputStream(
                             bytes
                     )) {

            writeString(
                    output,
                    value.nodeId()
            );


            writeString(
                    output,
                    value.identityPublicKey()
            );


            output.writeInt(
                    value.addresses()
                            .size()
            );


            for (String address :
                    value.addresses()) {

                writeString(
                        output,
                        address
                );
            }


            output.writeLong(
                    value.sequenceNumber()
            );


            output.writeLong(
                    value.issuedAtEpochMs()
            );


            output.writeLong(
                    value.expiresAtEpochMs()
            );


            writeString(
                    output,
                    value.signature()
            );
        }


        return bytes.toByteArray();
    }


    private static NodeRecordSample decodeNodeRecord(
            byte[] payload
    ) throws IOException {

        try (DataInputStream input =
                     new DataInputStream(
                             new ByteArrayInputStream(
                                     payload
                             )
                     )) {

            String nodeId =
                    readString(
                            input
                    );


            String publicKey =
                    readString(
                            input
                    );


            int addressCount =
                    input.readInt();


            if (addressCount < 0
                    || addressCount > 16) {

                throw new IOException(
                        "Invalid address count: "
                                + addressCount
                );
            }


            List<String> addresses =
                    new ArrayList<>(
                            addressCount
                    );


            for (int i = 0;
                 i < addressCount;
                 i++) {

                addresses.add(
                        readString(
                                input
                        )
                );
            }


            long sequence =
                    input.readLong();


            long issuedAt =
                    input.readLong();


            long expiresAt =
                    input.readLong();


            String signature =
                    readString(
                            input
                    );


            if (input.available() != 0) {

                throw new IOException(
                        "Trailing bytes in binary message"
                );
            }


            return new NodeRecordSample(
                    nodeId,
                    publicKey,
                    addresses,
                    sequence,
                    issuedAt,
                    expiresAt,
                    signature
            );
        }
    }


    /*
     * ============================================
     * LENGTH-PREFIXED STRINGS
     * ============================================
     */

    private static void writeString(
            DataOutputStream output,
            String value
    ) throws IOException {

        byte[] data =
                value.getBytes(
                        StandardCharsets.UTF_8
                );


        output.writeInt(
                data.length
        );


        output.write(
                data
        );
    }


    private static String readString(
            DataInputStream input
    ) throws IOException {

        int length =
                input.readInt();


        /*
         * В benchmark тоже проверяем bounds,
         * а не доверяем входному length.
         */
        if (length < 0
                || length > 65_536) {

            throw new IOException(
                    "Invalid string length: "
                            + length
            );
        }


        byte[] data =
                input.readNBytes(
                        length
                );


        if (data.length
                != length) {

            throw new IOException(
                    "Unexpected end of binary payload"
            );
        }


        return new String(
                data,
                StandardCharsets.UTF_8
        );
    }


    /*
     * ============================================
     * OUTPUT
     * ============================================
     */

    private static void writeCsv(
            Path file,
            List<BenchmarkResult> results
    ) throws IOException {

        if (file.getParent() != null) {

            Files.createDirectories(
                    file.getParent()
            );
        }


        StringBuilder csv =
                new StringBuilder();


        csv.append(
                "message,format,size_bytes,encode_avg_us,decode_avg_us,iterations\n"
        );


        for (BenchmarkResult result :
                results) {

            csv.append(
                    result.message()
            );

            csv.append(",");

            csv.append(
                    result.format()
            );

            csv.append(",");

            csv.append(
                    result.sizeBytes()
            );

            csv.append(",");

            csv.append(
                    String.format(
                            java.util.Locale.ROOT,
                            "%.3f",
                            result.encodeAvgUs()
                    )
            );

            csv.append(",");

            csv.append(
                    String.format(
                            java.util.Locale.ROOT,
                            "%.3f",
                            result.decodeAvgUs()
                    )
            );

            csv.append(",");

            csv.append(
                    result.iterations()
            );

            csv.append("\n");
        }


        Files.writeString(
                file,
                csv.toString()
        );
    }


    private static void writeMarkdown(
            Path file,
            List<BenchmarkResult> results
    ) throws IOException {

        StringBuilder markdown =
                new StringBuilder();


        markdown.append(
                "# JSON vs length-prefixed binary serialization\n\n"
        );


        markdown.append(
                "The benchmark compares the same logical protocol messages "
                        + "encoded as JSON and as a compact length-prefixed binary format.\n\n"
        );


        markdown.append(
                "Production Secure Overlay traffic remains JSON; "
                        + "the binary codec is used only for reproducible comparison.\n\n"
        );


        markdown.append(
                "## Measured results\n\n"
        );


        markdown.append(
                "| Message | Format | Size, bytes | Encode avg, us | Decode avg, us |\n"
        );

        markdown.append(
                "|---|---:|---:|---:|---:|\n"
        );


        for (BenchmarkResult result :
                results) {

            markdown.append(
                    String.format(
                            java.util.Locale.ROOT,
                            "| %s | %s | %d | %.3f | %.3f |%n",
                            result.message(),
                            result.format(),
                            result.sizeBytes(),
                            result.encodeAvgUs(),
                            result.decodeAvgUs()
                    )
            );
        }


        markdown.append(
                "\n## Qualitative comparison\n\n"
        );


        markdown.append(
                "| Criterion | JSON | Length-prefixed binary |\n"
        );

        markdown.append(
                "|---|---|---|\n"
        );

        markdown.append(
                "| Human readability | High; payload can be inspected directly | Low; binary decoder is required |\n"
        );

        markdown.append(
                "| Validation | Field names make structural errors easier to diagnose | Explicit length, count and bounds checks are required |\n"
        );

        markdown.append(
                "| Extensibility | New optional fields can be added relatively easily | Schema/order changes require versioning or tagged fields |\n"
        );

        markdown.append(
                "| Payload overhead | Higher because field names and textual numbers are transmitted | Lower because fields are encoded directly |\n"
        );

        markdown.append(
                "| Debugging | Convenient with logs and common tools | Less convenient without dedicated tooling |\n"
        );


        markdown.append(
                "\n## Reproduction\n\n"
        );

        markdown.append(
                "```bash\n"
                        + "./gradlew runSerializationBenchmark\n"
                        + "cat experiments/serialization-benchmark.csv\n"
                        + "cat SERIALIZATION_COMPARISON.md\n"
                        + "```\n\n"
        );


        markdown.append(
                "The timing numbers are a lightweight engineering benchmark, not a JMH microbenchmark. "
                        + "They are intended for repeatable comparison in the coursework environment.\n"
        );


        Files.writeString(
                file,
                markdown.toString()
        );
    }


    private static String repeat(
            String value,
            int count
    ) {

        return value.repeat(
                count
        );
    }


    private interface BinaryCodec<T> {

        byte[] encode(
                T value
        ) throws Exception;


        T decode(
                byte[] payload
        ) throws Exception;
    }


    public record FindValueSample(
            String key
    ) {
    }


    public record NodeRecordSample(

            String nodeId,

            String identityPublicKey,

            List<String> addresses,

            long sequenceNumber,

            long issuedAtEpochMs,

            long expiresAtEpochMs,

            String signature

    ) {

        public NodeRecordSample {

            addresses =
                    List.copyOf(
                            addresses
                    );
        }
    }


    private record BenchmarkResult(

            String message,

            String format,

            int sizeBytes,

            double encodeAvgUs,

            double decodeAvgUs,

            int iterations

    ) {
    }
}