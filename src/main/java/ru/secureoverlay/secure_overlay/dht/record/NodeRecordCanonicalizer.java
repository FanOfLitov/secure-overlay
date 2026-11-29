package ru.secureoverlay.secure_overlay.dht.record;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public final class NodeRecordCanonicalizer {

    private NodeRecordCanonicalizer() {
    }


    public static byte[] canonicalBytes(
            NodeRecord record
    ) {

        try {

            ByteArrayOutputStream bytes =
                    new ByteArrayOutputStream();

            DataOutputStream output =
                    new DataOutputStream(
                            bytes
                    );


            writeString(
                    output,
                    record.nodeId()
            );

            writeString(
                    output,
                    record.identityPublicKey()
            );


            output.writeInt(
                    record.addresses().size()
            );

            for (String address
                    : record.addresses()) {

                writeString(
                        output,
                        address
                );
            }


            output.writeLong(record.sequenceNumber());

            output.writeLong(record.issuedAtEpochMs());

            output.writeLong(record.expiresAtEpochMs());


            output.flush();

            return bytes.toByteArray();

        } catch (IOException e) {

            throw new IllegalStateException(
                    "Failed to canonicalize NodeRecord",
                    e
            );
        }
    }


    private static void writeString(
            DataOutputStream output,
            String value
    ) throws IOException {

        if (value == null) {

            output.writeInt(
                    -1
            );

            return;
        }

        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);

        output.writeInt(bytes.length);

        output.write(bytes);
    }
}