package ru.secureoverlay.secure_overlay.dht.storage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.secureoverlay.secure_overlay.support.SecureNodeFixture;
import ru.secureoverlay.secure_overlay.dht.record.*;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;
class DhtStorageIntegrationTest {
    @TempDir Path temp;
    @Test void shouldStoreAndFindNodeRecordAcrossDifferentTlsConnections() throws Exception {
        try(var f=new SecureNodeFixture(temp)) {
            var owner=f.node("owner");var holder=f.node("holder");var reader=f.node("reader");
            var record=owner.localRecord(1);var key=NodeRecordKey.forNodeId(record.nodeId());
            assertTrue(owner.rpc().store(holder.contact(),key,record).stored());
            assertEquals(record,reader.rpc().findValue(holder.contact(),key).nodeRecord());
            assertFalse(owner.rpc().store(holder.contact(),NodeRecordKey.forNodeId(reader.identity().nodeId().toHex()),record).stored());
            assertEquals(record,reader.rpc().findValue(holder.contact(),key).nodeRecord());
            assertTrue(owner.rpc().store(holder.contact(),key,owner.localRecord(2)).stored());
            assertFalse(owner.rpc().store(holder.contact(),key,record).stored());
            assertEquals(2,reader.rpc().findValue(holder.contact(),key).nodeRecord().sequenceNumber());
        }
    }
}
