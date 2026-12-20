package ru.secureoverlay.secure_overlay.transport;

import ru.secureoverlay.secure_overlay.dht.Contact;
import ru.secureoverlay.secure_overlay.identity.NodeId;
import ru.secureoverlay.secure_overlay.protocol.*;
import ru.secureoverlay.secure_overlay.security.tls.PeerIdentityBinding;
import ru.secureoverlay.secure_overlay.tunnel.rpc.*;

import javax.net.SocketFactory;
import javax.net.ssl.SSLSocket;
import java.io.IOException;
import java.net.Socket;
import java.util.UUID;

public class TunnelRpcClient {

    private final SocketFactory socketFactory;
    private final int socketTimeoutMs;

    public TunnelRpcClient(SocketFactory socketFactory) { this(socketFactory,5000); }
    public TunnelRpcClient(SocketFactory socketFactory,int socketTimeoutMs) {
        if (!(socketFactory instanceof javax.net.ssl.SSLSocketFactory)) throw new IllegalArgumentException("TLS socket factory required");
        if(socketTimeoutMs<=0) throw new IllegalArgumentException("socketTimeoutMs");
        this.socketFactory=socketFactory; this.socketTimeoutMs=socketTimeoutMs;
    }




    public TunnelBuildResponse build(
            String host,
            int port,
            TunnelBuildRequest buildRequest
    ) throws IOException {

        return build(
                host,
                port,
                null,
                buildRequest
        );
    }


    public TunnelBuildResponse build(
            Contact peer,
            TunnelBuildRequest buildRequest
    ) throws IOException {

        return build(
                peer.host(),
                peer.port(),
                peer.nodeId(),
                buildRequest
        );
    }


    private TunnelBuildResponse build(
            String host,
            int port,
            NodeId expectedPeerNodeId,
            TunnelBuildRequest buildRequest
    ) throws IOException {

        JsonPayloadCodec codec =
                new JsonPayloadCodec();


        Frame response =
                request(
                        host,
                        port,
                        expectedPeerNodeId,
                        FrameType.TUNNEL_BUILD,
                        codec.encode(
                                buildRequest
                        )
                );


        if (response.type()
                == FrameType.TUNNEL_BUILD_FAIL) {

            return new TunnelBuildResponse(
                    buildRequest.tunnelId(),
                    false,
                    null,
                    "Remote tunnel build failed"
            );
        }


        if (response.type()
                != FrameType.TUNNEL_BUILD_OK) {

            throw new IOException(
                    "Expected TUNNEL_BUILD_OK, got "
                            + response.type()
            );
        }


        return codec.decode(
                response.payload(),
                TunnelBuildResponse.class
        );
    }


    public TunnelAck sendData(
            String host,
            int port,
            TunnelDataRequest dataRequest
    ) throws IOException {

        return sendData(
                host,
                port,
                null,
                dataRequest
        );
    }


    public TunnelAck sendData(
            Contact peer,
            TunnelDataRequest dataRequest
    ) throws IOException {

        return sendData(
                peer.host(),
                peer.port(),
                peer.nodeId(),
                dataRequest
        );
    }


    private TunnelAck sendData(
            String host,
            int port,
            NodeId expectedPeerNodeId,
            TunnelDataRequest dataRequest
    ) throws IOException {

        JsonPayloadCodec codec =
                new JsonPayloadCodec();


        Frame response =
                request(
                        host,
                        port,
                        expectedPeerNodeId,
                        FrameType.TUNNEL_DATA,
                        codec.encode(
                                dataRequest
                        )
                );


        if (response.type()
                != FrameType.TUNNEL_ACK) {

            throw new IOException(
                    "Expected TUNNEL_ACK, got "
                            + response.type()
            );
        }


        return codec.decode(
                response.payload(),
                TunnelAck.class
        );
    }


    public void closeTunnel(
            String host,
            int port,
            UUID tunnelId
    ) throws IOException {

        closeTunnel(
                host,
                port,
                null,
                tunnelId
        );
    }


    public void closeTunnel(
            Contact peer,
            UUID tunnelId
    ) throws IOException {

        closeTunnel(
                peer.host(),
                peer.port(),
                peer.nodeId(),
                tunnelId
        );
    }


    private void closeTunnel(
            String host,
            int port,
            NodeId expectedPeerNodeId,
            UUID tunnelId
    ) throws IOException {

        JsonPayloadCodec codec =
                new JsonPayloadCodec();


        request(
                host,
                port,
                expectedPeerNodeId,
                FrameType.TUNNEL_CLOSE,
                codec.encode(
                        tunnelId
                )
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


            Frame request =
                    new Frame(
                            (byte) 1,
                            type,
                            (short) 0,
                            UUID.randomUUID(),
                            payload
                    );


            FrameEncoder encoder =
                    new FrameEncoder();

            FrameDecoder decoder =
                    new FrameDecoder();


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
}
