package ru.secureoverlay.secure_overlay.dht.storage;

import ru.secureoverlay.secure_overlay.dht.Contact;
import ru.secureoverlay.secure_overlay.dht.RoutingTable;
import ru.secureoverlay.secure_overlay.dht.record.NodeRecord;
import ru.secureoverlay.secure_overlay.dht.record.NodeRecordStore;
import ru.secureoverlay.secure_overlay.dht.record.NodeRecordStoreResult;
import ru.secureoverlay.secure_overlay.dht.rpc.ContactMapper;
import ru.secureoverlay.secure_overlay.dht.rpc.FindValueResponse;
import ru.secureoverlay.secure_overlay.identity.NodeId;

import java.time.Instant;
import java.util.List;

public class DhtStorageService {


    private final DhtStore legacyStore;



    private final NodeRecordStore nodeRecordStore;


    private final RoutingTable routingTable;

    private final int contactLimit;


    public DhtStorageService(
            DhtStore legacyStore,
            RoutingTable routingTable,
            int contactLimit
    ) {

        this(
                legacyStore,
                new NodeRecordStore(),
                routingTable,
                contactLimit
        );
    }



    public DhtStorageService(
            NodeRecordStore nodeRecordStore,
            RoutingTable routingTable,
            int contactLimit
    ) {

        this(
                new DhtStore(),
                nodeRecordStore,
                routingTable,
                contactLimit
        );
    }


    private DhtStorageService(
            DhtStore legacyStore,
            NodeRecordStore nodeRecordStore,
            RoutingTable routingTable,
            int contactLimit
    ) {

        if (legacyStore == null) {
            throw new IllegalArgumentException(
                    "Legacy store must not be null"
            );
        }

        if (nodeRecordStore == null) {
            throw new IllegalArgumentException(
                    "NodeRecord store must not be null"
            );
        }

        if (routingTable == null) {
            throw new IllegalArgumentException(
                    "Routing table must not be null"
            );
        }

        if (contactLimit <= 0) {
            throw new IllegalArgumentException(
                    "Contact limit must be positive"
            );
        }


        this.legacyStore =
                legacyStore;

        this.nodeRecordStore =
                nodeRecordStore;

        this.routingTable =
                routingTable;

        this.contactLimit =
                contactLimit;
    }




    public NodeRecordStoreResult store(
            String requestedKey,
            NodeRecord record
    ) {

        return nodeRecordStore.put(
                requestedKey,
                record,
                Instant.now()
        );
    }




    public StoreResult store(
            DhtRecord record
    ) {

        return legacyStore.put(
                record
        );
    }




    public FindValueResponse findValue(
            String key
    ) {


        var nodeRecord = nodeRecordStore.get(
                        key,
                        Instant.now()
                );


        if (nodeRecord.isPresent()) {

            return new FindValueResponse(
                    true,
                    null,
                    nodeRecord.get(),
                    List.of()
            );
        }



        var legacyRecord =
                legacyStore.get(
                        key
                );


        if (legacyRecord.isPresent()) {

            return new FindValueResponse(
                    true,
                    legacyRecord.get(),
                    null,
                    List.of()
            );
        }


        NodeId target =
                targetForKey(
                        key
                );


        List<Contact> closest =
                routingTable.findClosest(
                        target,
                        contactLimit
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


    private NodeId targetForKey(
            String key
    ) {

        if (key != null
                && key.matches(
                "(?i)[0-9a-f]{64}"
        )) {

            return NodeId.fromHex(
                    key
            );
        }



        return DhtKey.fromString(
                key
        );
    }
}