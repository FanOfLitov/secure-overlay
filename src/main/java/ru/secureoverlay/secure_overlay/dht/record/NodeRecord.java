package ru.secureoverlay.secure_overlay.dht.record;

import java.util.List;

public record NodeRecord(
        String nodeId,
        String identityPublicKey,
        List<String> addresses,
        long sequenceNumber,
        long issuedAtEpochMs,
        long expiresAtEpochMs,
        String signature
) {

    public NodeRecord {

        addresses =
                addresses == null
                        ? List.of()
                        : List.copyOf(
                        addresses
                );
    }
}