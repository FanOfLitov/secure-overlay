package ru.secureoverlay.secure_overlay.transport;

import ru.secureoverlay.secure_overlay.identity.NodeId;
import ru.secureoverlay.secure_overlay.security.tls.PeerIdentityBinding;
import javax.net.SocketFactory;
import javax.net.ssl.SSLSocket;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

final class PeerSocketConnector {
    private PeerSocketConnector() {}

    static Socket connect(SocketFactory factory, String host, int port,
                          NodeId expected, int timeout) throws IOException {
        if (expected == null) throw new IOException("Expected peer NodeID is mandatory");
        Socket socket = factory.createSocket();
        try {
            socket.connect(new InetSocketAddress(host, port), timeout);
            socket.setSoTimeout(timeout);
            if (socket instanceof SSLSocket tls) {
                if (expected == null) throw new IOException("Expected peer NodeID is mandatory for TLS");
                tls.setEnabledProtocols(new String[]{"TLSv1.3"});
                tls.startHandshake();
                PeerIdentityBinding.verify(tls.getSession(), expected);
                NodeId own = PeerIdentityBinding.localNodeId(tls.getSession());
                // Protected application preface: the receiver checks both identities against TLS certificates.
                tls.getOutputStream().write(own.bytes());
                tls.getOutputStream().write(expected.bytes());
                tls.getOutputStream().flush();
                System.out.println("[TLS] verified peer=" + expected + " protocol=" + tls.getSession().getProtocol());
            } else {
                throw new IOException("Plain TCP is forbidden for secure RPC");
            }
            return socket;
        } catch (Exception e) {
            try { socket.close(); } catch (IOException ignored) {}
            throw new IOException("RPC connection or peer authentication failed", e);
        }
    }
}
