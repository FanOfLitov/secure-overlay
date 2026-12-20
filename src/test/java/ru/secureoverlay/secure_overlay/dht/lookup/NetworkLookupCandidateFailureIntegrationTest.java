package ru.secureoverlay.secure_overlay.dht.lookup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.secureoverlay.secure_overlay.support.SecureNodeFixture;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;
class NetworkLookupCandidateFailureIntegrationTest {
    @TempDir Path temp;
    @Test void lookupContinuesAfterRealCandidateStops() throws Exception {
        try(var f=new SecureNodeFixture(temp)) {
            var source=f.node("source");var failed=f.node("failed");var intermediate=f.node("intermediate");var target=f.node("target");
            assertTrue(source.learn(failed.contact()));assertTrue(source.learn(intermediate.contact()));assertTrue(intermediate.learn(target.contact()));
            failed.close();assertThrows(java.io.IOException.class,()->source.rpc().ping(failed.contact()));
            var result=source.lookup(target.identity().nodeId());assertTrue(result.isFound());assertTrue(result.targetIdentityVerified());
            assertTrue(result.intermediateNodeIds().contains(intermediate.identity().nodeId().toHex()));assertTrue(result.rpcCount()>=3);
        }
    }
}
