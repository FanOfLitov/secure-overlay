package ru.secureoverlay.secure_overlay.dht.lookup;

import ru.secureoverlay.secure_overlay.dht.Contact;
import ru.secureoverlay.secure_overlay.dht.RoutingTable;
import ru.secureoverlay.secure_overlay.dht.XorDistance;
import ru.secureoverlay.secure_overlay.dht.rpc.ContactMapper;
import ru.secureoverlay.secure_overlay.dht.rpc.FindNodeResponse;
import ru.secureoverlay.secure_overlay.identity.NodeId;
import ru.secureoverlay.secure_overlay.transport.DhtRpc;


import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;


public class IterativeNodeLookup {

    private final RoutingTable routingTable;

    private final DhtRpc rpcClient;

    private final int alpha;

    private final int resultLimit;

    private final ExecutorService executor;


    public IterativeNodeLookup(
            RoutingTable routingTable,
            DhtRpc rpcClient,
            int alpha,
            int resultLimit
    ) {

        if (routingTable == null) {

            throw new IllegalArgumentException(
                    "Routing table must not be null"
            );
        }


        if (rpcClient == null) {

            throw new IllegalArgumentException(
                    "RPC client must not be null"
            );
        }


        if (alpha <= 0) {

            throw new IllegalArgumentException(
                    "Alpha must be positive"
            );
        }


        if (resultLimit <= 0) {

            throw new IllegalArgumentException(
                    "Result limit must be positive"
            );
        }


        this.routingTable =
                routingTable;

        this.rpcClient =
                rpcClient;

        this.alpha =
                alpha;

        this.resultLimit =
                resultLimit;


        this.executor =
                Executors.newFixedThreadPool(
                        alpha
                );
    }


    public NodeLookupResult lookup(
            NodeId target
    ) {

        if (target == null) {

            throw new IllegalArgumentException(
                    "Target NodeID must not be null"
            );
        }


        Map<NodeId, Contact> candidates =
                new HashMap<>();


        Set<NodeId> queried =
                new HashSet<>();


        List<String> intermediateIds = new ArrayList<>();
        int rpcCount =
                0;

        int iterations =
                0;


        /*
         * Начинаем только с контактов,
         * которые уже есть в локальной
         * routing table.
         */
        for (Contact contact :
                routingTable.findClosest(
                        target,
                        resultLimit
                )) {

            candidates.put(
                    contact.nodeId(),
                    contact
            );
        }


        while (true) {

            /*
             * Если искомый NodeID уже появился
             * среди известных кандидатов,
             * lookup успешно завершён.
             */
            Contact targetContact =
                    candidates.get(
                            target
                    );


            if (targetContact != null) {
                boolean verified = !rpcClient.requiresTargetVerification();
                if (!verified) {
                    rpcCount++;
                    try { verified = rpcClient.ping(targetContact); }
                    catch (Exception e) {
                        System.err.println("[LOOKUP] target identity/liveness rejected: " + target);
                    }
                }
                if (verified) {
                    routingTable.addOrRefresh(targetContact);
                    return new NodeLookupResult(targetContact, closest(candidates, target), rpcCount, iterations, intermediateIds, rpcClient.requiresTargetVerification());
                }
                candidates.remove(target);
                queried.add(target);
            }



            /*
             * Выбираем до alpha ближайших
             * ещё не опрошенных узлов.
             */
            List<Contact> batch =
                    candidates
                            .values()
                            .stream()

                            .filter(
                                    contact ->
                                            !queried.contains(
                                                    contact.nodeId()
                                            )
                            )

                            .sorted(
                                    Comparator.comparing(
                                            contact ->
                                                    XorDistance.between(
                                                            contact.nodeId(),
                                                            target
                                                    )
                                    )
                            )

                            .limit(
                                    alpha
                            )

                            .toList();


            /*
             * Не осталось никого,
             * кого можно спросить.
             *
             * Возвращаем ближайшие известные
             * контакты и found = null.
             */
            if (batch.isEmpty()) {

                return new NodeLookupResult(null, closest(candidates,target),rpcCount,iterations,intermediateIds,false);
            }


            iterations++;


            /*
             * Помечаем batch опрошенным
             * до запуска RPC, чтобы не
             * запросить один контакт повторно.
             */
            for (Contact contact : batch) {

                queried.add(
                        contact.nodeId()
                );
            }


            List<CompletableFuture<LookupRpcResult>>
                    futures =
                    new ArrayList<>();


            /*
             * Kademlia lookup выполняет
             * до alpha RPC параллельно.
             */
            for (Contact contact : batch) {

                CompletableFuture<LookupRpcResult>
                        future =
                        CompletableFuture.supplyAsync(
                                () ->
                                        queryContact(
                                                contact,
                                                target
                                        ),
                                executor
                        );


                futures.add(
                        future
                );
            }


            /*
             * Собираем результаты текущей
             * итерации.
             */
            for (CompletableFuture<LookupRpcResult>
                    future : futures) {

                LookupRpcResult rpcResult =
                        future.join();


                rpcCount++;


                if (!rpcResult.successful()) {

                    System.err.println(
                            "[LOOKUP] Failed to query "
                                    + rpcResult
                                    .queriedContact()
                                    .nodeId()
                                    .toHex()
                                    + ": "
                                    + errorMessage(
                                    rpcResult.error()
                            )
                    );


                    candidates.remove(rpcResult.queriedContact().nodeId());
                    continue;
                }


                if (!rpcResult.queriedContact().nodeId().equals(target)) intermediateIds.add(rpcResult.queriedContact().nodeId().toHex());
                routingTable.addOrRefresh(rpcResult.queriedContact());
                FindNodeResponse response = rpcResult.response();


                if (response == null
                        || response.contacts() == null) {

                    continue;
                }


                /*
                 * Добавляем контакты,
                 * найденные через промежуточный
                 * DHT-узел.
                 */
                for (var dto :
                        response.contacts()) {

                    Contact discovered;

                    try {

                        discovered =
                                ContactMapper.fromDto(
                                        dto
                                );

                    } catch (Exception e) {

                        System.err.println(
                                "[LOOKUP] Ignoring invalid contact: "
                                        + e.getMessage()
                        );

                        continue;
                    }


                    /*
                     * Не добавляем самого себя
                     * как кандидата.
                     */



                    if (discovered.nodeId().equals(routingTable.localNodeId())) continue;
                    if (queried.contains(discovered.nodeId()) && !candidates.containsKey(discovered.nodeId())) continue;
                    candidates.putIfAbsent(discovered.nodeId(), discovered);


                    if (!rpcClient.requiresTargetVerification()) routingTable.addOrRefresh(discovered);
                }
            }
        }
    }


    private LookupRpcResult queryContact(
            Contact contact,
            NodeId target
    ) {

        try {

            FindNodeResponse response =
                    findNode(
                            contact,
                            target
                    );


            return new LookupRpcResult(
                    contact,
                    response,
                    null
            );


        } catch (Exception e) {

            return new LookupRpcResult(
                    contact,
                    null,
                    e
            );
        }
    }


    private FindNodeResponse findNode(Contact contact, NodeId target) throws Exception {
        // Contact carries the expected NodeID; production RPC refuses an unpinned address.
        return rpcClient.findNode(contact, target);
    }

    private List<Contact> closest(
            Map<NodeId, Contact> candidates,
            NodeId target
    ) {

        return candidates
                .values()
                .stream()

                .sorted(
                        Comparator.comparing(
                                contact ->
                                        XorDistance.between(
                                                contact.nodeId(),
                                                target
                                        )
                        )
                )

                .limit(
                        resultLimit
                )

                .toList();
    }


    private static String errorMessage(
            Throwable error
    ) {

        if (error == null) {

            return "unknown error";
        }


        String message =
                error.getMessage();


        if (message == null
                || message.isBlank()) {

            return error
                    .getClass()
                    .getSimpleName();
        }


        return message;
    }


    public void shutdown() {

        executor.shutdown();
    }
}