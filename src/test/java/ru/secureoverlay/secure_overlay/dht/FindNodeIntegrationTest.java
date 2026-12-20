package ru.secureoverlay.secure_overlay.dht;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.secureoverlay.secure_overlay.support.SecureNodeFixture;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;
class FindNodeIntegrationTest {
    @TempDir Path temp;
    @Test void shouldFindClosestNodesOverTls() throws Exception {
        try(var f=new SecureNodeFixture(temp)) {
            var source=f.node("source");var seed=f.node("seed");var target=f.node("target");var other=f.node("other");
            assertTrue(source.learn(seed.contact()));assertTrue(seed.learn(target.contact()));assertTrue(seed.learn(other.contact()));
            var response=source.rpc().findNode(seed.contact(),target.identity().nodeId());assertEquals(target.identity().nodeId().toHex(),response.contacts().getFirst().nodeId());
            var result=source.lookup(target.identity().nodeId());assertTrue(result.isFound());assertTrue(result.targetIdentityVerified());assertEquals(target.identity().nodeId(),result.found().nodeId());
            assertTrue(result.intermediateNodeIds().contains(seed.identity().nodeId().toHex()));
        }
    }
}
