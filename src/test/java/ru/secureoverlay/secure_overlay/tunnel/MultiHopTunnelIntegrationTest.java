package ru.secureoverlay.secure_overlay.tunnel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.secureoverlay.secure_overlay.config.OverlayProperties;
import ru.secureoverlay.secure_overlay.node.OverlayNode;
import ru.secureoverlay.secure_overlay.tunnel.rpc.TunnelDataRequest;
import ru.secureoverlay.secure_overlay.transport.TunnelRpcClient;
import ru.secureoverlay.secure_overlay.security.tls.TlsContextFactory;
import java.nio.file.Path;
import java.util.*;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;
class MultiHopTunnelIntegrationTest {
    @TempDir Path temp;
    private OverlayNode node(String name,int relays) { var c=new OverlayProperties();c.setPort(0);c.setTunnelRelays(relays);return new OverlayNode(c,temp.resolve(name)); }
    @Test void shouldDeliverEncryptedMessageThroughTwoRelays() throws Exception { exercise(2); }
    @Test void threeRelaysAndMessageReplayAcrossNewTcpConnections() throws Exception { exercise(3); }
    private void exercise(int count) throws Exception {
        List<OverlayNode> nodes=new ArrayList<>();
        try {
            for(int i=0;i<count+2;i++){var n=node("n"+i,count);nodes.add(n);n.start();}
            var sender=nodes.getFirst();var recipient=nodes.getLast();var route=nodes.subList(1,nodes.size()).stream().map(OverlayNode::contact).toList();
            var tunnel=sender.tunnels().build(route);var history=recipient.server().getTunnelStateStore();
            UUID first=UUID.randomUUID(),second=UUID.randomUUID();byte[] a="SECRET THROUGH RELAYS".getBytes(StandardCharsets.UTF_8),b="SECOND".getBytes(StandardCharsets.UTF_8);
            assertTrue(sender.tunnels().send(tunnel,first,a).delivered());
            assertTrue(sender.tunnels().send(tunnel,second,b).delivered());
            assertEquals(2,history.messageCount());assertArrayEquals(a,history.getReceivedMessage(sender.identity().nodeId().toHex(),first));
            assertArrayEquals(b,history.getReceivedMessage(sender.identity().nodeId().toHex(),second));
            // Exact ciphertext replay uses a fresh TLS connection and fresh outer frame UUID each time.
            var rpc=new TunnelRpcClient(TlsContextFactory.create(sender.identity()).getSocketFactory());
            UUID replay=UUID.randomUUID();var request=sender.tunnels().prepareMessage(tunnel,replay,a);
            assertTrue(rpc.sendData(tunnel.entryRelay(),request).delivered());
            var ack=rpc.sendData(tunnel.entryRelay(),request);assertEquals("DUPLICATE",ack.reason());assertEquals(3,history.messageCount());
            var altered=Base64.getDecoder().decode(request.encryptedPayload().ciphertext());altered[0]^=1;
            var modified=new TunnelDataRequest(tunnel.tunnelId(),new EncryptedTunnelPayload(request.encryptedPayload().nonce(),Base64.getEncoder().encodeToString(altered)));
            assertFalse(rpc.sendData(tunnel.entryRelay(),modified).delivered());assertEquals(3,history.messageCount());
            var replacement=sender.tunnels().build(route);assertEquals("DUPLICATE",sender.tunnels().send(replacement,first,a).reason());assertEquals(3,history.messageCount());
            for(var relay:nodes.subList(1,nodes.size()-1))assertNull(relay.server().getTunnelStateStore().getEndpointKey(tunnel.tunnelId()));
            assertNotNull(history.getEndpointKey(tunnel.tunnelId()));
        } finally {for(var n:nodes)n.close();}
    }
}
