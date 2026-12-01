package ru.secureoverlay.secure_overlay.dht.storage;

import ru.secureoverlay.secure_overlay.dht.Contact;
import ru.secureoverlay.secure_overlay.dht.RoutingTable;
import ru.secureoverlay.secure_overlay.dht.rpc.ContactMapper;
import ru.secureoverlay.secure_overlay.dht.rpc.FindValueResponse;
import ru.secureoverlay.secure_overlay.identity.NodeId;
import ru.secureoverlay.secure_overlay.transport.DhtRpc;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static ru.secureoverlay.secure_overlay.dht.XorDistance.between;

public class FindValueService {

    private final RoutingTable routingTable;

    private final DhtRpc rpc;

    private final int alpha;


    public FindValueService(
            RoutingTable routingTable,
            DhtRpc rpc,
            int alpha
    ) {

        if (routingTable == null) {

            throw new IllegalArgumentException(
                    "Routing table must not be null"
            );
        }


        if (rpc == null) {

            throw new IllegalArgumentException(
                    "RPC must not be null"
            );
        }


        if (alpha <= 0) {

            throw new IllegalArgumentException(
                    "Alpha must be positive"
            );
        }


        this.routingTable =
                routingTable;

        this.rpc =
                rpc;

        this.alpha =
                alpha;
    }


    public DhtRecord find(
            String key
    ) {

        if (key == null
                || key.isBlank()) {

            throw new IllegalArgumentException(
                    "DHT key must not be blank"
            );
        }


        NodeId target =
                DhtKey.fromString(
                        key
                );


        Map<NodeId, Contact> candidates =
                new HashMap<>();


        Set<NodeId> queried =
                new HashSet<>();


        routingTable
                .findClosest(
                        target,
                        alpha
                )
                .forEach(
                        contact ->
                                candidates.put(
                                        contact.nodeId(),
                                        contact
                                )
                );


        while (true) {

            var batch =
                    candidates
                            .values()
                            .stream()

                            .filter(
                                    contact ->
                                            !queried.contains(
                                                    contact.nodeId()
                                            )
                            )

                            .sorted(
                                    Comparator.comparing(
                                            contact ->
                                                    between(
                                                            contact.nodeId(),
                                                            target
                                                    )
                                    )
                            )

                            .limit(
                                    alpha
                            )

                            .toList();


            if (batch.isEmpty()) {

                return null;
            }


            for (Contact contact : batch) {

                queried.add(
                        contact.nodeId()
                );


                try {

                    /*
                     * Contact-based RPC:
                     * TLS identity pinning включён.
                     */
                    FindValueResponse response =
                            rpc.findValue(
                                    contact,
                                    key
                            );


                    if (response == null) {

                        continue;
                    }


                    if (response.found()) {

                        DhtRecord record =
                                response.record();


                        /*
                         * Это пока legacy-проверка.
                         *
                         * Следующим патчем заменяем её
                         * на NodeRecordValidator и
                         * обязательную проверку:
                         *
                         * requestedKey ==
                         * SHA-256("node:" || record.nodeId)
                         */
                        if (record != null
                                && DhtRecordSigner.verify(
                                record
                        )
                                && !record.expired()) {

                            return record;
                        }
                    }


                    if (response.contacts() == null) {

                        continue;
                    }


                    for (var dto :
                            response.contacts()) {

                        Contact discovered;

                        try {

                            discovered =
                                    ContactMapper.fromDto(
                                            dto
                                    );

                        } catch (Exception e) {

                            System.err.println(
                                    "[FIND_VALUE] Invalid contact ignored: "
                                            + e.getMessage()
                            );

                            continue;
                        }


                        candidates.putIfAbsent(
                                discovered.nodeId(),
                                discovered
                        );


                        routingTable.addOrRefresh(
                                discovered
                        );
                    }


                } catch (Exception e) {

                    System.err.println(
                            "[FIND_VALUE] Cannot query "
                                    + contact.nodeId().toHex()
                                    + ": "
                                    + e.getMessage()
                    );
                }
            }
        }
    }
}