package ru.secureoverlay.secure_overlay.dht.record;

import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NodeRecordValidatorTest {

    @Test
    void shouldAcceptValidNodeRecord()
            throws Exception {

        KeyPair owner = identity();

        Instant now = Instant.now();


        NodeRecord record = NodeRecordSigner.create(
                        owner,
                        List.of(
                                "tcp://127.0.0.1:9001"
                        ),
                        7,
                        now.minusSeconds(
                                1
                        ),
                        now.plusSeconds(
                                179
                        )
                );


        String key = NodeRecordKey.forNodeId(
                        record.nodeId()
                );


        NodeRecordValidationResult result =
                NodeRecordValidator.validate(
                        record,
                        key,
                        now
                );


        assertTrue(
                result.valid(),
                result.message()
        );

        assertEquals(
                NodeRecordError.NONE,
                result.error()
        );
    }


    @Test
    void shouldRejectRecordStoredUnderAnotherNodeKey()
            throws Exception {

        KeyPair owner = identity();

        KeyPair victim = identity();

        Instant now = Instant.now();


        NodeRecord ownerRecord = record(
                        owner,
                        now,
                        1
                );


        String victimNodeId = NodeRecordSigner
                        .nodeIdForPublicKey(
                                victim
                                        .getPublic()
                                        .getEncoded()
                        );


        String victimKey = NodeRecordKey
                        .forNodeId(
                                victimNodeId
                        );


        NodeRecordValidationResult result =
                NodeRecordValidator.validate(
                        ownerRecord,
                        victimKey,
                        now
                );


        assertFalse(result.valid());

        assertEquals(NodeRecordError.REQUESTED_KEY_MISMATCH, result.error()
        );
    }


    @Test
    void shouldRejectNodeIdThatDoesNotMatchPublicKey()
            throws Exception {

        KeyPair owner = identity();

        Instant now = Instant.now();


        NodeRecord valid = record(
                        owner,
                        now,
                        2
                );


        NodeRecord forged = new NodeRecord(
                        "00".repeat(
                                32
                        ),
                        valid.identityPublicKey(),
                        valid.addresses(),
                        valid.sequenceNumber(),
                        valid.issuedAtEpochMs(),
                        valid.expiresAtEpochMs(),
                        valid.signature()
                );


        String requestedKey = NodeRecordKey
                        .forNodeId(
                                forged.nodeId()
                        );


        NodeRecordValidationResult result = NodeRecordValidator.validate(
                        forged,
                        requestedKey,
                        now
                );


        assertFalse(result.valid()
        );

        assertEquals(
                NodeRecordError
                        .NODE_ID_PUBLIC_KEY_MISMATCH,
                result.error()
        );
    }


    @Test
    void shouldRejectTamperedAddress()
            throws Exception {

        KeyPair owner =
                identity();

        Instant now =
                Instant.now();


        NodeRecord valid =
                record(
                        owner,
                        now,
                        3
                );


        NodeRecord tampered =
                new NodeRecord(
                        valid.nodeId(),
                        valid.identityPublicKey(),
                        List.of(
                                "tcp://127.0.0.1:9999"
                        ),
                        valid.sequenceNumber(),
                        valid.issuedAtEpochMs(),
                        valid.expiresAtEpochMs(),
                        valid.signature()
                );


        NodeRecordValidationResult result =
                NodeRecordValidator.validate(
                        tampered,
                        NodeRecordKey.forNodeId(
                                tampered.nodeId()
                        ),
                        now
                );


        assertFalse(
                result.valid()
        );

        assertEquals(
                NodeRecordError.INVALID_SIGNATURE,
                result.error()
        );
    }


    @Test
    void shouldRejectInvalidSignature()
            throws Exception {

        KeyPair owner =
                identity();

        Instant now =
                Instant.now();


        NodeRecord valid =
                record(
                        owner,
                        now,
                        4
                );


        NodeRecord forged =
                new NodeRecord(
                        valid.nodeId(),
                        valid.identityPublicKey(),
                        valid.addresses(),
                        valid.sequenceNumber(),
                        valid.issuedAtEpochMs(),
                        valid.expiresAtEpochMs(),
                        Base64
                                .getEncoder()
                                .encodeToString(
                                        new byte[64]
                                )
                );


        NodeRecordValidationResult result =
                NodeRecordValidator.validate(
                        forged,
                        NodeRecordKey.forNodeId(
                                forged.nodeId()
                        ),
                        now
                );


        assertFalse(
                result.valid()
        );

        assertEquals(
                NodeRecordError.INVALID_SIGNATURE,
                result.error()
        );
    }


    @Test
    void shouldRejectExpiredRecord()
            throws Exception {

        KeyPair owner =
                identity();

        Instant now =
                Instant.now();


        NodeRecord record =
                NodeRecordSigner.create(
                        owner,
                        List.of(
                                "tcp://127.0.0.1:9001"
                        ),
                        5,
                        now.minusSeconds(
                                200
                        ),
                        now.minusSeconds(
                                20
                        )
                );


        NodeRecordValidationResult result =
                NodeRecordValidator.validate(
                        record,
                        NodeRecordKey.forNodeId(
                                record.nodeId()
                        ),
                        now
                );


        assertFalse(
                result.valid()
        );

        assertEquals(
                NodeRecordError.EXPIRED,
                result.error()
        );
    }


    @Test
    void shouldRejectRollback()
            throws Exception {

        KeyPair owner =
                identity();

        Instant now =
                Instant.now();


        NodeRecord record =
                record(
                        owner,
                        now,
                        6
                );


        NodeRecordValidationResult result =
                NodeRecordValidator.validate(
                        record,
                        NodeRecordKey.forNodeId(
                                record.nodeId()
                        ),
                        now,
                        7L
                );


        assertFalse(
                result.valid()
        );

        assertEquals(
                NodeRecordError.ROLLBACK,
                result.error()
        );
    }


    @Test
    void shouldRejectInvalidAddress()
            throws Exception {

        KeyPair owner =
                identity();

        Instant now =
                Instant.now();


        NodeRecord record =
                NodeRecordSigner.create(
                        owner,
                        List.of(
                                "http://127.0.0.1:9001"
                        ),
                        8,
                        now.minusSeconds(
                                1
                        ),
                        now.plusSeconds(
                                179
                        )
                );


        NodeRecordValidationResult result =
                NodeRecordValidator.validate(
                        record,
                        NodeRecordKey.forNodeId(
                                record.nodeId()
                        ),
                        now
                );


        assertFalse(
                result.valid()
        );

        assertEquals(
                NodeRecordError.INVALID_ADDRESS,
                result.error()
        );
    }


    private static NodeRecord record(
            KeyPair owner,
            Instant now,
            long sequence
    ) {

        return NodeRecordSigner.create(
                owner,
                List.of(
                        "tcp://127.0.0.1:9001"
                ),
                sequence,
                now.minusSeconds(
                        1
                ),
                now.plusSeconds(
                        179
                )
        );
    }


    private static KeyPair identity()
            throws Exception {

        KeyPairGenerator generator =
                KeyPairGenerator.getInstance(
                        "Ed25519"
                );

        return generator.generateKeyPair();
    }
}