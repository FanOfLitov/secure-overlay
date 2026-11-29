package ru.secureoverlay.secure_overlay.security.tls;

import org.junit.jupiter.api.Test;
import ru.secureoverlay.secure_overlay.dht.record.NodeRecordSigner;
import ru.secureoverlay.secure_overlay.identity.NodeId;

import javax.net.ssl.SSLPeerUnverifiedException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;

import static org.junit.jupiter.api.Assertions.*;

class PeerIdentityBindingTest {

    @Test
    void shouldAcceptMatchingPublicKey()
            throws Exception {

        KeyPair identity =
                identity();


        NodeId expected =
                PeerIdentityBinding.nodeIdFor(
                        identity.getPublic()
                );


        assertDoesNotThrow(
                () ->
                        PeerIdentityBinding.verify(
                                expected,
                                identity.getPublic()
                        )
        );
    }


    @Test
    void shouldRejectDifferentPublicKey()
            throws Exception {

        KeyPair expectedIdentity =
                identity();

        KeyPair attackerIdentity =
                identity();


        NodeId expectedNodeId =
                PeerIdentityBinding.nodeIdFor(
                        expectedIdentity.getPublic()
                );


        SSLPeerUnverifiedException error =
                assertThrows(
                        SSLPeerUnverifiedException.class,
                        () ->
                                PeerIdentityBinding.verify(
                                        expectedNodeId,
                                        attackerIdentity.getPublic()
                                )
                );


        assertTrue(
                error.getMessage()
                        .contains(
                                "identity mismatch"
                        )
        );
    }


    @Test
    void nodeIdCalculationMustMatchNodeRecordIdentity()
            throws Exception {

        KeyPair identity =
                identity();


        NodeId tlsNodeId =
                PeerIdentityBinding.nodeIdFor(
                        identity.getPublic()
                );


        String recordNodeId =
                NodeRecordSigner
                        .nodeIdForPublicKey(
                                identity
                                        .getPublic()
                                        .getEncoded()
                        );


        assertEquals(
                recordNodeId,
                tlsNodeId.toHex()
        );
    }


    private static KeyPair identity()
            throws Exception {

        KeyPairGenerator generator =
                KeyPairGenerator.getInstance(
                        "Ed25519"
                );

        return generator.generateKeyPair();
    }
}