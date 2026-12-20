package ru.secureoverlay.secure_overlay.transport;

import ru.secureoverlay.secure_overlay.dht.Contact;
import ru.secureoverlay.secure_overlay.dht.rpc.*;
import ru.secureoverlay.secure_overlay.dht.storage.DhtRecord;
import ru.secureoverlay.secure_overlay.identity.NodeId;
import ru.secureoverlay.secure_overlay.protocol.*;
import ru.secureoverlay.secure_overlay.security.tls.PeerIdentityBinding;
import ru.secureoverlay.secure_overlay.dht.record.NodeRecord;
import javax.net.SocketFactory;
import javax.net.ssl.SSLSocket;
import java.io.IOException;
import java.net.Socket;
import java.util.UUID;

public class DhtRpcClient implements DhtRpc {

    private final SocketFactory socketFactory;
    private final int socketTimeoutMs;
    private java.util.function.IntSupplier listenPort = () -> 0;
    public void setListenPortSupplier(java.util.function.IntSupplier value) { listenPort=java.util.Objects.requireNonNull(value); }

    public DhtRpcClient(SocketFactory socketFactory) { this(socketFactory,5000); }
    public DhtRpcClient(SocketFactory socketFactory,int socketTimeoutMs) {
        if (!(socketFactory instanceof javax.net.ssl.SSLSocketFactory)) throw new IllegalArgumentException("TLS socket factory required");
        if(socketTimeoutMs<=0) throw new IllegalArgumentException("socketTimeoutMs");
        this.socketFactory=socketFactory; this.socketTimeoutMs=socketTimeoutMs;
    }




    /*
     * Compatibility signatures without Contact are deliberately rejected by
     * PeerSocketConnector before opening a socket. Only the Contact API is usable.
     */
    @Override
    public boolean ping(
            String host,
            int port
    ) throws IOException {

        return ping(
                host,
                port,
                null
        );
    }


    @Override
    public boolean ping(
            Contact peer
    ) throws IOException {

        return ping(
                peer.host(),
                peer.port(),
                peer.nodeId()
        );
    }


    private boolean ping(
            String host,
            int port,
            NodeId expectedPeerNodeId
    ) throws IOException {

        try (Socket socket =
                     createSocket(
                             host,
                             port,
                             expectedPeerNodeId
                     )) {

            socket.setSoTimeout(socketTimeoutMs);


            FrameEncoder encoder =
                    new FrameEncoder();

            FrameDecoder decoder =
                    new FrameDecoder();


            Frame ping =
                    new Frame(
                            (byte) 1,
                            FrameType.PING,
                            (short) 0,
                            UUID.randomUUID(),
                            new byte[0]
                    );


            socket.getOutputStream()
                    .write(
                            encoder.encode(
                                    ping
                            )
                    );

            socket.getOutputStream()
                    .flush();


            Frame response =
                    decoder.decode(
                            socket.getInputStream()
                    );


            RpcValidator.validateResponse(
                    ping,
                    response
            );


            return response.type()
                    == FrameType.PONG;
        }
    }


    @Override
    public FindNodeResponse findNode(
            String host,
            int port,
            NodeId target
    ) throws IOException {

        return findNode(
                host,
                port,
                null,
                target
        );
    }


    @Override
    public FindNodeResponse findNode(
            Contact peer,
            NodeId target
    ) throws IOException {

        return findNode(
                peer.host(),
                peer.port(),
                peer.nodeId(),
                target
        );
    }


    private FindNodeResponse findNode(
            String host,
            int port,
            NodeId expectedPeerNodeId,
            NodeId target
    ) throws IOException {

        try (Socket socket =
                     createSocket(
                             host,
                             port,
                             expectedPeerNodeId
                     )) {

            socket.setSoTimeout(socketTimeoutMs);


            FrameEncoder encoder =
                    new FrameEncoder();

            FrameDecoder decoder =
                    new FrameDecoder();

            JsonPayloadCodec jsonCodec =
                    new JsonPayloadCodec();


            FindNodeRequest requestPayload =
                    new FindNodeRequest(target.toHex(), listenPort.getAsInt());


            UUID requestId =
                    UUID.randomUUID();


            Frame request =
                    new Frame(
                            (byte) 1,
                            FrameType.FIND_NODE_REQUEST,
                            (short) 0,
                            requestId,
                            jsonCodec.encode(
                                    requestPayload
                            )
                    );


            socket.getOutputStream()
                    .write(
                            encoder.encode(
                                    request
                            )
                    );

            socket.getOutputStream()
                    .flush();


            Frame response =
                    decoder.decode(
                            socket.getInputStream()
                    );


            RpcValidator.validateResponse(
                    request,
                    response
            );


            if (response.type()
                    != FrameType.FIND_NODE_RESPONSE) {

                throw new IOException(
                        "Expected FIND_NODE_RESPONSE, got "
                                + response.type()
                );
            }


            return jsonCodec.decode(
                    response.payload(),
                    FindNodeResponse.class
            );
        }
    }


    @Override
    public StoreResponse store(
            String host,
            int port,
            DhtRecord record
    ) throws IOException {

        return store(
                host,
                port,
                null,
                record
        );
    }


    public StoreResponse store(
            Contact peer,
            DhtRecord record
    ) throws IOException {

        return store(
                peer.host(),
                peer.port(),
                peer.nodeId(),
                record
        );
    }


    private StoreResponse store(
            String host,
            int port,
            NodeId expectedPeerNodeId,
            DhtRecord record
    ) throws IOException {

        JsonPayloadCodec codec =
                new JsonPayloadCodec();


        StoreRequest storeRequest =
                new StoreRequest(
                        record
                );


        Frame response =
                request(
                        host,
                        port,
                        expectedPeerNodeId,
                        FrameType.STORE_REQUEST,
                        codec.encode(
                                storeRequest
                        )
                );


        if (response.type()
                != FrameType.STORE_RESPONSE) {

            throw new IOException(
                    "Expected STORE_RESPONSE, got "
                            + response.type()
            );
        }


        return codec.decode(
                response.payload(),
                StoreResponse.class
        );
    }


    @Override
    public FindValueResponse findValue(
            String host,
            int port,
            String key
    ) throws IOException {

        return findValue(
                host,
                port,
                null,
                key
        );
    }

    @Override
    public StoreResponse store(
            String host,
            int port,
            String requestedKey,
            NodeRecord record
    ) throws IOException {

        return storeNodeRecord(
                host,
                port,
                null,
                requestedKey,
                record
        );
    }


    @Override
    public StoreResponse store(
            Contact peer,
            String requestedKey,
            NodeRecord record
    ) throws IOException {

        return storeNodeRecord(
                peer.host(),
                peer.port(),
                peer.nodeId(),
                requestedKey,
                record
        );
    }


    private StoreResponse storeNodeRecord(
            String host,
            int port,
            NodeId expectedPeerNodeId,
            String requestedKey,
            NodeRecord record
    ) throws IOException {

        if (requestedKey == null
                || requestedKey.isBlank()) {

            throw new IllegalArgumentException(
                    "Requested DHT key must not be blank"
            );
        }


        if (record == null) {

            throw new IllegalArgumentException(
                    "NodeRecord must not be null"
            );
        }


        JsonPayloadCodec codec =
                new JsonPayloadCodec();


        StoreRequest storeRequest =
                new StoreRequest(
                        requestedKey,
                        record
                );


        Frame response =
                request(
                        host,
                        port,
                        expectedPeerNodeId,
                        FrameType.STORE_REQUEST,
                        codec.encode(
                                storeRequest
                        )
                );


        if (response.type()
                != FrameType.STORE_RESPONSE) {

            throw new IOException(
                    "Expected STORE_RESPONSE, got "
                            + response.type()
            );
        }


        return codec.decode(
                response.payload(),
                StoreResponse.class
        );
    }


    public FindValueResponse findValue(
            Contact peer,
            String key
    ) throws IOException {

        return findValue(
                peer.host(),
                peer.port(),
                peer.nodeId(),
                key
        );
    }


    private FindValueResponse findValue(
            String host,
            int port,
            NodeId expectedPeerNodeId,
            String key
    ) throws IOException {

        JsonPayloadCodec codec =
                new JsonPayloadCodec();


        FindValueRequest request =
                new FindValueRequest(
                        key
                );


        Frame response =
                request(
                        host,
                        port,
                        expectedPeerNodeId,
                        FrameType.FIND_VALUE_REQUEST,
                        codec.encode(
                                request
                        )
                );


        if (response.type()
                != FrameType.FIND_VALUE_RESPONSE) {

            throw new IOException(
                    "Expected FIND_VALUE_RESPONSE, got "
                            + response.type()
            );
        }


        return codec.decode(
                response.payload(),
                FindValueResponse.class
        );
    }


    private Frame request(
            String host,
            int port,
            NodeId expectedPeerNodeId,
            FrameType type,
            byte[] payload
    ) throws IOException {

        try (Socket socket =
                     createSocket(
                             host,
                             port,
                             expectedPeerNodeId
                     )) {

            socket.setSoTimeout(socketTimeoutMs);


            FrameEncoder encoder =
                    new FrameEncoder();

            FrameDecoder decoder =
                    new FrameDecoder();


            Frame request =
                    new Frame(
                            (byte) 1,
                            type,
                            (short) 0,
                            UUID.randomUUID(),
                            payload
                    );


            socket.getOutputStream()
                    .write(
                            encoder.encode(
                                    request
                            )
                    );

            socket.getOutputStream()
                    .flush();


            Frame response =
                    decoder.decode(
                            socket.getInputStream()
                    );


            RpcValidator.validateResponse(
                    request,
                    response
            );


            return response;
        }
    }


    private Socket createSocket(String host, int port, NodeId expectedPeerNodeId) throws IOException {
        return PeerSocketConnector.connect(socketFactory, host, port,
                expectedPeerNodeId, socketTimeoutMs);
    }

    @Override public boolean requiresTargetVerification() { return true; }
}
