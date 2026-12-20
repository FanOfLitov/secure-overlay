package ru.secureoverlay.secure_overlay.node;

import ru.secureoverlay.secure_overlay.config.OverlayProperties;
import ru.secureoverlay.secure_overlay.dht.*;
import ru.secureoverlay.secure_overlay.dht.bootstrap.BootstrapService;
import ru.secureoverlay.secure_overlay.dht.lookup.*;
import ru.secureoverlay.secure_overlay.dht.record.*;
import ru.secureoverlay.secure_overlay.dht.storage.*;
import ru.secureoverlay.secure_overlay.identity.*;
import ru.secureoverlay.secure_overlay.security.tls.TlsContextFactory;
import ru.secureoverlay.secure_overlay.transport.*;
import ru.secureoverlay.secure_overlay.tunnel.*;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

/** The same node type is used by the CLI, integration tests and experiments. */
public final class OverlayNode implements AutoCloseable {
    private final NodeIdentity identity;
    private final RoutingTable table;
    private final DhtRpcClient rpc;
    private final IterativeNodeLookup lookup;
    private final BootstrapService bootstrap;
    private final ReplicationService replication;
    private final FindValueService findValue;
    private final TunnelClient tunnels;
    private final TcpServer server;
    private final Thread thread;
    private final long recordTtlMs;
    private final Path stateDirectory;
    private synchronized void log(String event) {
        try { java.nio.file.Files.writeString(stateDirectory.resolve("node.log"), java.time.Instant.now()+" "+event+System.lineSeparator(),
                java.nio.file.StandardOpenOption.CREATE,java.nio.file.StandardOpenOption.APPEND); }
        catch(IOException e) { throw new java.io.UncheckedIOException(e); }
    }

    public OverlayNode(OverlayProperties cfg, Path stateDirectory) {
        if (cfg.getNodeIdBits() != 256) throw new IllegalArgumentException("NodeID is fixed to SHA-256 (256 bits)");
        if (cfg.getRecordTtlMs() < 120000 || cfg.getRecordTtlMs() > 300000 || cfg.getReplayTtlMs() <= 0
                || cfg.getReplicationFactor() <= 0 || cfg.getTunnelRelays() < 2 || cfg.getSocketTimeoutMs() <= 0
                || cfg.getPort() < 0 || cfg.getPort() > 65535 || cfg.getKBucketSize() <= 0 || cfg.getAlpha() <= 0
                || cfg.getResultLimit() < cfg.getReplicationFactor() || cfg.getWorkerThreads() <= 0 || cfg.getQueueCapacity() <= 0)
            throw new IllegalArgumentException("Invalid overlay configuration");
        this.stateDirectory = stateDirectory;
        recordTtlMs = cfg.getRecordTtlMs();
        identity = new IdentityService().loadOrCreate(stateDirectory);
        var tls = TlsContextFactory.create(identity);
        table = new RoutingTable(identity.nodeId(), cfg.getKBucketSize());
        rpc = new DhtRpcClient(tls.getSocketFactory(), cfg.getSocketTimeoutMs());
        lookup = new IterativeNodeLookup(table, rpc, cfg.getAlpha(), cfg.getResultLimit());
        bootstrap = new BootstrapService(identity.nodeId(), table, rpc, lookup);
        replication = new ReplicationService(lookup, rpc, cfg.getReplicationFactor());
        findValue = new FindValueService(table, rpc, cfg.getAlpha());
        tunnels = new TunnelClient(new TunnelRpcClient(tls.getSocketFactory(), cfg.getSocketTimeoutMs()), identity, cfg.getTunnelRelays());
        server = new TcpServer(cfg.getPort(), table, tls, identity, cfg.getResultLimit(), cfg.getSocketTimeoutMs(),
                cfg.getReplayTtlMs(), cfg.getWorkerThreads(), cfg.getQueueCapacity());
        rpc.setListenPortSupplier(server::boundPort);
        thread = new Thread(server::start, "overlay-node-" + cfg.getPort());
        System.out.printf("[NODE] id=%s state=%s K=%d alpha=%d R=%d limit=%d timeout=%d relays=%d%n",
                identity.nodeId(), stateDirectory, cfg.getKBucketSize(), cfg.getAlpha(), cfg.getReplicationFactor(),
                cfg.getResultLimit(), cfg.getSocketTimeoutMs(), cfg.getTunnelRelays());
    }
    public void start() throws IOException { thread.start(); server.awaitReady(); log("START "+identity.nodeId()+" port="+server.boundPort()); }
    public void awaitStop() throws InterruptedException { thread.join(); }
    public Contact contact() { return new Contact(identity.nodeId(), "127.0.0.1", server.boundPort(), Instant.now()); }
    public NodeIdentity identity() { return identity; }
    public RoutingTable routingTable() { return table; }
    public DhtRpcClient rpc() { return rpc; }
    public TunnelClient tunnels() { return tunnels; }
    public TcpServer server() { return server; }
    public Path stateDirectory() { return stateDirectory; }
    public NodeLookupResult lookup(NodeId target) {
        NodeLookupResult result=lookup.lookup(target);log("LOOKUP target="+target+" verified="+result.targetIdentityVerified()+" intermediates="+result.intermediateNodeIds());return result;
    }
    public NodeLookupResult join(Contact seed) throws IOException {
        log("JOIN seed="+seed.nodeId()+" "+seed.host()+":"+seed.port());return bootstrap.bootstrap(seed);
    }
    public boolean learn(Contact peer) throws IOException {
        boolean result=rpc.ping(peer) && table.addOrRefresh(peer);log("LEARN peer="+peer.nodeId()+" admitted="+result);return result;
    }
    public ReplicationResult replicate(NodeRecord record) { return replication.replicate(record); }
    public NodeRecord findRecord(String key) { return findValue.findNodeRecord(key); }
    public NodeRecord localRecord(long sequence) {
        Instant now = Instant.now();
        return NodeRecordSigner.create(identity.keyPair(), List.of("tcp://127.0.0.1:" + server.boundPort()),
                sequence, now, now.plusMillis(recordTtlMs));
    }
    @Override public void close() {
        server.stop(); lookup.shutdown();
        try { thread.join(2000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
