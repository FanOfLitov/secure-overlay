package ru.secureoverlay.secure_overlay.experiment;

public record LookupMetric(

        String topology,

        String scenario,

        int run,

        String sourceNodeId,

        String targetNodeId,

        boolean targetKnownBefore,

        boolean intermediateUsed,

        boolean success,

        long latencyMs,

        int rpcCount,

        int iterations,
        String intermediateNodeIds,
        boolean targetIdentityVerified

) {
    public LookupMetric(String topology,String scenario,int run,String sourceNodeId,String targetNodeId,boolean targetKnownBefore,boolean intermediateUsed,boolean success,long latencyMs,int rpcCount,int iterations) {
        this(topology,scenario,run,sourceNodeId,targetNodeId,targetKnownBefore,intermediateUsed,success,latencyMs,rpcCount,iterations,"",false);
    }
}