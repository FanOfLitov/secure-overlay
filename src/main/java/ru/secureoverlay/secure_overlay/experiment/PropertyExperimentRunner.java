package ru.secureoverlay.secure_overlay.experiment;
import ru.secureoverlay.secure_overlay.config.OverlayProperties;
import ru.secureoverlay.secure_overlay.node.OverlayNode;
import ru.secureoverlay.secure_overlay.dht.record.NodeRecordKey;
import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

/** Real production nodes: independent replica failures and configurable two/three-relay extension. */
public final class PropertyExperimentRunner {
    private static Path root;
    private static OverlayNode node(String name,int relays,List<OverlayNode> nodes) throws Exception {
        var cfg=new OverlayProperties();cfg.setPort(0);cfg.setTunnelRelays(relays);
        var n=new OverlayNode(cfg,root.resolve(name));nodes.add(n);n.start();return n;
    }
    public static void main(String[] args) throws Exception {
        Path output=Path.of("experiments");Files.createDirectories(output.resolve("node-state"));
        root=Files.createTempDirectory(output.resolve("node-state"),"properties-");
        boolean ok=true;
        try(var holders=Files.newBufferedWriter(output.resolve("holder-failure-results.csv"))) {
            holders.write("run,attempted,confirmations,failed_node_id,read_success,recovery_ms\n");
            for(int run=1;run<=5;run++) {
                List<OverlayNode> nodes=new ArrayList<>();int attempted=0,confirmations=0;String failed="";long elapsed=0;boolean success=false;
                try {
                    var owner=node("holder-"+run+"-owner",2,nodes);var reader=node("holder-"+run+"-reader",2,nodes);
                    var a=node("holder-"+run+"-a",2,nodes);var b=node("holder-"+run+"-b",2,nodes);var c=node("holder-"+run+"-c",2,nodes);
                    var replicas=List.of(a,b,c);
                    for(var holder:replicas)if(!owner.learn(holder.contact())||!reader.learn(holder.contact()))throw new IllegalStateException("Contact admission failed");
                    var record=owner.localRecord(run);String key=NodeRecordKey.forNodeId(record.nodeId());
                    var result=owner.replicate(record);attempted=result.attempted();confirmations=result.successful();
                    if(attempted!=3||confirmations!=3)throw new IllegalStateException("Three independent replicas required in healthy scenario");
                    for(var holder:replicas)if(!record.equals(reader.rpc().findValue(holder.contact(),key).nodeRecord()))throw new IllegalStateException("Replica readback failed");
                    var broken=replicas.get((run-1)%3);failed=broken.identity().nodeId().toHex();broken.close();
                    try {if(reader.rpc().ping(broken.contact()))throw new IllegalStateException("Stopped holder still answers");}catch(IOException expected){}
                    long started=System.nanoTime();success=record.equals(reader.findRecord(key));elapsed=(System.nanoTime()-started)/1_000_000;
                }catch(Exception e){System.err.println("[HOLDER_FAILURE] run="+run+" "+e);}
                finally{for(var n:nodes)n.close();}
                holders.write(run+","+attempted+","+confirmations+","+failed+","+success+","+elapsed+"\n");holders.flush();ok &= success;
            }
        }
        try(var rows=Files.newBufferedWriter(output.resolve("relay-comparison.csv"))) {
            rows.write("relays,run,tunnel_id,delivered,build_ms,latency_ms,history_size\n");
            for(String file:List.of("config/extension-baseline.properties","config/extension-three-relays.properties")) {
                Properties props=new Properties();try(var in=Files.newInputStream(Path.of(file))){props.load(in);}
                int relays=Integer.parseInt(props.getProperty("overlay.tunnel-relays"));int messages=Integer.parseInt(props.getProperty("messages"));
                List<OverlayNode> nodes=new ArrayList<>();
                try {
                    for(int i=0;i<5;i++)node("relay-"+relays+"-"+i,relays,nodes);
                    var sender=nodes.getFirst();var destination=nodes.getLast();var route=new ArrayList<ru.secureoverlay.secure_overlay.dht.Contact>();
                    for(int i=1;i<=relays;i++)route.add(nodes.get(i).contact());route.add(destination.contact());
                    var built=sender.tunnels().buildMeasured(route);
                    for(int run=1;run<=messages;run++) {
                        long start=System.nanoTime();var ack=sender.tunnels().send(built.tunnel(),("extension-message-"+run).getBytes(StandardCharsets.UTF_8));
                        long elapsed=(System.nanoTime()-start)/1_000_000;
                        int history=destination.server().getTunnelStateStore().messageCount();boolean success=ack.delivered()&&history==run;
                        rows.write(relays+","+run+","+built.tunnel().tunnelId()+","+success+","+built.buildTimeMs()+","+elapsed+","+history+"\n");rows.flush();ok &= success;
                    }
                }catch(Exception e){ok=false;System.err.println("[RELAY_COMPARISON] "+e);}
                finally{for(var n:nodes)n.close();}
            }
        }
        if(!ok)throw new IllegalStateException("A property experiment failed; inspect CSV files");
    }
}
