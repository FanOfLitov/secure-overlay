package ru.secureoverlay.secure_overlay.experiment;

import ru.secureoverlay.secure_overlay.config.OverlayProperties;
import ru.secureoverlay.secure_overlay.dht.*;
import ru.secureoverlay.secure_overlay.dht.lookup.NodeLookupResult;
import ru.secureoverlay.secure_overlay.identity.NodeId;
import ru.secureoverlay.secure_overlay.node.OverlayNode;
import java.io.IOException;
import java.nio.file.Path;

public class ExperimentNode {
    private final OverlayNode node;
    private final int index, alpha, resultLimit;
    private boolean alive = true;
    public ExperimentNode(int index, int port, int bucketCapacity, int alpha, int resultLimit, Path state) {
        this.index = index; this.alpha = alpha; this.resultLimit = resultLimit;
        OverlayProperties cfg = new OverlayProperties();
        cfg.setPort(port); cfg.setKBucketSize(bucketCapacity); cfg.setAlpha(alpha); cfg.setResultLimit(resultLimit);
        this.node = new OverlayNode(cfg, state);
    }
    public void start() { try { node.start(); } catch (IOException e) { throw new IllegalStateException(e); } }
    public boolean addContact(ExperimentNode other) {
        try { return node.learn(other.asContact()); } catch (IOException e) { throw new IllegalStateException(e); }
    }
    public void join(ExperimentNode seed) {
        try { node.join(seed.asContact()); } catch (IOException e) { throw new IllegalStateException(e); }
    }
    public Contact asContact() { return node.contact(); }
    public NodeLookupResult lookup(NodeId target) { return node.lookup(target); }
    public void stop() { if (alive) { alive = false; node.close(); } }
    public int index() { return index; }
    public NodeId nodeId() { return node.identity().nodeId(); }
    public int port() { return node.contact().port(); }
    public RoutingTable routingTable() { return node.routingTable(); }
    public boolean alive() { return alive; }
    public int alpha() { return alpha; }
    public int resultLimit() { return resultLimit; }
}
