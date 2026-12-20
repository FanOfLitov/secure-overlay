package ru.secureoverlay.secure_overlay.dht.lookup;
import ru.secureoverlay.secure_overlay.dht.Contact;
import java.util.List;
public record NodeLookupResult(Contact found, List<Contact> closest, int rpcCount, int iterations,
                               List<String> intermediateNodeIds, boolean targetIdentityVerified) {
    public NodeLookupResult { closest=List.copyOf(closest); intermediateNodeIds=List.copyOf(intermediateNodeIds); }
    public NodeLookupResult(Contact found,List<Contact> closest,int rpcCount,int iterations) {
        this(found,closest,rpcCount,iterations,List.of(),false);
    }
    public boolean isFound() { return found!=null; }
}
