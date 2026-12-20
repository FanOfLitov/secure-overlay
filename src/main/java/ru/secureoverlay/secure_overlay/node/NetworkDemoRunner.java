package ru.secureoverlay.secure_overlay.node;

import org.springframework.boot.CommandLineRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import ru.secureoverlay.secure_overlay.config.OverlayProperties;
import ru.secureoverlay.secure_overlay.dht.Contact;
import ru.secureoverlay.secure_overlay.identity.NodeId;
import java.nio.file.Path;
import java.time.Instant;

@Component
@ConditionalOnProperty(name="overlay.enabled", havingValue="true")
public class NetworkDemoRunner implements CommandLineRunner {
    private final OverlayProperties config;
    @Value("${overlay.mode:server}") private String mode;
    @Value("${overlay.host:127.0.0.1}") private String host;
    @Value("${overlay.peer-node-id:}") private String peerId;
    @Value("${overlay.peer-port:9001}") private int peerPort;
    public NetworkDemoRunner(OverlayProperties config) { this.config = config; }
    @Override public void run(String... args) throws Exception {
        Path state = config.getStateDirectory().isBlank()
                ? Path.of("data", "node-" + config.getPort()) : Path.of(config.getStateDirectory());
        try (OverlayNode node = new OverlayNode(config, state)) {
            node.start();
            if ("server".equalsIgnoreCase(mode)) {
                if (!peerId.isBlank()) node.join(new Contact(NodeId.fromHex(peerId), host, peerPort, Instant.now()));
                System.out.println("[NODE] listening identity=" + node.contact().nodeId());
                node.awaitStop();
            } else if ("client".equalsIgnoreCase(mode)) {
                if (peerId.isBlank()) throw new IllegalArgumentException("--overlay.peer-node-id is required");
                if (!node.rpc().ping(new Contact(NodeId.fromHex(peerId), host, peerPort, Instant.now())))
                    throw new IllegalStateException("Authenticated PING failed");
                System.out.println("[NODE] authenticated PING/PONG successful");
            } else throw new IllegalArgumentException("Unknown overlay mode: " + mode);
        }
    }
}
