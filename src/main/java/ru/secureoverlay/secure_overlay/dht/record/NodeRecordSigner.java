package ru.secureoverlay.secure_overlay.dht.record;

import java.security.KeyPair;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.SignatureException;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

public final class NodeRecordSigner {

    private NodeRecordSigner() {
    }


    public static NodeRecord create(
            KeyPair identity,
            List<String> addresses,
            long sequenceNumber,
            Instant issuedAt,
            Instant expiresAt
    ) {

        String nodeId =
                nodeIdForPublicKey(
                        identity
                                .getPublic()
                                .getEncoded()
                );


        String publicKey =
                Base64
                        .getEncoder()
                        .encodeToString(
                                identity
                                        .getPublic()
                                        .getEncoded()
                        );


        NodeRecord unsigned =
                new NodeRecord(
                        nodeId,
                        publicKey,
                        addresses,
                        sequenceNumber,
                        issuedAt.toEpochMilli(),
                        expiresAt.toEpochMilli(),
                        ""
                );


        String signature =
                sign(
                        unsigned,
                        identity.getPrivate()
                );


        return new NodeRecord(
                unsigned.nodeId(),
                unsigned.identityPublicKey(),
                unsigned.addresses(),
                unsigned.sequenceNumber(),
                unsigned.issuedAtEpochMs(),
                unsigned.expiresAtEpochMs(),
                signature
        );
    }


    public static String sign(
            NodeRecord record,
            PrivateKey privateKey
    ) {

        try {

            Signature signature =
                    Signature.getInstance(
                            "Ed25519"
                    );

            signature.initSign(
                    privateKey
            );

            signature.update(
                    NodeRecordCanonicalizer
                            .canonicalBytes(
                                    record
                            )
            );


            return Base64
                    .getEncoder()
                    .encodeToString(
                            signature.sign()
                    );

        } catch (Exception e) {

            throw new IllegalStateException(
                    "Failed to sign NodeRecord",
                    e
            );
        }
    }


    public static String nodeIdForPublicKey(
            byte[] publicKey
    ) {

        try {

            MessageDigest digest =
                    MessageDigest.getInstance(
                            "SHA-256"
                    );

            return HexFormat
                    .of()
                    .formatHex(
                            digest.digest(
                                    publicKey
                            )
                    );

        } catch (NoSuchAlgorithmException e) {

            throw new IllegalStateException(
                    "SHA-256 is unavailable",
                    e
            );
        }
    }
}