package ru.secureoverlay.secure_overlay.transport;

import ru.secureoverlay.secure_overlay.dht.Contact;
import ru.secureoverlay.secure_overlay.dht.rpc.FindNodeResponse;
import ru.secureoverlay.secure_overlay.dht.rpc.FindValueResponse;
import ru.secureoverlay.secure_overlay.dht.rpc.StoreResponse;
import ru.secureoverlay.secure_overlay.dht.storage.DhtRecord;
import ru.secureoverlay.secure_overlay.identity.NodeId;
import ru.secureoverlay.secure_overlay.dht.record.NodeRecord;

import java.io.IOException;

public interface DhtRpc {

    /** Algorithm-only fixtures need not perform a network identity check. */
    default boolean requiresTargetVerification() { return false; }

    boolean ping(
            String host,
            int port
    ) throws IOException;


    FindNodeResponse findNode(
            String host,
            int port,
            NodeId target
    ) throws IOException;


    StoreResponse store(
            String host,
            int port,
            DhtRecord record
    ) throws IOException;


    FindValueResponse findValue(
            String host,
            int port,
            String key
    ) throws IOException;


    /*
     * Contact-based API.
     *
     * Production DhtRpcClient переопределяет
     * эти методы и выполняет TLS NodeID pinning.
     *
     * FakeRpc из unit-тестов могут ничего
     * дополнительно не реализовывать.
     */

    default boolean ping(
            Contact peer
    ) throws IOException {

        return ping(
                peer.host(),
                peer.port()
        );
    }


    default FindNodeResponse findNode(
            Contact peer,
            NodeId target
    ) throws IOException {

        return findNode(
                peer.host(),
                peer.port(),
                target
        );
    }


    default StoreResponse store(
            Contact peer,
            DhtRecord record
    ) throws IOException {

        return store(
                peer.host(),
                peer.port(),
                record
        );
    }


    default FindValueResponse findValue(
            Contact peer,
            String key
    ) throws IOException {

        return findValue(
                peer.host(),
                peer.port(),
                key
        );
    }


    default StoreResponse store(
            String host,
            int port,
            String requestedKey,
            NodeRecord record
    ) throws IOException {

        throw new UnsupportedOperationException(
                "NodeRecord STORE is not implemented"
        );
    }


    default StoreResponse store(
            Contact peer,
            String requestedKey,
            NodeRecord record
    ) throws IOException {

        return store(
                peer.host(),
                peer.port(),
                requestedKey,
                record
        );
    }
}