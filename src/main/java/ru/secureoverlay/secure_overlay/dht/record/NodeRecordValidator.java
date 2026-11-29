package ru.secureoverlay.secure_overlay.dht.record;

import java.net.URI;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

public final class NodeRecordValidator {

    private static final int MAX_ADDRESSES = 16;

    private static final int MAX_ADDRESS_LENGTH = 512;

    private static final int MAX_RECORD_SIZE = 16 * 1024;


    private static final Duration MIN_TTL = Duration.ofSeconds(120);

    private static final Duration MAX_TTL = Duration.ofSeconds(300);

    private static final Duration CLOCK_SKEW =
            Duration.ofSeconds(
                    30
            );


    private NodeRecordValidator() {
    }


    public static NodeRecordValidationResult validate(
            NodeRecord record,
            String requestedDhtKey,
            Instant now
    ) {

        return validate(
                record,
                requestedDhtKey,
                now,
                null
        );
    }


    public static NodeRecordValidationResult validate(
            NodeRecord record,
            String requestedDhtKey,
            Instant now,
            Long currentSequenceNumber
    ) {

        if (record == null) {

            return fail(NodeRecordError.NULL_RECORD, "Record is null");
        }


        if (record.nodeId() == null || !record.nodeId().matches("[0-9a-fA-F]{64}")) {

            return fail(
                    NodeRecordError.INVALID_NODE_ID,
                    "Invalid NodeID"
            );
        }


        PublicKey publicKey;

        try {

            byte[] encoded = Base64.getDecoder().decode(record.identityPublicKey());


            KeyFactory factory = KeyFactory.getInstance(
                            "Ed25519"
                    );


            publicKey = factory.generatePublic(new X509EncodedKeySpec(encoded));

        } catch (Exception e) {

            return fail(
                    NodeRecordError.INVALID_PUBLIC_KEY,
                    "Invalid identity public key"
            );
        }


        String expectedNodeId = NodeRecordSigner.nodeIdForPublicKey(publicKey.getEncoded());


        if (!MessageDigest.isEqual(expectedNodeId.getBytes(),
                record.nodeId()
                        .toLowerCase()
                        .getBytes()
        )) {

            return fail(NodeRecordError
                            .NODE_ID_PUBLIC_KEY_MISMATCH,
                    "NodeID does not match identity public key"
            );
        }




        final String expectedDhtKey;

        try {

            expectedDhtKey =
                    NodeRecordKey
                            .forNodeId(
                                    record.nodeId()
                            );

        } catch (IllegalArgumentException e) {

            return fail(NodeRecordError.INVALID_NODE_ID, e.getMessage());
        }


        if (requestedDhtKey == null || !expectedDhtKey.equalsIgnoreCase(requestedDhtKey)) {

            return fail(
                    NodeRecordError.REQUESTED_KEY_MISMATCH,
                    "Record does not belong to requested DHT key"
            );
        }


        if (record.addresses().isEmpty()) {

            return fail(
                    NodeRecordError.EMPTY_ADDRESSES,
                    "NodeRecord has no addresses"
            );
        }


        if (record.addresses().size() > MAX_ADDRESSES) {

            return fail(NodeRecordError.TOO_MANY_ADDRESSES,
                    "Too many addresses"
            );
        }


        for (String address : record.addresses()) {

            if (!validAddress(address)) {

                return fail(NodeRecordError.INVALID_ADDRESS, "Invalid node address: " + address
                );
            }
        }


        if (record.sequenceNumber() < 0) {

            return fail(
                    NodeRecordError
                            .INVALID_SEQUENCE_NUMBER,
                    "Negative sequence number"
            );
        }


        if (currentSequenceNumber != null && record.sequenceNumber() < currentSequenceNumber) {

            return fail(NodeRecordError.ROLLBACK, "Sequence number rollback");
        }


        Instant issuedAt = Instant.ofEpochMilli(record.issuedAtEpochMs());

        Instant expiresAt = Instant.ofEpochMilli(record.expiresAtEpochMs());


        if (!expiresAt.isAfter(issuedAt)) {

            return fail(NodeRecordError.INVALID_TIME_RANGE, "expiresAt must be after issuedAt");
        }


        Duration ttl = Duration.between(
                        issuedAt,
                        expiresAt
                );


        if (ttl.compareTo(MIN_TTL) < 0) {

            return fail(NodeRecordError.TTL_TOO_SHORT, "TTL must be at least 120 seconds");
        }


        if (ttl.compareTo(MAX_TTL) > 0) {

            return fail(NodeRecordError.TTL_TOO_LONG, "TTL must not exceed 300 seconds");
        }


        if (issuedAt.isAfter(now.plus(CLOCK_SKEW))) {

            return fail(NodeRecordError.NOT_YET_VALID, "Record issued in the future"
            );
        }


        if (!expiresAt.isAfter(now)) {

            return fail(NodeRecordError.EXPIRED, "Record has expired");
        }


        if (!validSignature(record, publicKey)) {

            return fail(
                    NodeRecordError.INVALID_SIGNATURE,
                    "Invalid NodeRecord signature"
            );
        }


        int canonicalSize = NodeRecordCanonicalizer
                        .canonicalBytes(record).length;


        int signatureSize;

        try {

            signatureSize = Base64
                            .getDecoder()
                            .decode(
                                    record.signature()
                            )
                            .length;

        } catch (Exception e) {

            return fail(NodeRecordError.INVALID_SIGNATURE, "Signature is not valid Base64"
            );
        }


        if (canonicalSize + signatureSize > MAX_RECORD_SIZE) {

            return fail(NodeRecordError.RECORD_TOO_LARGE, "NodeRecord exceeds maximum size"
            );
        }


        return NodeRecordValidationResult.ok();
    }


    private static boolean validSignature(NodeRecord record, PublicKey publicKey) {

        try {

            byte[] signatureBytes = Base64.getDecoder().decode(record.signature());


            Signature verifier = Signature.getInstance("Ed25519");


            verifier.initVerify(publicKey);


            verifier.update(NodeRecordCanonicalizer.canonicalBytes(record));


            return verifier.verify(
                    signatureBytes
            );

        } catch (Exception e) {

            return false;
        }
    }


    private static boolean validAddress(String value) {

        if (value == null
                || value.isBlank()
                || value.length()
                > MAX_ADDRESS_LENGTH) {

            return false;
        }


        try {

            URI uri =
                    URI.create(
                            value
                    );


            if (!"tcp".equalsIgnoreCase(
                    uri.getScheme()
            )) {

                return false;
            }


            if (uri.getHost() == null
                    || uri.getHost()
                    .isBlank()) {

                return false;
            }


            int port =
                    uri.getPort();


            if (port < 1
                    || port > 65535) {

                return false;
            }


            return uri.getUserInfo() == null
                    && uri.getQuery() == null
                    && uri.getFragment() == null;

        } catch (IllegalArgumentException e) {

            return false;
        }
    }


    private static NodeRecordValidationResult fail(
            NodeRecordError error,
            String message
    ) {

        return NodeRecordValidationResult
                .fail(
                        error,
                        message
                );
    }
}