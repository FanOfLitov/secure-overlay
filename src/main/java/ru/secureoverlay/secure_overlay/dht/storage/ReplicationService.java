package ru.secureoverlay.secure_overlay.dht.storage;

import ru.secureoverlay.secure_overlay.dht.Contact;
import ru.secureoverlay.secure_overlay.dht.lookup.IterativeNodeLookup;
import ru.secureoverlay.secure_overlay.dht.lookup.NodeLookupResult;
import ru.secureoverlay.secure_overlay.dht.record.NodeRecord;
import ru.secureoverlay.secure_overlay.dht.record.NodeRecordKey;
import ru.secureoverlay.secure_overlay.dht.rpc.StoreResponse;
import ru.secureoverlay.secure_overlay.identity.NodeId;
import ru.secureoverlay.secure_overlay.transport.DhtRpc;

import java.util.List;

public class ReplicationService {

    private static final int REQUIRED_CONFIRMATIONS = 2;

    private final IterativeNodeLookup lookup;

    private final DhtRpc rpc;

    private final int replicationFactor;


    public ReplicationService(
            IterativeNodeLookup lookup,
            DhtRpc rpc,
            int replicationFactor
    ) {

        if (lookup == null) {
            throw new IllegalArgumentException(
                    "Lookup must not be null"
            );
        }

        if (rpc == null) {
            throw new IllegalArgumentException(
                    "RPC must not be null"
            );
        }

        if (replicationFactor <= 0) {
            throw new IllegalArgumentException(
                    "Replication factor must be positive"
            );
        }


        this.lookup =
                lookup;

        this.rpc =
                rpc;

        this.replicationFactor =
                replicationFactor;
    }


    /*
     * =================================================
     * NEW NODE RECORD REPLICATION
     * =================================================
     */

    public ReplicationResult replicate(
            NodeRecord record
    ) {

        if (record == null) {
            throw new IllegalArgumentException(
                    "NodeRecord must not be null"
            );
        }


        String requestedKey =
                NodeRecordKey.forNodeId(
                        record.nodeId()
                );


        NodeId target =
                NodeId.fromHex(
                        requestedKey
                );


        NodeLookupResult lookupResult =
                lookup.lookup(
                        target
                );


        List<Contact> holders =
                lookupResult
                        .closest()
                        .stream()
                        .limit(
                                replicationFactor
                        )
                        .toList();


        int successful =
                0;


        for (Contact contact : holders) {

            try {

                StoreResponse response =
                        rpc.store(
                                contact,
                                requestedKey,
                                record
                        );


                if (response.stored()) {

                    successful++;


                    System.out.println(
                            "[REPLICATION] NodeRecord ACK from "
                                    + contact
                                    .nodeId()
                                    .toHex()
                    );
                }


            } catch (Exception e) {

                /*
                 * Один неработающий holder
                 * НЕ завершает replication.
                 *
                 * Сначала пробуем остальные
                 * replicas, потом проверяем quorum.
                 */
                System.err.println(
                        "[REPLICATION] NodeRecord STORE failed at "
                                + contact.nodeId().toHex()
                                + " ("
                                + contact.host()
                                + ":"
                                + contact.port()
                                + ") - "
                                + e.getMessage()
                );
            }
        }


        int required =
                requiredConfirmations();


        System.out.println(
                "[REPLICATION] NodeRecord replicas="
                        + holders.size()
                        + ", confirmations="
                        + successful
                        + ", required="
                        + required
        );


        /*
         * R=3:
         *
         * 3/3 -> success
         * 2/3 -> success
         * 1/3 -> failure
         * 0/3 -> failure
         */
        if (successful < required) {

            throw new IllegalStateException(
                    "Replication quorum not reached: "
                            + successful
                            + "/"
                            + required
                            + " confirmations"
            );
        }


        return new ReplicationResult(
                holders.size(),
                successful,
                replicationFactor
        );
    }


    public int requiredConfirmations() {

        if (replicationFactor == 1) {

            return 1;
        }


        return Math.min(
                REQUIRED_CONFIRMATIONS,
                replicationFactor
        );
    }


    /*
     * =================================================
     * LEGACY REPLICATION
     * =================================================
     *
     * Пока оставляем только для старых тестов
     * и обратной совместимости.
     */

    public ReplicationResult replicate(
            DhtRecord record
    ) {

        if (record == null) {
            throw new IllegalArgumentException(
                    "Legacy DhtRecord must not be null"
            );
        }


        NodeId target =
                DhtKey.fromString(
                        record.key()
                );


        NodeLookupResult lookupResult =
                lookup.lookup(
                        target
                );


        List<Contact> holders =
                lookupResult
                        .closest()
                        .stream()
                        .limit(
                                replicationFactor
                        )
                        .toList();


        int successful =
                0;


        for (Contact contact : holders) {

            try {

                StoreResponse response =
                        rpc.store(
                                contact,
                                record
                        );


                if (response.stored()) {

                    successful++;
                }


            } catch (Exception e) {

                /*
                 * Legacy-код пока сохраняем
                 * в прежнем tolerant режиме.
                 */
                System.err.println(
                        "[REPLICATION] Legacy STORE failed at "
                                + contact.host()
                                + ":"
                                + contact.port()
                                + " - "
                                + e.getMessage()
                );
            }
        }


        return new ReplicationResult(
                holders.size(),
                successful,
                replicationFactor
        );
    }
}