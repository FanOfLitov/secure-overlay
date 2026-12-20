package ru.secureoverlay.secure_overlay.transport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.secureoverlay.secure_overlay.support.SecureNodeFixture;
import java.nio.file.Path;
import java.net.Socket;
import java.util.UUID;
import ru.secureoverlay.secure_overlay.protocol.*;
import static org.junit.jupiter.api.Assertions.*;
class TcpServerTest {
    @TempDir Path temp;
    @Test void shouldHandleSeveralClients() throws Exception {
        try(var f=new SecureNodeFixture(temp)){
            var server=f.node("server");for(int i=0;i<3;i++)assertTrue(f.node("client"+i).rpc().ping(server.contact()));
            // A plain frame must never produce a valid PONG from the secure server.
            try(Socket socket=new Socket("127.0.0.1",server.contact().port())) {
                socket.setSoTimeout(2000);socket.getOutputStream().write(new FrameEncoder().encode(new Frame((byte)1,FrameType.PING,(short)0,UUID.randomUUID(),new byte[0])));socket.getOutputStream().flush();
                assertThrows(Exception.class,()->new FrameDecoder().decode(socket.getInputStream()));
            }
        }
    }
}
