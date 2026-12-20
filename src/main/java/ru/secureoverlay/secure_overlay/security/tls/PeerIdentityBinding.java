package ru.secureoverlay.secure_overlay.security.tls;

import ru.secureoverlay.secure_overlay.identity.NodeId;

import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLSession;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PublicKey;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;

public final class PeerIdentityBinding {

    private PeerIdentityBinding() {
    }


    public static NodeId nodeIdFor(
            PublicKey publicKey
    ) {

        if (publicKey == null) {
            throw new IllegalArgumentException(
                    "Public key must not be null"
            );
        }

        try {

            MessageDigest digest =
                    MessageDigest.getInstance(
                            "SHA-256"
                    );

            return new NodeId(
                    digest.digest(
                            publicKey.getEncoded()
                    )
            );

        } catch (NoSuchAlgorithmException e) {

            throw new IllegalStateException(
                    "SHA-256 is unavailable",
                    e
            );
        }
    }


    public static void verify(
            NodeId expectedNodeId,
            PublicKey peerPublicKey
    ) throws SSLPeerUnverifiedException {

        if (expectedNodeId == null) {
            throw new IllegalArgumentException(
                    "Expected NodeID must not be null"
            );
        }

        NodeId actualNodeId =
                nodeIdFor(
                        peerPublicKey
                );


        if (!expectedNodeId.equals(
                actualNodeId
        )) {

            throw new SSLPeerUnverifiedException(
                    "TLS peer identity mismatch. "
                            + "Expected NodeID="
                            + expectedNodeId.toHex()
                            + ", actual NodeID="
                            + actualNodeId.toHex()
            );
        }
    }


    public static NodeId peerNodeId(
            SSLSession session
    ) throws SSLPeerUnverifiedException {

        Certificate[] certificates =
                session.getPeerCertificates();


        if (certificates.length == 0) {

            throw new SSLPeerUnverifiedException(
                    "Peer certificate chain is empty"
            );
        }


        if (!(certificates[0]
                instanceof X509Certificate certificate)) {

            throw new SSLPeerUnverifiedException(
                    "Peer certificate is not X.509"
            );
        }


        return nodeIdFor(
                certificate.getPublicKey()
        );
    }


    public static NodeId localNodeId(SSLSession session) throws SSLPeerUnverifiedException {
        Certificate[] local = session.getLocalCertificates();
        if (local == null || local.length == 0) throw new SSLPeerUnverifiedException("Local TLS identity missing");
        return nodeIdFor(local[0].getPublicKey());
    }

    public static void verify(
            SSLSession session,
            NodeId expectedNodeId
    ) throws SSLPeerUnverifiedException {

        NodeId actualNodeId =
                peerNodeId(
                        session
                );


        if (!expectedNodeId.equals(
                actualNodeId
        )) {

            throw new SSLPeerUnverifiedException(
                    "TLS peer identity mismatch. "
                            + "Expected NodeID="
                            + expectedNodeId.toHex()
                            + ", actual NodeID="
                            + actualNodeId.toHex()
            );
        }
    }
}