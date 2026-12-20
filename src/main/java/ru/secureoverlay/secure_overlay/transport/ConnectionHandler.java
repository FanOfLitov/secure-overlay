package ru.secureoverlay.secure_overlay.transport;

import ru.secureoverlay.secure_overlay.dht.FindNodeService;
import ru.secureoverlay.secure_overlay.dht.RoutingTable;
import ru.secureoverlay.secure_overlay.dht.rpc.FindNodeRequest;
import ru.secureoverlay.secure_overlay.dht.rpc.FindNodeResponse;
import ru.secureoverlay.secure_overlay.dht.rpc.FindValueRequest;
import ru.secureoverlay.secure_overlay.dht.rpc.FindValueResponse;
import ru.secureoverlay.secure_overlay.dht.rpc.StoreRequest;
import ru.secureoverlay.secure_overlay.dht.rpc.StoreResponse;
import ru.secureoverlay.secure_overlay.dht.storage.DhtStorageService;
import ru.secureoverlay.secure_overlay.dht.storage.StoreResult;
import ru.secureoverlay.secure_overlay.identity.NodeId;
import ru.secureoverlay.secure_overlay.protocol.Frame;
import ru.secureoverlay.secure_overlay.protocol.FrameDecoder;
import ru.secureoverlay.secure_overlay.protocol.FrameEncoder;
import ru.secureoverlay.secure_overlay.protocol.FrameType;
import ru.secureoverlay.secure_overlay.protocol.JsonPayloadCodec;

import ru.secureoverlay.secure_overlay.security.ReplayGuard;
import ru.secureoverlay.secure_overlay.tunnel.TunnelService;

import ru.secureoverlay.secure_overlay.tunnel.TunnelStateStore;
import ru.secureoverlay.secure_overlay.tunnel.rpc.*;
import java.io.IOException;
import java.net.Socket;
import java.time.Duration;
import java.util.UUID;

public class ConnectionHandler
        implements Runnable {

    private static final byte SUPPORTED_VERSION = 1;

    private final int findNodeLimit;
    private final int socketTimeoutMs;


    private final Socket socket;
    private NodeId authenticatedPeer;

    private final RoutingTable routingTable;

    private final DhtStorageService storageService;

    private final ReplayGuard replayGuard;

    private final TunnelService tunnelService;

    public ConnectionHandler(Socket socket, RoutingTable routingTable, DhtStorageService storageService,
                             ReplayGuard replayGuard, TunnelService tunnelService, int findNodeLimit, int socketTimeoutMs) {
        this.findNodeLimit = findNodeLimit;
        this.socketTimeoutMs = socketTimeoutMs;
        this.socket = socket;
        this.routingTable = routingTable;
        this.storageService = storageService;
        this.replayGuard = replayGuard;
        this.tunnelService = tunnelService;
    }
    @Override
    public void run() {

        try (socket) {

            socket.setSoTimeout(socketTimeoutMs);
            if (!(socket instanceof javax.net.ssl.SSLSocket tls)) throw new IOException("Plain TCP rejected");
            tls.startHandshake();
            authenticatedPeer = ru.secureoverlay.secure_overlay.security.tls.PeerIdentityBinding.peerNodeId(tls.getSession());
            byte[] sender = tls.getInputStream().readNBytes(NodeId.LENGTH_BYTES);
            byte[] receiver = tls.getInputStream().readNBytes(NodeId.LENGTH_BYTES);
            if (sender.length != NodeId.LENGTH_BYTES || receiver.length != NodeId.LENGTH_BYTES
                    || !authenticatedPeer.equals(new NodeId(sender)) || !routingTable.localNodeId().equals(new NodeId(receiver)))
                throw new IOException("TLS identity preface mismatch");
            System.out.println("[TLS] authenticated incoming peer=" + authenticatedPeer + " protocol=" + tls.getSession().getProtocol());

            FrameDecoder decoder =  new FrameDecoder();

            FrameEncoder encoder = new FrameEncoder();

            JsonPayloadCodec jsonCodec = new JsonPayloadCodec();


            Frame request = decoder.decode(socket.getInputStream());

            if (!replayGuard.accept(
                    request.requestId()
            )) {

                throw new IllegalArgumentException(
                        "Replay detected: "
                                + request.requestId()
                );
            }

            System.out.println(
                    "[HANDLER] Received: "
                            + request.type()
                            + ", requestId="
                            + request.requestId()
            );


            if (request.version() != SUPPORTED_VERSION) {

                throw new IllegalArgumentException(
                        "Unsupported protocol version: "
                                + request.version()
                );
            }


            switch (request.type()) {

                case PING ->
                        handlePing(
                                request,
                                encoder
                        );


                case FIND_NODE_REQUEST ->
                        handleFindNode(
                                request,
                                encoder,
                                jsonCodec
                        );


                case STORE_REQUEST ->
                        handleStore(
                                request,
                                encoder,
                                jsonCodec
                        );


                case FIND_VALUE_REQUEST ->
                        handleFindValue(
                                request,
                                encoder,
                                jsonCodec
                        );

                case TUNNEL_BUILD ->
                        handleTunnelBuild(
                                request,
                                encoder,
                                jsonCodec
                        );

                case TUNNEL_DATA ->
                        handleTunnelData(
                                request,
                                encoder,
                                jsonCodec
                        );

                case TUNNEL_CLOSE ->
                        handleTunnelClose(
                                request,
                                encoder,
                                jsonCodec
                        );



                default -> throw new IllegalArgumentException(
                                "Unsupported frame type: "
                                        + request.type()
                        );
            }


        } catch (IOException e) {

            System.err.println(
                    "[HANDLER] Network error: "
                            + e.getClass()
                            .getSimpleName()
                            + ": "
                            + e.getMessage()
            );


        } catch (RuntimeException e) {

            System.err.println(
                    "[HANDLER] Protocol error: "
                            + e.getClass()
                            .getSimpleName()
                            + ": "
                            + e.getMessage()
            );

            e.printStackTrace();
        }
    }


    private void handlePing(
            Frame request,
            FrameEncoder encoder
    ) throws IOException {

        Frame pong =  new Frame(
                        SUPPORTED_VERSION,
                        FrameType.PONG,
                        (short) 0,
                        request.requestId(),
                        new byte[0]
                );


        send(
                pong,
                encoder
        );


        System.out.println(
                "[HANDLER] Sent PONG"
        );
    }


    private void handleFindNode(
            Frame request,
            FrameEncoder encoder,
            JsonPayloadCodec jsonCodec
    ) throws IOException {

        FindNodeRequest findRequest =
                jsonCodec.decode(
                        request.payload(),
                        FindNodeRequest.class
                );


        // A listening endpoint is an address hint bound to the TLS-authenticated sender.
        // All outgoing uses of that hint still require an exact TLS NodeID pin.
        if (findRequest.listenPort() > 0 && findRequest.listenPort() <= 65535) {
            routingTable.addOrRefresh(new ru.secureoverlay.secure_overlay.dht.Contact(authenticatedPeer,
                    socket.getInetAddress().getHostAddress(), findRequest.listenPort(), java.time.Instant.now()));
        }
        NodeId target = NodeId.fromHex(findRequest.targetNodeId());


        FindNodeService findNodeService = new FindNodeService(
                        routingTable,
                        findNodeLimit
                );


        FindNodeResponse response =
                findNodeService.find(
                        target
                );


        Frame responseFrame = new Frame(
                        SUPPORTED_VERSION,
                        FrameType.FIND_NODE_RESPONSE,
                        (short) 0,
                        request.requestId(),
                        jsonCodec.encode(
                                response
                        )
                );


        send(
                responseFrame,
                encoder
        );


        System.out.println("[HANDLER] Sent FIND_NODE_RESPONSE: "
                        + response.contacts()
                        .size()
                        + " contacts"
        );
    }


    private void handleStore(
            Frame request,
            FrameEncoder encoder,
            JsonPayloadCodec jsonCodec
    ) throws IOException {

        StoreRequest storeRequest =
                jsonCodec.decode(
                        request.payload(),
                        StoreRequest.class
                );


        StoreResponse response;


        if (storeRequest.containsNodeRecord()) {

            String requestedKey =
                    storeRequest.requestedKey();


            System.out.println("[HANDLER] STORE NodeRecord key=" + requestedKey
            );


            var result = storageService.store(
                            requestedKey,
                            storeRequest.nodeRecord()
                    );


            boolean stored =
                    switch (result) {

                        case STORED,
                             UPDATED,
                             ALREADY_STORED -> true;

                        default -> false;
                    };


            response =
                    new StoreResponse(
                            stored,
                            result.name()
                    );
        }


        else if (storeRequest.containsLegacyRecord()) {
            response = new StoreResponse(false, "LEGACY_RECORD_NOT_SUPPORTED");
        }


        else {

            response =
                    new StoreResponse(
                            false,
                            "NULL_RECORD"
                    );
        }


        Frame responseFrame =
                new Frame(
                        SUPPORTED_VERSION,
                        FrameType.STORE_RESPONSE,
                        (short) 0,
                        request.requestId(),
                        jsonCodec.encode(
                                response
                        )
                );


        send(
                responseFrame,
                encoder
        );


        System.out.println(
                "[HANDLER] Sent STORE_RESPONSE: "
                        + response.reason()
        );
    }


    private void handleFindValue(Frame request, FrameEncoder encoder, JsonPayloadCodec jsonCodec
    ) throws IOException {

        FindValueRequest findRequest = jsonCodec.decode(request.payload(), FindValueRequest.class);


        System.out.println("[HANDLER] FIND_VALUE key=" + findRequest.key()
        );


        FindValueResponse response = storageService.findValue(findRequest.key()
                );


        Frame responseFrame = new Frame(
                        SUPPORTED_VERSION,
                        FrameType.FIND_VALUE_RESPONSE,
                        (short) 0,
                        request.requestId(),
                        jsonCodec.encode(
                                response
                        )
                );


        send(
                responseFrame,
                encoder
        );


        System.out.println(
                "[HANDLER] Sent FIND_VALUE_RESPONSE, found="
                        + response.found()
        );
    }


    private void send(
            Frame frame,
            FrameEncoder encoder
    ) throws IOException {

        socket.getOutputStream()
                .write(
                        encoder.encode(
                                frame
                        )
                );

        socket.getOutputStream()
                .flush();
    }

    private void handleTunnelBuild(
            Frame request,
            FrameEncoder encoder,
            JsonPayloadCodec codec
    ) throws IOException {

        TunnelBuildRequest build =
                codec.decode(
                        request.payload(),
                        TunnelBuildRequest.class
                );


        TunnelBuildResponse response =
                tunnelService.handleBuild(build, authenticatedPeer);


        FrameType type =
                response.built()
                        ? FrameType.TUNNEL_BUILD_OK
                        : FrameType.TUNNEL_BUILD_FAIL;


        send(
                new Frame(
                        SUPPORTED_VERSION,
                        type,
                        (short) 0,
                        request.requestId(),
                        codec.encode(
                                response
                        )
                ),
                encoder
        );
    }


    private void handleTunnelData(
            Frame request,
            FrameEncoder encoder,
            JsonPayloadCodec codec
    ) throws IOException {

        TunnelDataRequest data =
                codec.decode(
                        request.payload(),
                        TunnelDataRequest.class
                );


        TunnelAck ack =
                tunnelService.handleData(data, authenticatedPeer);


        send(
                new Frame(
                        SUPPORTED_VERSION,
                        FrameType.TUNNEL_ACK,
                        (short) 0,
                        request.requestId(),
                        codec.encode(
                                ack
                        )
                ),
                encoder
        );
    }


    private void handleTunnelClose(
            Frame request,
            FrameEncoder encoder,
            JsonPayloadCodec codec
    ) throws IOException {

        UUID tunnelId =
                codec.decode(
                        request.payload(),
                        UUID.class
                );


        boolean closed = tunnelService.close(tunnelId, authenticatedPeer);


        TunnelAck ack =
                new TunnelAck(
                        tunnelId,
                        closed,
                        closed ? "CLOSED" : "UNAUTHORIZED_OR_UNKNOWN_TUNNEL"
                );


        send(
                new Frame(
                        SUPPORTED_VERSION,
                        FrameType.TUNNEL_ACK,
                        (short) 0,
                        request.requestId(),
                        codec.encode(
                                ack
                        )
                ),
                encoder
        );
    }
}