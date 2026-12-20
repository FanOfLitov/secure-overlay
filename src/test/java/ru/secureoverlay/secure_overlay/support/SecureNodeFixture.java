package ru.secureoverlay.secure_overlay.support;
import ru.secureoverlay.secure_overlay.config.OverlayProperties;
import ru.secureoverlay.secure_overlay.node.OverlayNode;
import java.nio.file.Path;
import java.util.*;
public final class SecureNodeFixture implements AutoCloseable {
    private final Path directory;
    private final List<OverlayNode> nodes=new ArrayList<>();
    public SecureNodeFixture(Path directory) { this.directory=directory; }
    public OverlayNode node(String name) throws Exception { return node(name,0,3,3,2); }
    public OverlayNode node(String name,int port,int k,int alpha,int relays) throws Exception {
        OverlayProperties cfg=new OverlayProperties();cfg.setPort(port);cfg.setKBucketSize(k);cfg.setAlpha(alpha);cfg.setTunnelRelays(relays);
        var node=new OverlayNode(cfg,directory.resolve(name));nodes.add(node);node.start();return node;
    }
    @Override public void close() { for(var n:nodes)n.close(); }
}
