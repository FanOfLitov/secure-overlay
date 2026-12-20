#!/usr/bin/env python3
import pathlib, xml.etree.ElementTree as ET
root=pathlib.Path('build/test-results/test')
expected={
 'OverlayNodeConfigurationIntegrationTest':{'nonDefaultConfigurationReachesLiveServices'},
 'NetworkLookupCandidateFailureIntegrationTest':{'lookupContinuesAfterRealCandidateStops'},
 'TcpServerTest':{'shouldHandleSeveralClients'},
 'TlsDhtIntegrationTest':{'shouldStoreAndFindValueOverMutualTls','wrongIdentityAndUnpinnedOverloadRejected'},
 'DhtStorageIntegrationTest':{'shouldStoreAndFindNodeRecordAcrossDifferentTlsConnections'},
 'ReplicationFailureIntegrationTest':{'shouldFindValueAfterOneReplicaFails'},
 'FiveNodeBootstrapIntegrationTest':{'shouldDiscoverNetworkAndWorkAfterSeedStops'},
 'FindNodeIntegrationTest':{'shouldFindClosestNodesOverTls'},
 'MultiHopTunnelIntegrationTest':{'shouldDeliverEncryptedMessageThroughTwoRelays','threeRelaysAndMessageReplayAcrossNewTcpConnections'},
 'TunnelIdentitySubstitutionIntegrationTest':{'shouldRejectEphemeralKeySubstitutionByAuthenticatedRelay'},
 'TunnelRecoveryIntegrationTest':{'shouldAutomaticallyRebuildTunnelAfterRelayFailure'},
}
seen={}
for file in root.glob('TEST-*.xml'):
    for test in ET.parse(file).getroot().iter('testcase'):
        cls=test.attrib.get('classname','').split('.')[-1]
        name=test.attrib.get('name','').split('(')[0]
        if cls in expected and name in expected[cls]:
            assert all(test.find(tag) is None for tag in ('failure','error','skipped')), f'{cls}.{name} failed or skipped'
            seen.setdefault(cls,set()).add(name)
for cls,names in expected.items():
    missing=names-seen.get(cls,set())
    assert not missing, f'{cls}: missing tests {missing}'
    print('[PASS]',cls,', '.join(sorted(names)))
