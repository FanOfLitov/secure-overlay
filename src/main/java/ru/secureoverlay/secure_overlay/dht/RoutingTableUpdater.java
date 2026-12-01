package ru.secureoverlay.secure_overlay.dht;

import ru.secureoverlay.secure_overlay.transport.DhtRpc;

public class RoutingTableUpdater {

    private final RoutingTable routingTable;

    private final DhtRpc rpc;


    public RoutingTableUpdater(
            RoutingTable routingTable,
            DhtRpc rpc
    ) {

        this.routingTable =
                routingTable;

        this.rpc =
                rpc;
    }


    public boolean addContact(
            Contact newContact
    ) {

        int bucketIndex =
                routingTable.bucketIndexFor(
                        newContact.nodeId()
                );


        KBucket bucket =
                routingTable.getBucket(
                        bucketIndex
                );


        if (bucket.contains(
                newContact.nodeId()
        )) {

            bucket.addOrRefresh(
                    newContact
            );

            return true;
        }


        if (bucket.size()
                < bucket.capacity()) {

            return bucket.addOrRefresh(
                    newContact
            );
        }


        Contact lru =
                bucket.leastRecentlySeen();


        boolean alive =
                false;


        try {

            /*
             * Contact-based ping.
             *
             * В production DhtRpcClient
             * сверяет TLS public key
             * с lru.nodeId().
             */
            alive =
                    rpc.ping(
                            lru
                    );

        } catch (Exception e) {

            System.err.println(
                    "[ROUTING] LRU peer verification failed: "
                            + lru.nodeId().toHex()
                            + " - "
                            + e.getMessage()
            );
        }


        if (alive) {

            bucket.addOrRefresh(
                    lru
            );

            return false;
        }


        bucket.remove(
                lru.nodeId()
        );


        return bucket.addOrRefresh(
                newContact
        );
    }
}