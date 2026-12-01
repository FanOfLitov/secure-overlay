package ru.secureoverlay.secure_overlay.dht.bootstrap;

import org.junit.jupiter.api.Test;

import ru.secureoverlay.secure_overlay.dht.Contact;
import ru.secureoverlay.secure_overlay.dht.RoutingTable;
import ru.secureoverlay.secure_overlay.dht.lookup.IterativeNodeLookup;
import ru.secureoverlay.secure_overlay.dht.lookup.NodeLookupResult;
import ru.secureoverlay.secure_overlay.dht.record.NodeRecord;
import ru.secureoverlay.secure_overlay.dht.record.NodeRecordKey;
import ru.secureoverlay.secure_overlay.dht.record.NodeRecordStore;
import ru.secureoverlay.secure_overlay.dht.record.NodeRecordStoreResult;
import ru.secureoverlay.secure_overlay.dht.rpc.ContactMapper;
import ru.secureoverlay.secure_overlay.dht.rpc.FindNodeResponse;
import ru.secureoverlay.secure_overlay.dht.rpc.FindValueResponse;
import ru.secureoverlay.secure_overlay.dht.rpc.StoreResponse;
import ru.secureoverlay.secure_overlay.dht.storage.DhtRecord;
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
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class BootstrapSeedFailureIntegrationTest {

    private static final int K = 3;
    private static final int ALPHA = 3;
    private static final int RESULT_LIMIT = 8;

    @Test
    void shouldContinueFindNodeAndFindValueAfterBootstrapSeedStops()
            throws Exception {

        OverlayNetwork network =
                new OverlayNetwork();


        List<TestNode> nodes =
                new ArrayList<>();


        for (int i = 0; i < 5; i++) {

            TestNode node =
                    new TestNode(
                            network,
                            9800 + i
                    );

            nodes.add(
                    node
            );

            network.register(
                    node
            );
        }


        TestNode seed =
                nodes.get(0);

        TestNode seeker =
                nodes.get(1);

        TestNode intermediate1 =
                nodes.get(2);

        TestNode intermediate2 =
                nodes.get(3);

        TestNode target =
                nodes.get(4);


        try {

            /*
             * =========================================
             * 1. FOUR NODES JOIN THROUGH ONE SEED
             * =========================================
             */

            for (int i = 1;
                 i < nodes.size();
                 i++) {

                TestNode node =
                        nodes.get(i);


                BootstrapService bootstrapService =
                        new BootstrapService(
                                node.nodeId,
                                node.routingTable,
                                node.rpc,
                                node.lookup
                        );


                assertDoesNotThrow(
                        () ->
                                bootstrapService.bootstrap(
                                        seed.contact
                                )
                );
            }


            /*
             * Повторный bootstrap/self-lookup после
             * присоединения всех узлов.
             *
             * Теперь seed уже знает остальных
             * участников, поэтому они получают
             * дополнительные DHT contacts.
             */
            for (int i = 1;
                 i < nodes.size();
                 i++) {

                TestNode node =
                        nodes.get(i);


                BootstrapService bootstrapService =
                        new BootstrapService(
                                node.nodeId,
                                node.routingTable,
                                node.rpc,
                                node.lookup
                        );


                bootstrapService.bootstrap(
                        seed.contact
                );
            }


            /*
             * Проверяем, что seeker знает
             * не только bootstrap seed.
             */
            List<Contact> knownBeforeFailure =
                    seeker.routingTable
                            .findClosest(
                                    target.nodeId,
                                    RESULT_LIMIT
                            );


            assertTrue(
                    knownBeforeFailure
                            .stream()
                            .anyMatch(
                                    contact ->
                                            !contact
                                                    .nodeId()
                                                    .equals(
                                                            seed.nodeId
                                                    )
                            ),
                    "Node must know non-seed peers after bootstrap"
            );


            /*
             * =========================================
             * 2. PREPARE FIND_VALUE RECORD
             * =========================================
             */

            NodeRecord targetRecord =
                    validRecord(
                            target.identity,
                            1,
                            Instant.now(),
                            "tcp://127.0.0.1:"
                                    + target.contact.port()
                    );


            String recordKey =
                    NodeRecordKey.forNodeId(
                            targetRecord.nodeId()
                    );


            NodeRecordStoreResult storeResult =
                    target.store.put(
                            recordKey,
                            targetRecord,
                            Instant.now()
                    );


            assertEquals(
                    NodeRecordStoreResult.STORED,
                    storeResult
            );


            /*
             * =========================================
             * 3. STOP BOOTSTRAP NODE
             * =========================================
             */

            seed.alive =
                    false;


            /*
             * Дополнительно удаляем seed и target
             * из routing table seeker.
             *
             * Так тест доказывает, что поиск
             * действительно проходит через
             * промежуточный DHT-узел.
             */
            removeContact(
                    seeker.routingTable,
                    seed.nodeId
            );


            removeContact(
                    seeker.routingTable,
                    target.nodeId
            );


            /*
             * У seeker должны остаться как минимум
             * промежуточные узлы.
             */
            assertTrue(
                    seeker.routingTable
                            .findClosest(
                                    target.nodeId,
                                    RESULT_LIMIT
                            )
                            .stream()
                            .anyMatch(
                                    contact ->
                                            contact
                                                    .nodeId()
                                                    .equals(
                                                            intermediate1.nodeId
                                                    )
                                                    ||
                                                    contact
                                                            .nodeId()
                                                            .equals(
                                                                    intermediate2.nodeId
                                                            )
                            )
            );


            /*
             * =========================================
             * 4. FIND_NODE WITHOUT SEED
             * =========================================
             */

            NodeLookupResult afterSeedStop =
                    seeker.lookup.lookup(
                            target.nodeId
                    );


            assertNotNull(
                    afterSeedStop.found(),
                    "Target must remain discoverable after seed shutdown"
            );


            assertEquals(
                    target.nodeId,
                    afterSeedStop
                            .found()
                            .nodeId()
            );


            /*
             * Убираем target ещё раз.
             *
             * FIND_NODE только что добавил его
             * обратно в routing table.
             *
             * Для FIND_VALUE хотим снова
             * принудительно пройти через
             * intermediate peer.
             */
            removeContact(
                    seeker.routingTable,
                    target.nodeId
            );


            /*
             * =========================================
             * 5. FIND_VALUE WITHOUT SEED
             * =========================================
             */

            FindValueService findValueService =
                    new FindValueService(
                            seeker.routingTable,
                            seeker.rpc,
                            ALPHA
                    );


            NodeRecord foundRecord =
                    findValueService
                            .findNodeRecord(
                                    recordKey
                            );


            assertNotNull(
                    foundRecord,
                    "FIND_VALUE must work after seed shutdown"
            );


            assertEquals(
                    targetRecord.nodeId(),
                    foundRecord.nodeId()
            );


            assertEquals(
                    targetRecord.sequenceNumber(),
                    foundRecord.sequenceNumber()
            );


            /*
             * Bootstrap node по-прежнему DOWN.
             */
            assertFalse(
                    seed.alive
            );


        } finally {

            for (TestNode node :
                    nodes) {

                node.lookup.shutdown();
            }
        }
    }


    private static void removeContact(
            RoutingTable routingTable,
            NodeId nodeId
    ) {

        int bucketIndex =
                routingTable.bucketIndexFor(
                        nodeId
                );


        routingTable
                .getBucket(
                        bucketIndex
                )
                .remove(
                        nodeId
                );
    }


    /*
     * ===============================================
     * TEST OVERLAY NETWORK
     * ===============================================
     */

    private static final class OverlayNetwork {

        private final Map<Integer, TestNode>
                nodesByPort =
                new HashMap<>();


        void register(
                TestNode node
        ) {

            nodesByPort.put(
                    node.contact.port(),
                    node
            );
        }


        TestNode node(
                int port
        ) throws IOException {

            TestNode node =
                    nodesByPort.get(
                            port
                    );


            if (node == null) {

                throw new IOException(
                        "Unknown node port: "
                                + port
                );
            }


            return node;
        }
    }


    private static final class TestNode {

        private final KeyPair identity;

        private final NodeId nodeId;

        private final Contact contact;

        private final RoutingTable routingTable;

        private final NodeRecordStore store;

        private final NodeRpc rpc;

        private final IterativeNodeLookup lookup;

        private boolean alive =
                true;


        private TestNode(
                OverlayNetwork network,
                int port
        ) throws Exception {

            identity =
                    generateIdentity();


            nodeId =
                    NodeId.fromHex(
                            nodeIdForPublicKey(
                                    identity
                                            .getPublic()
                                            .getEncoded()
                            )
                    );


            contact =
                    new Contact(
                            nodeId,
                            "127.0.0.1",
                            port,
                            Instant.now()
                    );


            routingTable =
                    new RoutingTable(
                            nodeId,
                            K
                    );


            store =
                    new NodeRecordStore();


            rpc =
                    new NodeRpc(
                            network,
                            this
                    );


            lookup =
                    new IterativeNodeLookup(
                            routingTable,
                            rpc,
                            ALPHA,
                            RESULT_LIMIT
                    );
        }
    }


    private static final class NodeRpc
            implements DhtRpc {

        private final OverlayNetwork network;

        private final TestNode localNode;


        private NodeRpc(
                OverlayNetwork network,
                TestNode localNode
        ) {

            this.network =
                    network;

            this.localNode =
                    localNode;
        }


        @Override
        public boolean ping(
                String host,
                int port
        ) throws IOException {

            TestNode remote =
                    remote(
                            port
                    );


            /*
             * Удалённый узел узнаёт caller.
             *
             * Это моделирует участие PING
             * в bootstrap/routing update.
             */
            remote.routingTable
                    .addOrRefresh(
                            localNode.contact
                    );


            return true;
        }


        @Override
        public FindNodeResponse findNode(
                String host,
                int port,
                NodeId target
        ) throws IOException {

            TestNode remote =
                    remote(
                            port
                    );


            remote.routingTable
                    .addOrRefresh(
                            localNode.contact
                    );


            List<Contact> closest =
                    remote.routingTable
                            .findClosest(
                                    target,
                                    RESULT_LIMIT
                            )
                            .stream()

                            /*
                             * Не возвращаем caller ему самому.
                             * Это не даёт self-lookup
                             * завершиться мгновенно.
                             */
                            .filter(
                                    contact ->
                                            !contact
                                                    .nodeId()
                                                    .equals(
                                                            localNode.nodeId
                                                    )
                            )

                            .toList();


            return new FindNodeResponse(
                    closest
                            .stream()
                            .map(
                                    ContactMapper::toDto
                            )
                            .toList()
            );
        }


        @Override
        public FindValueResponse findValue(
                String host,
                int port,
                String key
        ) throws IOException {

            TestNode remote =
                    remote(
                            port
                    );


            var record =
                    remote.store.get(
                            key,
                            Instant.now()
                    );


            if (record.isPresent()) {

                return new FindValueResponse(
                        true,
                        null,
                        record.get(),
                        List.of()
                );
            }


            NodeId target =
                    NodeId.fromHex(
                            key
                    );


            List<Contact> closest =
                    remote.routingTable
                            .findClosest(
                                    target,
                                    RESULT_LIMIT
                            );


            return new FindValueResponse(
                    false,
                    null,
                    null,
                    closest
                            .stream()
                            .map(
                                    ContactMapper::toDto
                            )
                            .toList()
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


        private TestNode remote(
                int port
        ) throws IOException {

            TestNode remote =
                    network.node(
                            port
                    );


            if (!remote.alive) {

                throw new IOException(
                        "Node is offline: "
                                + port
                );
            }


            return remote;
        }
    }


    /*
     * ===============================================
     * VALID NODE RECORD
     * ===============================================
     */

    private static NodeRecord validRecord(
            KeyPair identity,
            long sequence,
            Instant now,
            String address
    ) throws Exception {

        String publicKey =
                Base64
                        .getEncoder()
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
                        .plusSeconds(
                                180
                        )
                        .toEpochMilli();


        List<String> addresses =
                List.of(
                        address
                );


        byte[] canonical =
                canonicalBytes(
                        nodeId,
                        publicKey,
                        addresses,
                        sequence,
                        issuedAt,
                        expiresAt
                );


        Signature signer =
                Signature.getInstance(
                        "Ed25519"
                );


        signer.initSign(
                identity.getPrivate()
        );


        signer.update(
                canonical
        );


        String signature =
                Base64
                        .getEncoder()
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


    private static KeyPair generateIdentity()
            throws Exception {

        return KeyPairGenerator
                .getInstance(
                        "Ed25519"
                )
                .generateKeyPair();
    }


    private static String nodeIdForPublicKey(
            byte[] publicKey
    ) throws Exception {

        return toHex(
                MessageDigest
                        .getInstance(
                                "SHA-256"
                        )
                        .digest(
                                publicKey
                        )
        );
    }


    private static byte[] canonicalBytes(
            String nodeId,
            String publicKey,
            List<String> addresses,
            long sequence,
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
                    publicKey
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


            output.writeLong(
                    sequence
            );


            output.writeLong(
                    issuedAt
            );


            output.writeLong(
                    expiresAt
            );
        }


        return bytes.toByteArray();
    }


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


    private static String toHex(
            byte[] data
    ) {

        StringBuilder builder =
                new StringBuilder(
                        data.length * 2
                );


        for (byte value :
                data) {

            builder.append(
                    String.format(
                            "%02x",
                            value & 0xff
                    )
            );
        }


        return builder.toString();
    }
}