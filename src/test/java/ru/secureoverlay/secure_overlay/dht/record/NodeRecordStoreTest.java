package ru.secureoverlay.secure_overlay.dht.record;

import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NodeRecordStoreTest {

    @Test
    void shouldStoreAndReadValidRecord()
            throws Exception {

        NodeRecordStore store =
                new NodeRecordStore();


        KeyPair owner =
                identity();


        Instant now =
                Instant.now();


        NodeRecord record =
                record(
                        owner,
                        now,
                        1,
                        "tcp://127.0.0.1:9001"
                );


        String key =
                NodeRecordKey.forNodeId(
                        record.nodeId()
                );


        assertEquals(
                NodeRecordStoreResult.STORED,
                store.put(
                        key,
                        record,
                        now
                )
        );


        NodeRecord loaded =
                store.get(
                                key,
                                now
                        )
                        .orElseThrow();


        assertEquals(
                record,
                loaded
        );
    }


    @Test
    void shouldRejectRecordUnderVictimKey()
            throws Exception {

        NodeRecordStore store =
                new NodeRecordStore();


        KeyPair attacker =
                identity();

        KeyPair victim =
                identity();


        Instant now =
                Instant.now();


        NodeRecord attackerRecord =
                record(
                        attacker,
                        now,
                        1,
                        "tcp://127.0.0.1:9001"
                );


        String victimNodeId =
                NodeRecordSigner
                        .nodeIdForPublicKey(
                                victim
                                        .getPublic()
                                        .getEncoded()
                        );


        String victimKey =
                NodeRecordKey.forNodeId(
                        victimNodeId
                );


        assertEquals(
                NodeRecordStoreResult
                        .REQUESTED_KEY_MISMATCH,
                store.put(
                        victimKey,
                        attackerRecord,
                        now
                )
        );


        assertTrue(
                store.get(
                        victimKey,
                        now
                ).isEmpty()
        );
    }


    @Test
    void shouldUpdateToHigherSequence()
            throws Exception {

        NodeRecordStore store =
                new NodeRecordStore();


        KeyPair owner =
                identity();

        Instant now =
                Instant.now();


        NodeRecord first =
                record(
                        owner,
                        now,
                        1,
                        "tcp://127.0.0.1:9001"
                );


        NodeRecord second =
                record(
                        owner,
                        now.plusSeconds(
                                1
                        ),
                        2,
                        "tcp://127.0.0.1:9002"
                );


        String key =
                NodeRecordKey.forNodeId(
                        first.nodeId()
                );


        assertEquals(
                NodeRecordStoreResult.STORED,
                store.put(
                        key,
                        first,
                        now
                )
        );


        assertEquals(
                NodeRecordStoreResult.UPDATED,
                store.put(
                        key,
                        second,
                        now.plusSeconds(
                                1
                        )
                )
        );


        assertEquals(
                2,
                store.get(
                                key,
                                now.plusSeconds(
                                        1
                                )
                        )
                        .orElseThrow()
                        .sequenceNumber()
        );
    }


    @Test
    void shouldRejectRollback()
            throws Exception {

        NodeRecordStore store =
                new NodeRecordStore();


        KeyPair owner =
                identity();

        Instant now =
                Instant.now();


        NodeRecord newer =
                record(
                        owner,
                        now,
                        10,
                        "tcp://127.0.0.1:9002"
                );


        NodeRecord older =
                record(
                        owner,
                        now,
                        9,
                        "tcp://127.0.0.1:9001"
                );


        String key =
                NodeRecordKey.forNodeId(
                        newer.nodeId()
                );


        assertEquals(
                NodeRecordStoreResult.STORED,
                store.put(
                        key,
                        newer,
                        now
                )
        );


        assertEquals(
                NodeRecordStoreResult.ROLLBACK,
                store.put(
                        key,
                        older,
                        now
                )
        );


        assertEquals(
                10,
                store.get(
                                key,
                                now
                        )
                        .orElseThrow()
                        .sequenceNumber()
        );
    }


    @Test
    void shouldRejectSameSequenceWithDifferentContent()
            throws Exception {

        NodeRecordStore store =
                new NodeRecordStore();


        KeyPair owner =
                identity();

        Instant now =
                Instant.now();


        NodeRecord first =
                record(
                        owner,
                        now,
                        5,
                        "tcp://127.0.0.1:9001"
                );


        NodeRecord conflicting =
                record(
                        owner,
                        now,
                        5,
                        "tcp://127.0.0.1:9999"
                );


        String key =
                NodeRecordKey.forNodeId(
                        first.nodeId()
                );


        assertEquals(
                NodeRecordStoreResult.STORED,
                store.put(
                        key,
                        first,
                        now
                )
        );


        assertEquals(
                NodeRecordStoreResult.VERSION_CONFLICT,
                store.put(
                        key,
                        conflicting,
                        now
                )
        );
    }


    @Test
    void shouldRemoveExpiredRecordOnRead()
            throws Exception {

        NodeRecordStore store =
                new NodeRecordStore();


        KeyPair owner =
                identity();


        Instant issuedAt =
                Instant.now();


        NodeRecord record =
                NodeRecordSigner.create(
                        owner,
                        List.of(
                                "tcp://127.0.0.1:9001"
                        ),
                        1,
                        issuedAt,
                        issuedAt.plusSeconds(
                                120
                        )
                );


        String key =
                NodeRecordKey.forNodeId(
                        record.nodeId()
                );


        assertEquals(
                NodeRecordStoreResult.STORED,
                store.put(
                        key,
                        record,
                        issuedAt.plusSeconds(
                                1
                        )
                )
        );


        Instant afterExpiration =
                issuedAt.plusSeconds(
                        121
                );


        assertTrue(
                store.get(
                        key,
                        afterExpiration
                ).isEmpty()
        );


        assertEquals(
                0,
                store.size(
                        afterExpiration
                )
        );
    }


    @Test
    void shouldReturnAlreadyStoredForSameRecord()
            throws Exception {

        NodeRecordStore store =
                new NodeRecordStore();


        KeyPair owner =
                identity();

        Instant now =
                Instant.now();


        NodeRecord record =
                record(
                        owner,
                        now,
                        1,
                        "tcp://127.0.0.1:9001"
                );


        String key =
                NodeRecordKey.forNodeId(
                        record.nodeId()
                );


        assertEquals(
                NodeRecordStoreResult.STORED,
                store.put(
                        key,
                        record,
                        now
                )
        );


        assertEquals(
                NodeRecordStoreResult.ALREADY_STORED,
                store.put(
                        key,
                        record,
                        now
                )
        );
    }


    private static NodeRecord record(
            KeyPair owner,
            Instant now,
            long sequence,
            String address
    ) {

        return NodeRecordSigner.create(
                owner,
                List.of(
                        address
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