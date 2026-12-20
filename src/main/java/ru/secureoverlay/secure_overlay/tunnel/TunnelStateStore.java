package ru.secureoverlay.secure_overlay.tunnel;
import ru.secureoverlay.secure_overlay.dht.Contact;
import javax.crypto.SecretKey;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.security.MessageDigest;

/** Node-lifetime tunnel state and application history; history survives TCP and tunnel replacement. */
public class TunnelStateStore {
    public record Endpoint(SecretKey key, String sender) {}
    private record MessageKey(String sender, UUID id) {}
    private record Delivery(UUID tunnel, byte[] payload) {}
    public enum DeliveryResult { NEW, DUPLICATE, CONFLICT, FULL }
    private final Map<UUID,ru.secureoverlay.secure_overlay.identity.NodeId> previousHops=new ConcurrentHashMap<>();
    private final Map<UUID,Contact> nextHops=new ConcurrentHashMap<>();
    private final Map<UUID,Endpoint> endpoints=new ConcurrentHashMap<>();
    private final Set<UUID> builds=ConcurrentHashMap.newKeySet();
    private final Map<MessageKey,Delivery> history=new LinkedHashMap<>();
    private final Map<UUID,byte[]> latest=new HashMap<>();
    private static final int MAX_HISTORY=10000;
    public synchronized boolean reserve(UUID id) {
        if (builds.size()>=MAX_HISTORY) return false;
        return builds.add(id);
    }
    public void putPrevious(UUID id,ru.secureoverlay.secure_overlay.identity.NodeId peer) { previousHops.put(id,peer); }
    public boolean isPrevious(UUID id,ru.secureoverlay.secure_overlay.identity.NodeId peer) { return peer!=null && peer.equals(previousHops.get(id)); }
    public void putNextHop(UUID id, Contact contact) { nextHops.put(id,contact); }
    public Contact getNextHop(UUID id) { return nextHops.get(id); }
    public void putEndpoint(UUID id, SecretKey key, String sender) { endpoints.put(id,new Endpoint(key,sender)); }
    public Endpoint endpoint(UUID id) { return endpoints.get(id); }
    public SecretKey getEndpointKey(UUID id) { Endpoint e=endpoints.get(id); return e==null?null:e.key(); }
    public synchronized DeliveryResult deliver(UUID tunnel,String sender,UUID message,byte[] payload) {
        MessageKey key=new MessageKey(sender,message); Delivery existing=history.get(key);
        if(existing!=null) return MessageDigest.isEqual(existing.payload(),payload)?DeliveryResult.DUPLICATE:DeliveryResult.CONFLICT;
        if(history.size()>=MAX_HISTORY) return DeliveryResult.FULL;
        history.put(key,new Delivery(tunnel,payload.clone())); latest.put(tunnel,payload.clone());
        return DeliveryResult.NEW;
    }
    public synchronized int messageCount() { return history.size(); }
    public synchronized byte[] getReceivedMessage(UUID id) { byte[] b=latest.get(id); return b==null?null:b.clone(); }
    public synchronized byte[] getReceivedMessage(String sender,UUID message) {
        Delivery d=history.get(new MessageKey(sender,message)); return d==null?null:d.payload().clone();
    }
    public void remove(UUID id) { nextHops.remove(id); endpoints.remove(id); previousHops.remove(id); /* Keep tombstone and message history. */ }
}
