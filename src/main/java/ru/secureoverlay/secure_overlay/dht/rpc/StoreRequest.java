package ru.secureoverlay.secure_overlay.dht.rpc;

import ru.secureoverlay.secure_overlay.dht.record.NodeRecord;
import ru.secureoverlay.secure_overlay.dht.storage.DhtRecord;

public record StoreRequest(

        String requestedKey,

        NodeRecord nodeRecord,

        DhtRecord record

) {


    public StoreRequest(
            String requestedKey,
            NodeRecord nodeRecord
    ) {

        this(
                requestedKey,
                nodeRecord,
                null
        );
    }



    public StoreRequest(
            DhtRecord record
    ) {

        this(
                record == null
                        ? null
                        : record.key(),

                null,

                record
        );
    }


    public boolean containsNodeRecord() {

        return nodeRecord != null;
    }


    public boolean containsLegacyRecord() {

        return record != null;
    }
}