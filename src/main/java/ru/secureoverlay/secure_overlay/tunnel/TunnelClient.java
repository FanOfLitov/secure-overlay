package ru.secureoverlay.secure_overlay.tunnel;

import ru.secureoverlay.secure_overlay.dht.Contact;
import ru.secureoverlay.secure_overlay.dht.rpc.ContactMapper;
import ru.secureoverlay.secure_overlay.identity.NodeIdentity;
import ru.secureoverlay.secure_overlay.transport.TunnelRpcClient;
import ru.secureoverlay.secure_overlay.tunnel.rpc.*;
import java.util.*;
import java.nio.ByteBuffer;

public class TunnelClient {
    private final TunnelRpcClient rpc;
    private final NodeIdentity identity;
    private final int relayCount;
    public TunnelClient(TunnelRpcClient rpc, NodeIdentity identity, int relayCount) {
        this.rpc=Objects.requireNonNull(rpc); this.identity=Objects.requireNonNull(identity); this.relayCount=relayCount;
        if(relayCount<2) throw new IllegalArgumentException("At least two relays required");
    }
    public BuiltTunnel build(List<Contact> route) throws Exception {
        if(route==null || route.size()!=relayCount+1) throw new IllegalArgumentException("Route must match configured relay count");
        UUID id=UUID.randomUUID();
        var ephemeral=TunnelCrypto.generateEphemeralKeyPair();
        var request=TunnelAuthentication.signRequest(identity,id,TunnelCrypto.encodePublicKey(ephemeral.getPublic()),
                route.stream().map(ContactMapper::toDto).toList());
        System.out.printf("[ROUTE] tunnel=%s policy=configured-route relays=%d hops=%s%n",id,relayCount,
                route.stream().map(c->c.nodeId().toHex()).toList());
        TunnelBuildResponse response=rpc.build(route.getFirst(),request);
        TunnelAuthentication.verifyResponse(request,response);
        var key=TunnelCrypto.deriveKey(ephemeral,TunnelCrypto.decodePublicKey(response.destinationEphemeralPublicKey()),id);
        return new BuiltTunnel(id,route.getFirst(),key);
    }
    public TunnelAck send(BuiltTunnel tunnel, byte[] plaintext) throws Exception {
        return send(tunnel,UUID.randomUUID(),plaintext);
    }
    public TunnelAck send(BuiltTunnel tunnel, UUID messageId, byte[] plaintext) throws Exception {
        TunnelDataRequest request=prepareMessage(tunnel,messageId,plaintext);
        TunnelAck ack=rpc.sendData(tunnel.entryRelay(),request);
        if (ack.delivered()) TunnelAuthentication.verifyAck(tunnel.key(),tunnel.tunnelId(),messageId,ack);
        return ack;
    }
    public TunnelDataRequest prepareMessage(BuiltTunnel tunnel, UUID messageId, byte[] plaintext) {
        Objects.requireNonNull(messageId); Objects.requireNonNull(plaintext);
        // UUID is inside AES-GCM authenticated ciphertext, independent of the outer frame UUID.
        byte[] body=ByteBuffer.allocate(16+plaintext.length).putLong(messageId.getMostSignificantBits())
                .putLong(messageId.getLeastSignificantBits()).put(plaintext).array();
        return new TunnelDataRequest(tunnel.tunnelId(),TunnelCrypto.encrypt(tunnel.key(),tunnel.tunnelId(),body));
    }
    public TunnelBuildMetric buildMeasured(List<Contact> route) throws Exception {
        long start=System.nanoTime(); BuiltTunnel tunnel=build(route);
        return new TunnelBuildMetric(tunnel,(System.nanoTime()-start)/1_000_000);
    }
}
