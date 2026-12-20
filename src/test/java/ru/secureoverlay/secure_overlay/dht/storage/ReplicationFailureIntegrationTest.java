package ru.secureoverlay.secure_overlay.dht.storage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.secureoverlay.secure_overlay.support.SecureNodeFixture;
import ru.secureoverlay.secure_overlay.dht.record.NodeRecordKey;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class ReplicationFailureIntegrationTest {
    @TempDir Path temp;
    @Test void shouldFindValueAfterOneReplicaFails() throws Exception {
        for(int run=1;run<=5;run++) {
            try(var f=new SecureNodeFixture(temp.resolve("run-"+run))) {
                var owner=f.node("owner");var reader=f.node("reader");var a=f.node("a");var b=f.node("b");var c=f.node("c");
                var holders=List.of(a,b,c);
                for(var holder:holders){assertTrue(owner.learn(holder.contact()));assertTrue(reader.learn(holder.contact()));}
                var record=owner.localRecord(run);var key=NodeRecordKey.forNodeId(record.nodeId());
                var result=owner.replicate(record);assertEquals(3,result.attempted());assertEquals(3,result.successful());assertTrue(result.isSuccessful());
                for(var holder:holders)assertEquals(record,reader.rpc().findValue(holder.contact(),key).nodeRecord());
                var failed=holders.get((run-1)%3);failed.close();
                assertThrows(java.io.IOException.class,()->reader.rpc().ping(failed.contact()));
                assertEquals(record,reader.findRecord(key));
                System.out.printf("[HOLDER_FAILURE] run=%d replicas=%d failed=%s read=true%n",run,result.successful(),failed.identity().nodeId());
            }
        }
    }
}
