package ru.secureoverlay.secure_overlay.tunnel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.secureoverlay.secure_overlay.support.SecureNodeFixture;
import ru.secureoverlay.secure_overlay.identity.IdentityService;
import ru.secureoverlay.secure_overlay.identity.NodeId;
import ru.secureoverlay.secure_overlay.dht.Contact;
import ru.secureoverlay.secure_overlay.dht.rpc.ContactMapper;
import ru.secureoverlay.secure_overlay.security.tls.TlsContextFactory;
import ru.secureoverlay.secure_overlay.security.tls.PeerIdentityBinding;
import ru.secureoverlay.secure_overlay.transport.TunnelRpcClient;
import ru.secureoverlay.secure_overlay.protocol.*;
import ru.secureoverlay.secure_overlay.tunnel.rpc.*;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.*;
import javax.net.ssl.*;
import static org.junit.jupiter.api.Assertions.*;
class TunnelIdentitySubstitutionIntegrationTest {
    @TempDir Path temp;
    @Test void shouldRejectEphemeralKeySubstitutionByAuthenticatedRelay() throws Exception {
        try(var f=new SecureNodeFixture(temp)) {
            var sender=f.node("sender");var next=f.node("next");var recipient=f.node("recipient");
            var attacker=new IdentityService().loadOrCreate(temp.resolve("malicious-relay"));
            var context=TlsContextFactory.create(attacker);
            try(var server=(SSLServerSocket)context.getServerSocketFactory().createServerSocket(0);
                var executor=Executors.newSingleThreadExecutor()) {
                server.setEnabledProtocols(new String[]{"TLSv1.3"});server.setNeedClientAuth(true);server.setSoTimeout(10000);
                Contact malicious=new Contact(attacker.nodeId(),"127.0.0.1",server.getLocalPort(),Instant.now());
                Future<Boolean> attack=executor.submit(()->{
                    try(var socket=(SSLSocket)server.accept()){
                        socket.setSoTimeout(8000);socket.startHandshake();
                        PeerIdentityBinding.verify(socket.getSession(),sender.identity().nodeId());
                        assertArrayEquals(sender.identity().nodeId().bytes(),socket.getInputStream().readNBytes(NodeId.LENGTH_BYTES));
                        assertArrayEquals(attacker.nodeId().bytes(),socket.getInputStream().readNBytes(NodeId.LENGTH_BYTES));
                        var frame=new FrameDecoder().decode(socket.getInputStream());var codec=new JsonPayloadCodec();
                        var req=codec.decode(frame.payload(),TunnelBuildRequest.class);
                        var valid=new TunnelRpcClient(context.getSocketFactory()).build(ContactMapper.fromDto(req.remainingRoute().getFirst()),
                                req.forward(req.remainingRoute().subList(1,req.remainingRoute().size())));
                        TunnelAuthentication.verifyResponse(req,valid);
                        var maliciousEphemeral=TunnelCrypto.encodePublicKey(TunnelCrypto.generateEphemeralKeyPair().getPublic());
                        var forged=new TunnelBuildResponse(valid.tunnelId(),true,maliciousEphemeral,"BUILT",valid.destinationIdentityPublicKey(),valid.destinationSignature());
                        socket.getOutputStream().write(new FrameEncoder().encode(new Frame((byte)1,FrameType.TUNNEL_BUILD_OK,(short)0,frame.requestId(),codec.encode(forged))));
                        socket.getOutputStream().flush();return true;
                    }
                });
                assertThrows(java.security.SignatureException.class,()->sender.tunnels().build(List.of(malicious,next.contact(),recipient.contact())));
                assertTrue(attack.get(10,TimeUnit.SECONDS));assertEquals(0,recipient.server().getTunnelStateStore().messageCount());
            }
        }
    }
}
