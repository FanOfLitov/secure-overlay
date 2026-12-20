package ru.secureoverlay.secure_overlay.tunnel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.secureoverlay.secure_overlay.node.OverlayNode;
import ru.secureoverlay.secure_overlay.config.OverlayProperties;
import java.nio.file.Path;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class TunnelRecoveryIntegrationTest {
    @TempDir Path temp;
    @Test void shouldAutomaticallyRebuildTunnelAfterRelayFailure() throws Exception {
        List<OverlayNode> nodes=new ArrayList<>();
        try {
            for(int i=0;i<6;i++){var c=new OverlayProperties();c.setPort(0);var n=new OverlayNode(c,temp.resolve("n"+i));nodes.add(n);n.start();}
            var sender=nodes.get(0);var dest=nodes.get(5);
            var client=new ResilientTunnelClient(sender.tunnels(),List.of(nodes.get(1).contact(),nodes.get(2).contact(),dest.contact()),
                    List.of(nodes.get(3).contact(),nodes.get(4).contact(),dest.contact()));
            var initial=client.connect().tunnel().tunnelId();
            assertTrue(client.send(new byte[]{1}).delivered());
            nodes.get(2).close();
            var recovered=client.send(new byte[]{2});assertTrue(recovered.delivered());assertTrue(recovered.recovered());
            assertNotEquals(initial,client.activeTunnel().tunnelId());assertEquals(2,dest.server().getTunnelStateStore().messageCount());
        } finally {for(var n:nodes)n.close();}
    }
}
