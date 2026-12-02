package ru.secureoverlay.secure_overlay.dht.lookup;

import org.junit.jupiter.api.Test;

import ru.secureoverlay.secure_overlay.dht.Contact;
import ru.secureoverlay.secure_overlay.dht.RoutingTable;
import ru.secureoverlay.secure_overlay.dht.rpc.ContactMapper;
import ru.secureoverlay.secure_overlay.dht.rpc.FindNodeResponse;
import ru.secureoverlay.secure_overlay.dht.rpc.FindValueResponse;
import ru.secureoverlay.secure_overlay.dht.rpc.StoreResponse;
import ru.secureoverlay.secure_overlay.dht.storage.DhtRecord;
import ru.secureoverlay.secure_overlay.identity.NodeId;
import ru.secureoverlay.secure_overlay.transport.DhtRpc;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LookupCandidateFailureIntegrationTest {

    @Test
    void shouldContinueThroughAnotherCandidateWhenOneCandidateFails() {

        NodeId local =
                nodeId(1);

        NodeId targetId =
                nodeId(100);


        RoutingTable table =
                new RoutingTable(
                        local,
                        3
                );


        Contact failedCandidate =
                contact(
                        2,
                        19202
                );


        Contact workingCandidate =
                contact(
                        3,
                        19203
                );


        Contact target =
                new Contact(
                        targetId,
                        "127.0.0.1",
                        19204,
                        Instant.now()
                );


        table.addOrRefresh(
                failedCandidate
        );

        table.addOrRefresh(
                workingCandidate
        );


        DhtRpc rpc =
                new CandidateFailureRpc(
                        failedCandidate.port(),
                        workingCandidate.port(),
                        target
                );


        IterativeNodeLookup lookup =
                new IterativeNodeLookup(
                        table,
                        rpc,
                        2,
                        3
                );


        try {

            NodeLookupResult result =
                    lookup.lookup(
                            targetId
                    );


            assertTrue(
                    result.isFound()
            );


            assertEquals(
                    targetId,
                    result
                            .found()
                            .nodeId()
            );


            /*
             * Оба initial candidates были опрошены:
             * один упал, второй продолжил lookup.
             */
            assertTrue(
                    result.rpcCount()
                            >= 2
            );


            assertTrue(
                    result.iterations()
                            >= 1
            );

        } finally {

            lookup.shutdown();
        }
    }


    private static final class CandidateFailureRpc
            implements DhtRpc {

        private final int failedPort;

        private final int workingPort;

        private final Contact target;


        private CandidateFailureRpc(
                int failedPort,
                int workingPort,
                Contact target
        ) {

            this.failedPort =
                    failedPort;

            this.workingPort =
                    workingPort;

            this.target =
                    target;
        }


        @Override
        public boolean ping(
                String host,
                int port
        ) {

            return port
                    != failedPort;
        }


        @Override
        public FindNodeResponse findNode(
                String host,
                int port,
                NodeId requestedTarget
        ) throws IOException {

            if (port == failedPort) {

                throw new IOException(
                        "Injected lookup candidate failure"
                );
            }


            if (port == workingPort) {

                return new FindNodeResponse(
                        List.of(
                                ContactMapper.toDto(
                                        target
                                )
                        )
                );
            }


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
                    "STORE is not used"
            );
        }


        @Override
        public FindValueResponse findValue(
                String host,
                int port,
                String key
        ) {

            throw new UnsupportedOperationException(
                    "FIND_VALUE is not used"
            );
        }
    }


    private static Contact contact(
            int value,
            int port
    ) {

        return new Contact(
                nodeId(value),
                "127.0.0.1",
                port,
                Instant.now()
        );
    }


    private static NodeId nodeId(
            int value
    ) {

        byte[] bytes =
                new byte[
                        NodeId.LENGTH_BYTES
                        ];


        bytes[
                bytes.length - 1
                ] =
                (byte) value;


        return new NodeId(
                bytes
        );
    }
}
