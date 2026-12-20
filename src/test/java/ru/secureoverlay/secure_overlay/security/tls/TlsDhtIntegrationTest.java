package ru.secureoverlay.secure_overlay.security.tls;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.secureoverlay.secure_overlay.support.SecureNodeFixture;
import ru.secureoverlay.secure_overlay.dht.Contact;
import ru.secureoverlay.secure_overlay.dht.record.*;
import ru.secureoverlay.secure_overlay.identity.NodeId;
import ru.secureoverlay.secure_overlay.protocol.*;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import javax.net.ssl.SSLSocket;
import static org.junit.jupiter.api.Assertions.*;
class TlsDhtIntegrationTest {
    @TempDir Path temp;
    @Test void shouldStoreAndFindValueOverMutualTls() throws Exception {
        try(var f=new SecureNodeFixture(temp)) {
            var holder=f.node("holder",9901,3,3,2);var owner=f.node("owner");var reader=f.node("reader");
            var now=Instant.now();var record=NodeRecordSigner.create(owner.identity().keyPair(),List.of("tcp://overlay-pcap-marker.invalid:9001"),1,now,now.plusSeconds(180));
            var key=NodeRecordKey.forNodeId(record.nodeId());
            assertTrue(owner.rpc().store(holder.contact(),key,record).stored());assertEquals(record,reader.rpc().findValue(holder.contact(),key).nodeRecord());
            System.out.println("[PCAP] protected STORE and FIND_VALUE marker delivered over TLS 1.3");
        }
    }
    @Test void wrongIdentityAndUnpinnedOverloadRejected() throws Exception {
        try(var f=new SecureNodeFixture(temp)) {
            var source=f.node("source");var actual=f.node("actual");var expected=f.node("expected");var intermediary=f.node("intermediary");
            assertTrue(source.rpc().ping(actual.contact()));
            var wrong=new Contact(expected.identity().nodeId(),actual.contact().host(),actual.contact().port(),Instant.now());
            assertThrows(java.io.IOException.class,()->source.rpc().ping(wrong));
            assertThrows(java.io.IOException.class,()->source.rpc().findNode(actual.contact().host(),actual.contact().port(),expected.identity().nodeId()));
            assertTrue(source.learn(intermediary.contact()));intermediary.routingTable().addOrRefresh(wrong); // inject false contact at real intermediary
            var result=source.lookup(expected.identity().nodeId());assertFalse(result.isFound());assertFalse(result.targetIdentityVerified());
            assertTrue(result.intermediateNodeIds().contains(intermediary.identity().nodeId().toHex()));
            // Inbound mismatch: real client certificate, but different identity claimed in the protected preface.
            try(var socket=(SSLSocket)TlsContextFactory.create(source.identity()).getSocketFactory().createSocket(actual.contact().host(),actual.contact().port())) {
                socket.setEnabledProtocols(new String[]{"TLSv1.3"});socket.setSoTimeout(2000);socket.startHandshake();
                socket.getOutputStream().write(expected.identity().nodeId().bytes());socket.getOutputStream().write(actual.identity().nodeId().bytes());
                socket.getOutputStream().write(new FrameEncoder().encode(new Frame((byte)1,FrameType.PING,(short)0,UUID.randomUUID(),new byte[0])));socket.getOutputStream().flush();
                assertThrows(Exception.class,()->new FrameDecoder().decode(socket.getInputStream()));
            }
        }
    }
}
