package ru.secureoverlay.secure_overlay.dht.record;

import org.junit.jupiter.api.Test;

import ru.secureoverlay.secure_overlay.dht.Contact;
import ru.secureoverlay.secure_overlay.dht.RoutingTable;
import ru.secureoverlay.secure_overlay.dht.rpc.FindNodeResponse;
import ru.secureoverlay.secure_overlay.dht.rpc.FindValueResponse;
import ru.secureoverlay.secure_overlay.dht.rpc.StoreResponse;
import ru.secureoverlay.secure_overlay.dht.storage.DhtRecord;
import ru.secureoverlay.secure_overlay.dht.storage.DhtStorageService;
import ru.secureoverlay.secure_overlay.dht.storage.FindValueService;
import ru.secureoverlay.secure_overlay.identity.NodeId;
import ru.secureoverlay.secure_overlay.transport.DhtRpc;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Signature;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NodeRecordSecurityIntegrationTest {

    @Test
    void shouldStoreValidNodeRecordUnderDerivedKey()
            throws Exception {

        KeyPair owner = generateIdentity();


        Instant now = Instant.now();


        NodeRecord record = validRecord(
                        owner,
                        1,
                        now,
                        "tcp://127.0.0.1:9201"
                );


        String requestedKey =
                NodeRecordKey.forNodeId(
                        record.nodeId()
                );


        RoutingTable routingTable =
                new RoutingTable(
                        nodeId(0),
                        3
                );


        NodeRecordStore store =
                new NodeRecordStore();


        DhtStorageService service =
                new DhtStorageService(
                        store,
                        routingTable,
                        3
                );


        NodeRecordStoreResult result =
                service.store(
                        requestedKey,
                        record
                );


        assertEquals(
                NodeRecordStoreResult.STORED,
                result
        );


        FindValueResponse response =
                service.findValue(
                        requestedKey
                );


        assertTrue(
                response.found()
        );


        assertNotNull(
                response.nodeRecord()
        );


        assertEquals(
                record,
                response.nodeRecord()
        );
    }


    @Test
    void shouldRejectAttackerRecordStoredUnderVictimKey()
            throws Exception {

        KeyPair victim =
                generateIdentity();


        KeyPair attacker =
                generateIdentity();


        Instant now =
                Instant.now();


        NodeRecord victimRecord = validRecord(
                        victim,
                        1,
                        now,
                        "tcp://127.0.0.1:9201"
                );


        NodeRecord attackerRecord = validRecord(
                        attacker,
                        1,
                        now,
                        "tcp://127.0.0.1:9202"
                );


        String victimKey = NodeRecordKey.forNodeId(
                        victimRecord.nodeId()
                );


        RoutingTable routingTable = new RoutingTable(
                        nodeId(0),
                        3
                );


        DhtStorageService service = new DhtStorageService(
                        new NodeRecordStore(),
                        routingTable,
                        3
                );



        NodeRecordStoreResult result = service.store(
                        victimKey,
                        attackerRecord
                );


        assertEquals(
                NodeRecordStoreResult.REQUESTED_KEY_MISMATCH,
                result
        );


        assertFalse(
                service
                        .findValue(
                                victimKey
                        )
                        .found()
        );
    }


    @Test
    void shouldRejectValidAttackerRecordReturnedForVictimRequest()
            throws Exception {

        KeyPair victim =
                generateIdentity();


        KeyPair attacker =
                generateIdentity();


        Instant now =
                Instant.now();


        NodeRecord victimRecord =
                validRecord(
                        victim,
                        1,
                        now,
                        "tcp://127.0.0.1:9301"
                );


        NodeRecord attackerRecord =
                validRecord(
                        attacker,
                        1,
                        now,
                        "tcp://127.0.0.1:9302"
                );


        String victimKey =
                NodeRecordKey.forNodeId(
                        victimRecord.nodeId()
                );


        RoutingTable routingTable =
                new RoutingTable(
                        nodeId(0),
                        3
                );



        Contact maliciousPeer =
                new Contact(
                        nodeId(10),
                        "127.0.0.1",
                        9400,
                        Instant.now()
                );


        routingTable.addOrRefresh(
                maliciousPeer
        );



        DhtRpc maliciousRpc =
                new MaliciousRpc(
                        attackerRecord
                );


        FindValueService service =
                new FindValueService(
                        routingTable,
                        maliciousRpc,
                        3
                );


        NodeRecord result =
                service.findNodeRecord(
                        victimKey
                );



        assertNull(
                result
        );
    }


    private static final class MaliciousRpc
            implements DhtRpc {

        private final NodeRecord attackerRecord;


        private MaliciousRpc(
                NodeRecord attackerRecord
        ) {

            this.attackerRecord =
                    attackerRecord;
        }


        @Override
        public boolean ping(
                String host,
                int port
        ) {

            return true;
        }


        @Override
        public FindNodeResponse findNode(
                String host,
                int port,
                NodeId target
        ) {

            return new FindNodeResponse(
                    List.of()
            );
        }


        @Override
        public StoreResponse store(
                String host,
                int port,
                DhtRecord record
        ) {

            throw new UnsupportedOperationException(
                    "Legacy STORE is not used"
            );
        }


        @Override
        public FindValueResponse findValue(
                String host,
                int port,
                String key
        ) {

            return new FindValueResponse(
                    true,
                    null,
                    attackerRecord,
                    List.of()
            );
        }
    }



    private static NodeRecord validRecord(
            KeyPair identity,
            long sequence,
            Instant now,
            String address
    ) throws Exception {

        String publicKey =
                Base64.getEncoder()
                        .encodeToString(
                                identity
                                        .getPublic()
                                        .getEncoded()
                        );


        String nodeId =
                nodeIdForPublicKey(
                        identity
                                .getPublic()
                                .getEncoded()
                );


        long issuedAt =
                now.toEpochMilli();



        long expiresAt =
                now
                        .plusSeconds(180)
                        .toEpochMilli();


        List<String> addresses = List.of(
                        address
                );


        byte[] canonical = canonicalBytes(
                        nodeId,
                        publicKey,
                        addresses,
                        sequence,
                        issuedAt,
                        expiresAt
                );


        Signature signer = Signature.getInstance("Ed25519");


        signer.initSign(identity.getPrivate());


        signer.update(canonical);


        String signature = Base64.getEncoder()
                        .encodeToString(
                                signer.sign()
                        );


        return new NodeRecord(
                nodeId,
                publicKey,
                addresses,
                sequence,
                issuedAt,
                expiresAt,
                signature
        );
    }


    private static byte[] canonicalBytes(
            String nodeId,
            String identityPublicKey,
            List<String> addresses,
            long sequenceNumber,
            long issuedAt,
            long expiresAt
    ) throws IOException {

        ByteArrayOutputStream bytes =
                new ByteArrayOutputStream();


        try (DataOutputStream output =
                     new DataOutputStream(
                             bytes
                     )) {

            writeString(
                    output,
                    nodeId
            );


            writeString(
                    output,
                    identityPublicKey
            );


            output.writeInt(
                    addresses.size()
            );


            for (String address :
                    addresses) {

                writeString(
                        output,
                        address
                );
            }


            output.writeLong(sequenceNumber);


            output.writeLong(issuedAt);


            output.writeLong(expiresAt);
        }


        return bytes.toByteArray();
    }


    private static void writeString(
            DataOutputStream output,
            String value
    ) throws IOException {

        byte[] data = value.getBytes(StandardCharsets.UTF_8);


        output.writeInt(
                data.length
        );


        output.write(
                data
        );
    }


    private static String nodeIdForPublicKey(
            byte[] publicKey
    ) throws Exception {

        byte[] digest =
                MessageDigest
                        .getInstance(
                                "SHA-256"
                        )
                        .digest(
                                publicKey
                        );


        return toHex(
                digest
        );
    }


    private static KeyPair generateIdentity()
            throws Exception {

        KeyPairGenerator generator =
                KeyPairGenerator.getInstance(
                        "Ed25519"
                );


        return generator.generateKeyPair();
    }


    private static NodeId nodeId(int value) {

        byte[] bytes =
                new byte[
                        NodeId.LENGTH_BYTES
                        ];


        bytes[bytes.length - 1] =
                (byte) value;


        return new NodeId(
                bytes
        );
    }


    private static String toHex(byte[] data) {

        StringBuilder builder = new StringBuilder(data.length * 2
        );


        for (byte value : data) {

            builder.append(String.format(
                            "%02x",
                            value & 0xff
                    )
            );
        }


        return builder.toString();
    }
}