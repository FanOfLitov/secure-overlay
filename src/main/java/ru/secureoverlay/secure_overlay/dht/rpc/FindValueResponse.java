package ru.secureoverlay.secure_overlay.dht.rpc;

import ru.secureoverlay.secure_overlay.dht.record.NodeRecord;
import ru.secureoverlay.secure_overlay.dht.storage.DhtRecord;

import java.util.List;

public record FindValueResponse(

        boolean found,

        DhtRecord record,


        NodeRecord nodeRecord,

        List<ContactDto> contacts

) {


    public FindValueResponse(
            boolean found,
            DhtRecord record,
            List<ContactDto> contacts
    ) {

        this(
                found,
                record,
                null,
                contacts
        );
    }
}