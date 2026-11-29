package ru.secureoverlay.secure_overlay.dht.record;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class NodeRecordKey {

    private static final byte[] PREFIX =
            "node:".getBytes(
                    StandardCharsets.UTF_8
            );

    private NodeRecordKey() {
    }


    public static String forNodeId(String nodeIdHex) {

        byte[] nodeId = decodeNodeId(nodeIdHex);

        try {

            MessageDigest digest = MessageDigest.getInstance(
                            "SHA-256"
                    );

            digest.update(PREFIX);

            digest.update(nodeId);

            return HexFormat
                    .of()
                    .formatHex(
                            digest.digest()
                    );

        } catch (NoSuchAlgorithmException e) {

            throw new IllegalStateException(
                    "SHA-256 is unavailable",
                    e
            );
        }
    }


    private static byte[] decodeNodeId(String value) {

        if (value == null || value.length() != 64) {

            throw new IllegalArgumentException("NodeID must contain 64 hex characters");
        }

        try {

            return HexFormat
                    .of()
                    .parseHex(
                            value
                    );

        } catch (IllegalArgumentException e) {

            throw new IllegalArgumentException("NodeID is not valid hexadecimal", e);
        }
    }
}