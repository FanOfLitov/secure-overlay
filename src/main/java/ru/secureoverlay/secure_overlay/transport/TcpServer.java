package ru.secureoverlay.secure_overlay.transport;

import ru.secureoverlay.secure_overlay.dht.RoutingTable;
import ru.secureoverlay.secure_overlay.dht.storage.DhtStorageService;
import ru.secureoverlay.secure_overlay.dht.storage.DhtStore;
import ru.secureoverlay.secure_overlay.security.ReplayGuard;
import ru.secureoverlay.secure_overlay.tunnel.TunnelService;
import ru.secureoverlay.secure_overlay.tunnel.TunnelStateStore;
import ru.secureoverlay.secure_overlay.identity.NodeIdentity;
import javax.net.ServerSocketFactory;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLContext;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Set;

public class TcpServer {
    private final int port, contactLimit, timeoutMs;
    private final RoutingTable routingTable;
    private final DhtStore store = new DhtStore();
    private final DhtStorageService storageService;
    private final TunnelStateStore tunnelStateStore = new TunnelStateStore();
    private final TunnelService tunnelService;
    private final ReplayGuard replayGuard;
    private final BoundedExecutor executor;
    private final ServerSocketFactory serverSocketFactory;
    private final CountDownLatch bound = new CountDownLatch(1);
    private final Set<Socket> connections = ConcurrentHashMap.newKeySet();
    private volatile boolean running, stopped;
    private volatile ServerSocket serverSocket;
    private volatile IOException startupError;

    public TcpServer(int port, RoutingTable table, SSLContext tls, NodeIdentity identity,
                     int contactLimit, int timeoutMs, long replayTtlMs, int workers, int queue) {
        this(port, table, tls.getServerSocketFactory(), new TunnelRpcClient(tls.getSocketFactory(), timeoutMs),
                identity, contactLimit, timeoutMs, replayTtlMs, workers, queue);
    }
    private TcpServer(int port, RoutingTable table, ServerSocketFactory factory, TunnelRpcClient rpc,
                      NodeIdentity identity, int contactLimit, int timeoutMs, long replayTtlMs,
                      int workers, int queue) {
        this.port = port; this.routingTable = table; this.serverSocketFactory = factory;
        this.contactLimit = contactLimit; this.timeoutMs = timeoutMs;
        this.executor = new BoundedExecutor(workers, queue);
        this.replayGuard = new ReplayGuard(Duration.ofMillis(replayTtlMs));
        // Both stores and tunnel/replay state live as long as this node, not one socket.
        this.storageService = new DhtStorageService(store, table, contactLimit);
        this.tunnelService = new TunnelService(rpc, tunnelStateStore, identity);
    }
    public void start() {
        if (stopped) { bound.countDown(); return; }
        running = true;
        try {
            ServerSocket socket = serverSocketFactory.createServerSocket(port);
            serverSocket = socket;
            if (socket instanceof SSLServerSocket tls) {
                tls.setEnabledProtocols(new String[]{"TLSv1.3"});
                tls.setNeedClientAuth(true);
            } else throw new IOException("Secure node requires TLS server socket");
            if (stopped) { socket.close(); return; }
            System.out.println("[SERVER] listening port=" + socket.getLocalPort() + " tls=" + (socket instanceof SSLServerSocket));
            bound.countDown();
            while (running && !stopped) {
                Socket client = socket.accept();
                connections.add(client);
                if (stopped) { closeClient(client); break; }
                ConnectionHandler handler = new ConnectionHandler(client, routingTable, storageService,
                        replayGuard, tunnelService, contactLimit, timeoutMs);
                if (!executor.tryExecute(() -> {
                    try { handler.run(); } finally { closeClient(client); }
                })) closeClient(client);
            }
        } catch (IOException e) {
            if (!stopped) { startupError = e; System.err.println("[SERVER] " + e); }
        } finally { bound.countDown(); stop(); }
    }
    public void awaitReady() throws IOException {
        try {
            if (!bound.await(10, TimeUnit.SECONDS)) throw new IOException("Server bind timeout");
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IOException(e); }
        if (startupError != null) throw startupError;
        if (serverSocket == null || serverSocket.isClosed()) throw new IOException("Server is not listening");
    }
    public int boundPort() { return serverSocket == null ? port : serverSocket.getLocalPort(); }
    private void closeClient(Socket socket) {
        connections.remove(socket);
        try { socket.close(); } catch (IOException ignored) {}
    }
    public void stop() {
        stopped = true; running = false;
        try { if (serverSocket != null) serverSocket.close(); } catch (IOException ignored) {}
        for (Socket connection : connections) closeClient(connection);
        executor.close();
    }
    public DhtStore getStore() { return store; }
    public DhtStorageService storageService() { return storageService; }
    public TunnelStateStore getTunnelStateStore() { return tunnelStateStore; }
}
