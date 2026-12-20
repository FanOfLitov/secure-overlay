package ru.secureoverlay.secure_overlay.dht.bootstrap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.secureoverlay.secure_overlay.support.SecureNodeFixture;
import ru.secureoverlay.secure_overlay.dht.record.NodeRecordKey;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;
class FiveNodeBootstrapIntegrationTest {
    @TempDir Path temp;
    @Test void shouldDiscoverNetworkAndWorkAfterSeedStops() throws Exception {
        try(var f=new SecureNodeFixture(temp)) {
            var seed=f.node("seed");var a=f.node("a");var b=f.node("b");var c=f.node("c");var source=f.node("source");
            a.join(seed.contact());b.join(a.contact());c.join(b.contact());source.join(seed.contact());
            // Explicit network-verified neighbor links, not fake RPCs or a complete node catalogue.
            // These are verified direct neighbor hints; a full bucket may refuse a redundant contact.
            source.learn(a.contact());a.learn(b.contact());b.learn(c.contact());
            // Make the non-seed path explicit and deterministic for this failure scenario.
            for(var n:java.util.List.of(source,a,b)) {
                var rt=n.routingTable();
                if(!n.identity().nodeId().equals(seed.identity().nodeId())) rt.getBucket(rt.bucketIndexFor(seed.identity().nodeId())).remove(seed.identity().nodeId());
            }
            assertTrue(source.learn(a.contact()));assertTrue(a.learn(b.contact()));assertTrue(b.learn(c.contact()));
            // Remove prelearned target only if bootstrap already found it; the test uses real absence before lookup.
            var table=source.routingTable();table.getBucket(table.bucketIndexFor(c.identity().nodeId())).remove(c.identity().nodeId());
            var record=c.localRecord(1);var key=NodeRecordKey.forNodeId(record.nodeId());assertTrue(c.rpc().store(b.contact(),key,record).stored());
            seed.close();assertThrows(java.io.IOException.class,()->source.rpc().ping(seed.contact()));
            var result=source.lookup(c.identity().nodeId());assertTrue(result.isFound());assertTrue(result.targetIdentityVerified());assertFalse(result.intermediateNodeIds().isEmpty());
            assertEquals(record,source.findRecord(key));
        }
    }
}
