package ru.secureoverlay.secure_overlay.config;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.secureoverlay.secure_overlay.node.OverlayNode;
import ru.secureoverlay.secure_overlay.support.SecureNodeFixture;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;
class OverlayNodeConfigurationIntegrationTest {
    @TempDir Path temp;
    @Test void nonDefaultConfigurationReachesLiveServices() throws Exception {
        var cfg=new OverlayProperties();cfg.setPort(0);cfg.setKBucketSize(2);cfg.setAlpha(1);cfg.setResultLimit(2);
        cfg.setReplicationFactor(2);cfg.setRecordTtlMs(180000);cfg.setReplayTtlMs(60000);cfg.setSocketTimeoutMs(3000);cfg.setTunnelRelays(3);
        try(var owner=new OverlayNode(cfg,temp.resolve("owner"));var f=new SecureNodeFixture(temp.resolve("peers"))) {
            owner.start();var a=f.node("a");var b=f.node("b");
            assertEquals(2,owner.routingTable().getBucket(0).capacity());assertTrue(owner.learn(a.contact()));assertTrue(owner.learn(b.contact()));
            var record=owner.localRecord(1);assertEquals(180000,record.expiresAtEpochMs()-record.issuedAtEpochMs());
            var result=owner.replicate(record);assertEquals(2,result.attempted());assertEquals(2,result.successful());assertTrue(result.isSuccessful());
            assertThrows(IllegalArgumentException.class,()->owner.tunnels().build(java.util.List.of(a.contact(),b.contact(),a.contact())));
        }
    }
}
