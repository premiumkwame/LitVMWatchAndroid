package com.litvmwatch.app.core;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Map;

public final class MonitorEngine {
    public interface Listener { void onUpdate(String status, int newTokens, int networkId, String details); }
    private final Context context;
    public MonitorEngine(Context c) { context = c.getApplicationContext(); }
    public JSONObject run(Listener listener) throws Exception {
        SharedPreferences p = context.getSharedPreferences("watch", Context.MODE_PRIVATE);
        NetworkProfile test = NetworkProfile.testnet();
        NetworkProfile active = test;
        boolean mainnetAvailable = false; String mainnetStatus = "Mainnet details are not published by official docs yet";
        try {
            NetworkProfile candidate = MainnetDiscovery.discoverVerified();
            active = candidate; mainnetAvailable = true;
            mainnetStatus = "Official mainnet settings discovered; RPC returned the published chain ID. Monitoring switches to mainnet automatically.";
        } catch (Exception e) { mainnetStatus = "Mainnet not activated: " + e.getMessage(); }

        // Active profile is testnet until the official mainnet documentation is concrete and
        // the published RPC confirms its chain ID. Once verified, the app selects mainnet.
        RpcClient rpc = new RpcClient(active.rpc);
        long chain = rpc.chainId();
        if (chain != active.chainId) throw new IllegalStateException("Wrong chain ID from active RPC: " + chain + " expected " + active.chainId);
        long block = rpc.blockNumber();
        int newTokens = 0; StringBuilder details = new StringBuilder();

        // Monitor Notus Base v12 independently from the active LitVM chain. Its public
        // creation-order cursor is stable and Base tokens are never relabelled as LitVM.
        JSONArray notusBaseTokens = new JSONArray();
        JSONArray notusBaseNewTokenObjects = new JSONArray();
        JSONArray notusBaseRiskQueue = safeJsonArray(p.getString("notus_base_risk_queue", "[]"));
        JSONObject notusBaseRiskCache = safeJsonObject(p.getString("notus_base_risk_cache", "{}"));
        JSONArray notusBaseRiskCacheOrder = safeJsonArray(p.getString("notus_base_risk_cache_order", "[]"));
        String notusBaseStatus = "Notus Base feed not checked";
        int notusBaseNewTokens = 0;
        boolean notusBaseBaseline = p.getBoolean("baseline_notus_base", false);
        long notusBaseLastOrder = p.getLong("notus_base_last_order_id", -1L);
        try {
            JSONObject baseFeed;
            if (notusBaseBaseline) {
                baseFeed = NotusAdapter.fetchTokensFromOrder(notusBaseLastOrder + 1L, 100);
                JSONArray rows = baseFeed.optJSONArray("tokens");
                if (rows == null || rows.length() == 0) {
                    // Keep a small recent window on screen even when there are no new launches.
                    baseFeed = NotusAdapter.fetchRecentTokens(15);
                    rows = baseFeed.optJSONArray("tokens");
                }
                long maxOrder = notusBaseLastOrder;
                if (rows != null) for (int i = 0; i < rows.length(); i++) {
                    JSONObject token = rows.optJSONObject(i); if (token == null) continue;
                    long orderId = token.optLong("orderId", -1L);
                    if (orderId > maxOrder) maxOrder = orderId;
                    if (orderId > notusBaseLastOrder) {
                        notusBaseNewTokens++;
                        newTokens++;
                        notusBaseNewTokenObjects.put(token);
                        details.append("Notus Base v12 new launch (pre-migration): ")
                            .append(token.optString("name", "Unknown token")).append(" $")
                            .append(token.optString("symbol", "")).append(" ")
                            .append(token.optString("address", "")).append(" · order ").append(orderId).append("\n");
                    }
                    notusBaseTokens.put(token);
                }
                if (maxOrder > notusBaseLastOrder) {
                    p.edit().putLong("notus_base_last_order_id", maxOrder).apply();
                }
                notusBaseStatus = notusBaseNewTokens > 0
                    ? "CONNECTED · " + notusBaseNewTokens + " new Base launch(es)"
                    : "CONNECTED · no new Base launches in this scan";
            } else {
                baseFeed = NotusAdapter.fetchRecentTokens(30);
                JSONArray rows = baseFeed.optJSONArray("tokens");
                long maxOrder = notusBaseLastOrder;
                if (rows != null) for (int i = 0; i < rows.length(); i++) {
                    JSONObject token = rows.optJSONObject(i); if (token == null) continue;
                    long orderId = token.optLong("orderId", -1L);
                    if (orderId > maxOrder) maxOrder = orderId;
                    notusBaseTokens.put(token);
                }
                if (maxOrder >= 0) p.edit().putLong("notus_base_last_order_id", maxOrder).putBoolean("baseline_notus_base", true).apply();
                notusBaseStatus = "CONNECTED · baseline saved; future launches will alert";
                details.append("Notus Base first-run baseline saved; existing tokens are visible but not alerted as new.\n");
            }
        } catch (Exception notusError) {
            notusBaseStatus = "UNAVAILABLE · " + (notusError.getMessage() == null ? "Notus Base catalogue did not respond" : notusError.getMessage());
            details.append("Notus Base source unavailable: ").append(notusBaseStatus).append("\n");
        }

        // Keep every newly seen Notus Base token in a persistent risk-review queue. This
        // prevents a burst of more than five launches from being skipped by the per-scan cap.
        Set<String> queuedBaseAddresses = new HashSet<>();
        for (int i = 0; i < notusBaseRiskQueue.length(); i++) {
            JSONObject queued = notusBaseRiskQueue.optJSONObject(i);
            if (queued != null) queuedBaseAddresses.add(queued.optString("address", "").toLowerCase(java.util.Locale.ROOT));
        }
        for (int i = 0; i < notusBaseNewTokenObjects.length(); i++) {
            JSONObject token = notusBaseNewTokenObjects.optJSONObject(i); if (token == null) continue;
            String address = token.optString("address", "").toLowerCase(java.util.Locale.ROOT);
            if (!address.matches("0x[0-9a-f]{40}") || queuedBaseAddresses.contains(address) || notusBaseRiskCache.has(address)) continue;
            JSONObject queued = new JSONObject();
            queued.put("address", address).put("name", token.optString("name", "Unknown token"))
                .put("symbol", token.optString("symbol", "")).put("orderId", token.optLong("orderId", -1L));
            notusBaseRiskQueue.put(queued);
            queuedBaseAddresses.add(address);
        }
        // Persist immediately after cursor advancement so a temporary Base RPC outage cannot
        // cause newly discovered launches to be skipped by the next incremental catalogue poll.
        p.edit().putString("notus_base_risk_queue", notusBaseRiskQueue.toString()).apply();
        // Include the next small batch from the queue in the visible candidate catalogue,
        // even if these entries have aged out of the latest-token window.
        for (int i = 0; i < Math.min(5, notusBaseRiskQueue.length()); i++) {
            JSONObject queued = notusBaseRiskQueue.optJSONObject(i); if (queued == null) continue;
            String address = queued.optString("address", "").toLowerCase(java.util.Locale.ROOT);
            boolean alreadyVisible = false;
            for (int j = 0; j < notusBaseTokens.length(); j++) {
                JSONObject visible = notusBaseTokens.optJSONObject(j);
                if (visible != null && address.equalsIgnoreCase(visible.optString("address", ""))) { alreadyVisible = true; break; }
            }
            if (!alreadyVisible) {
                JSONObject visible = new JSONObject(queued.toString());
                visible.put("chainId", NotusAdapter.BASE_CHAIN_ID);
                visible.put("source", "Notus Launchpad · Base pre-migration");
                visible.put("stage", "NOTUS · BASE / RISK REVIEW QUEUE");
                visible.put("networkLabel", "Base · chain 8453");
                notusBaseTokens.put(visible);
            }
        }

        String chainSuffix = Long.toString(chain);
        String seenKey = "seen_litvmswap_" + chainSuffix;
        boolean baselineSet = p.getBoolean("baseline_litvmswap_" + chainSuffix, false);
        Set<String> seen = new HashSet<>(p.getStringSet(seenKey, new HashSet<>()));
        List<JSONObject> tokens = LitVMSwapAdapter.fetchTokens();
        int litvmswapTokenCount = tokens.size();
        String dexChainSlug = p.getString("dex_chain_slug", "litvm");
        String activePresetId = p.getString("active_preset", "launch_scout");
        TraderPreset activePreset = "custom".equals(activePresetId)
            ? TraderPreset.fromJson(new JSONObject(p.getString("custom_preset", "{}")))
            : TraderPreset.byId(activePresetId);
        JSONArray dexPairs = new JSONArray();
        JSONArray dexProfiles = new JSONArray();
        String dexStatus = "DEX Screener chain index not checked";
        Map<String, JSONObject> bestDexPairs = new java.util.HashMap<>();
        List<String> tokenAddresses = new ArrayList<>();
        Map<String, JSONObject> tokenByAddress = new java.util.LinkedHashMap<>();
        for (JSONObject token : tokens) {
            String a = token.optString("address", "").toLowerCase();
            if (a.matches("0x[0-9a-f]{40}")) { tokenAddresses.add(a); tokenByAddress.put(a, token); }
        }
        try {
            dexProfiles = DexScreenerAdapter.fetchLatestProfiles(dexChainSlug);
            String profileSeenKey = "seen_dex_profiles_" + chainSuffix;
            Set<String> seenProfiles = new HashSet<>(p.getStringSet(profileSeenKey, new HashSet<>()));
            Set<String> updatedProfiles = new HashSet<>(seenProfiles);
            boolean profileBaseline = p.getBoolean("baseline_dex_profiles_" + chainSuffix, false);
            for (int i = 0; i < dexProfiles.length(); i++) {
                JSONObject profile = dexProfiles.optJSONObject(i); if (profile == null) continue;
                String a = profile.optString("tokenAddress", "").toLowerCase();
                if (!a.matches("0x[0-9a-f]{40}")) continue;
                if (!tokenByAddress.containsKey(a)) {
                    JSONObject token = new JSONObject(); token.put("address", a);
                    token.put("name", profile.optString("description", "DEX Screener profile"));
                    token.put("symbol", ""); token.put("source", "DEX Screener profile");
                    token.put("profile", profile); token.put("stage", "DEX PROFILE");
                    tokens.add(token); tokenAddresses.add(a); tokenByAddress.put(a, token);
                    String identity = chain + ":" + a;
                    if (!seenProfiles.contains(identity) && profileBaseline) {
                        newTokens++;
                        details.append("DEX Screener profile discovery: ").append(a).append("\n");
                    }
                    updatedProfiles.add(identity);
                }
            }
            p.edit().putStringSet(profileSeenKey, updatedProfiles)
                .putBoolean("baseline_dex_profiles_" + chainSuffix, true).apply();
        } catch (Exception profileError) {
            dexStatus = "DEX Screener profile feed unavailable: " + profileError.getMessage();
        }
        try {
            dexPairs = DexScreenerAdapter.fetchPairs(dexChainSlug, tokenAddresses);
            bestDexPairs = DexScreenerAdapter.bestPairsByToken(dexPairs);
            dexStatus = dexPairs.length() == 0
                ? "No LitVM pairs returned by DEX Screener for chain slug '" + dexChainSlug + "'. Profile and launchpad monitoring remain active where indexed."
                : dexPairs.length() + " DEX Screener pair row(s) returned for " + dexChainSlug;
        } catch (Exception dexError) {
            dexStatus = "DEX Screener pair lookup unavailable for '" + dexChainSlug + "': " + dexError.getMessage();
        }
        JSONArray discoveryItems = new JSONArray();
        JSONArray presetMatches = new JSONArray();
        JSONObject allPresetCounts = new JSONObject();
        for (TraderPreset preset : TraderPreset.all()) allPresetCounts.put(preset.id, 0);
        int matchCount = 0;
        for (JSONObject token : tokens) {
            JSONObject item = new JSONObject(token.toString());
            String a = token.optString("address", "").toLowerCase();
            JSONObject pair = bestDexPairs.get(a);
            item.put("stage", token.optString("stage", "CURVE / INDEXED"));
            item.put("source", token.optString("source", "LitVMSwap Launchpad"));
            if (pair != null) {
                JSONObject screen = activePreset.evaluate(pair);
                JSONObject scores = new JSONObject();
                int matchedPresetCount = 0;
                for (TraderPreset preset : TraderPreset.all()) {
                    JSONObject evaluation = preset.evaluate(pair);
                    scores.put(preset.id, evaluation);
                    if (evaluation.optBoolean("matched", false)) {
                        matchedPresetCount++;
                        allPresetCounts.put(preset.id, allPresetCounts.optInt(preset.id, 0) + 1);
                    }
                }
                item.put("dexPair", pair);
                item.put("screen", screen);
                item.put("presetScores", scores);
                item.put("presetMatchCount", matchedPresetCount);
                item.put("activePresetMatched", screen.optBoolean("matched", false));
                item.put("stage", "DEX PAIR INDEXED");
                if (screen.optBoolean("matched", false)) {
                    matchCount++;
                    presetMatches.put(item);
                }
            } else {
                item.put("dexPair", JSONObject.NULL);
                item.put("screen", new JSONObject().put("status", "WAITING FOR DEX PAIR")
                    .put("matched", false).put("reason", "No pair returned by the DEX Screener chain index. This does not mean a launchpad token is inactive or unsafe."));
                item.put("presetMatchCount", 0);
                item.put("activePresetMatched", false);
            }
            discoveryItems.put(item);
        }
        // Append the recent/new Notus Base catalogue separately, with its own chain and DEX pairs.
        List<String> baseTokenAddresses = new ArrayList<>();
        for (int i = 0; i < notusBaseTokens.length(); i++) {
            JSONObject token = notusBaseTokens.optJSONObject(i); if (token == null) continue;
            String address = token.optString("address", "").toLowerCase(java.util.Locale.ROOT);
            if (address.matches("0x[0-9a-f]{40}") && !baseTokenAddresses.contains(address)) baseTokenAddresses.add(address);
        }
        Map<String, JSONObject> baseDexPairs = new java.util.HashMap<>();
        try {
            if (!baseTokenAddresses.isEmpty()) {
                JSONArray basePairs = DexScreenerAdapter.fetchPairs("base", baseTokenAddresses);
                baseDexPairs = DexScreenerAdapter.bestPairsByToken(basePairs);
            }
        } catch (Exception baseDexError) {
            details.append("Notus Base DEX pair enrichment unavailable: ").append(baseDexError.getMessage()).append("\n");
        }
        int notusBasePairCount = 0;
        // Drain a persistent queue so launches beyond the per-scan cap are reviewed later.
        // Each source check is isolated: a Blockscout outage remains UNKNOWN without losing
        // the token from the queue or turning a failed request into a "clean" result.
        int notusBaseRiskChecked = 0;
        if (notusBaseRiskQueue.length() > 0) {
            NetworkProfile baseProfile = NetworkProfile.baseForNotus();
            try {
                RpcClient baseRpc = new RpcClient(baseProfile.rpc);
                long baseChainId = baseRpc.chainId();
                if (baseChainId != NotusAdapter.BASE_CHAIN_ID) {
                    throw new IllegalStateException("Base RPC identity mismatch: " + baseChainId);
                }
                while (notusBaseRiskQueue.length() > 0 && notusBaseRiskChecked < 5) {
                    JSONObject queued = notusBaseRiskQueue.optJSONObject(0);
                    if (queued == null) { notusBaseRiskQueue.remove(0); continue; }
                    String address = queued.optString("address", "").toLowerCase(java.util.Locale.ROOT);
                    if (!address.matches("0x[0-9a-f]{40}")) { notusBaseRiskQueue.remove(0); continue; }
                    JSONObject risk = new JSONObject();
                    JSONObject contract = new JSONObject().put("assessment", "UNAVAILABLE").put("note", "Contract endpoint not checked");
                    JSONObject holders = new JSONObject().put("status", "UNAVAILABLE").put("note", "Holder endpoint not checked");
                    JSONObject liquidity = new JSONObject().put("status", "UNVERIFIED").put("note", "No pair metadata available");
                    try { contract = ContractInspector.inspect(baseRpc, baseProfile, address); }
                    catch (Exception contractError) { contract.put("note", "Contract RPC / source check unavailable: " + shortError(contractError)); }
                    try { holders = HolderAnalyzer.inspect(baseProfile, address); }
                    catch (Exception holderError) { holders.put("status", "UNAVAILABLE").put("note", "Holder query unavailable: " + shortError(holderError)); }
                    JSONObject liquidityToken = new JSONObject(queued.toString());
                    JSONObject knownPair = baseDexPairs.get(address);
                    if (knownPair != null) liquidityToken.put("pairAddress", knownPair.optString("pairAddress", ""));
                    try { liquidity = LiquidityInspector.inspect(baseRpc, liquidityToken); }
                    catch (Exception liquidityError) { liquidity.put("status", "UNAVAILABLE").put("note", "Pool code check unavailable: " + shortError(liquidityError)); }
                    risk.put("contract", contract).put("holders", holders).put("liquidity", liquidity)
                        .put("status", "PARTIAL FIRST-PASS REVIEW")
                        .put("note", "New Notus Base token. Holder rows can be partial; pair code does not verify LP ownership or a lock. No complete creator cluster or wash-trading verdict is produced.");
                    notusBaseRiskCache.put(address, risk);
                    // Maintain a bounded local cache so SharedPreferences does not grow forever.
                    for (int k = notusBaseRiskCacheOrder.length() - 1; k >= 0; k--) {
                        if (address.equalsIgnoreCase(notusBaseRiskCacheOrder.optString(k, ""))) notusBaseRiskCacheOrder.remove(k);
                    }
                    notusBaseRiskCacheOrder.put(address);
                    notusBaseRiskQueue.remove(0);
                    notusBaseRiskChecked++;
                }
                while (notusBaseRiskCacheOrder.length() > 200) {
                    String oldest = notusBaseRiskCacheOrder.optString(0, "");
                    notusBaseRiskCacheOrder.remove(0);
                    if (!oldest.isEmpty()) notusBaseRiskCache.remove(oldest);
                }
                p.edit().putString("notus_base_risk_queue", notusBaseRiskQueue.toString())
                    .putString("notus_base_risk_cache", notusBaseRiskCache.toString())
                    .putString("notus_base_risk_cache_order", notusBaseRiskCacheOrder.toString()).apply();
                details.append("Notus Base first-pass risk reviews completed: ").append(notusBaseRiskChecked)
                    .append(" · queued for later scans: ").append(notusBaseRiskQueue.length()).append("\n");
            } catch (Exception riskSourceError) {
                details.append("Notus Base risk queue retained; Base RPC unavailable: ")
                    .append(riskSourceError.getMessage() == null ? "Base RPC did not respond" : riskSourceError.getMessage())
                    .append("\n");
            }
        }
        for (int i = 0; i < notusBaseTokens.length(); i++) {
            JSONObject token = notusBaseTokens.optJSONObject(i); if (token == null) continue;
            JSONObject item = new JSONObject(token.toString());
            String address = token.optString("address", "").toLowerCase(java.util.Locale.ROOT);
            JSONObject pair = baseDexPairs.get(address);
            item.put("source", "Notus Launchpad · Base pre-migration");
            item.put("networkLabel", "Base · chain 8453");
            item.put("chainId", NotusAdapter.BASE_CHAIN_ID);
            item.put("tokenAddress", address);
            JSONObject baseRisk = notusBaseRiskCache.optJSONObject(address);
            if (baseRisk != null) item.put("riskReport", baseRisk);
            if (pair != null) {
                notusBasePairCount++;
                JSONObject screen = activePreset.evaluate(pair);
                JSONObject scores = new JSONObject();
                int presetMatchCount = 0;
                for (TraderPreset preset : TraderPreset.all()) {
                    JSONObject evaluation = preset.evaluate(pair);
                    scores.put(preset.id, evaluation);
                    if (evaluation.optBoolean("matched", false)) {
                        presetMatchCount++;
                        allPresetCounts.put(preset.id, allPresetCounts.optInt(preset.id, 0) + 1);
                    }
                }
                item.put("dexPair", pair);
                item.put("pairUrl", pair.optString("url", ""));
                item.put("screen", screen);
                item.put("presetScores", scores);
                item.put("presetMatchCount", presetMatchCount);
                item.put("activePresetMatched", screen.optBoolean("matched", false));
                item.put("stage", "BASE · DEX PAIR INDEXED / MIGRATION WATCH");
                if (screen.optBoolean("matched", false)) {
                    matchCount++;
                    presetMatches.put(item);
                }
            } else {
                item.put("screen", new JSONObject().put("status", "WAITING FOR DEX PAIR")
                    .put("matched", false).put("score", 0).put("dataCoverage", 0)
                    .put("reason", "Notus Base token has no matched DEX Screener pair in this lookup. It remains a launchpad discovery candidate."));
                item.put("presetMatchCount", 0);
                item.put("activePresetMatched", false);
                item.put("stage", "NOTUS BASE · CURVE / MIGRATION WATCH");
            }
            discoveryItems.put(item);
        }

        List<JSONObject> rankedItems = new ArrayList<>();
        for (int i = 0; i < discoveryItems.length(); i++) {
            JSONObject item = discoveryItems.optJSONObject(i);
            if (item != null) rankedItems.add(item);
        }
        java.util.Collections.sort(rankedItems, (a, b) -> {
            int activeFirst = Boolean.compare(b.optBoolean("activePresetMatched", false), a.optBoolean("activePresetMatched", false));
            if (activeFirst != 0) return activeFirst;
            int count = Integer.compare(b.optInt("presetMatchCount", 0), a.optInt("presetMatchCount", 0));
            if (count != 0) return count;
            JSONObject as = a.optJSONObject("screen"), bs = b.optJSONObject("screen");
            int score = Integer.compare(bs == null ? 0 : bs.optInt("score", 0), as == null ? 0 : as.optInt("score", 0));
            if (score != 0) return score;
            return Long.compare(b.optLong("launchTime", 0L), a.optLong("launchTime", 0L));
        });
        discoveryItems = new JSONArray();
        for (JSONObject item : rankedItems) discoveryItems.put(item);

        Set<String> updated = new HashSet<>(seen);
        List<JSONObject> newTokenObjects = new ArrayList<>();
        for (JSONObject t : tokens) {
            if ("DEX Screener profile".equals(t.optString("source", ""))) continue;
            long tokenChain = t.optLong("chainId", t.optLong("chain_id", chain));
            if (tokenChain != chain) continue;
            String address = t.optString("address", "").toLowerCase();
            String identity = chain + ":" + address;
            if (!seen.contains(identity) && baselineSet) {
                newTokens++; newTokenObjects.add(t);
                String name = t.optString("name", t.optString("symbol", "Unknown token"));
                details.append("LitVMSwap new indexed token: ").append(name).append(" ")
                    .append(t.optString("symbol", "")).append(" ").append(address).append("\n");
                appendMetric(details, t, "marketCap", "marketCapUsd", "market_cap");
                appendMetric(details, t, "volume24h", "volume24H", "volume_24h");
                appendMetric(details, t, "raised", "raisedAmount", "totalRaised");
                appendMetric(details, t, "curveProgress", "bondingProgress", "progress");
                appendMetric(details, t, "graduationStatus", "status");
            }
            updated.add(identity);
        }
        if (!baselineSet) {
            details.append("LitVMSwap first-run baseline saved (existing catalogue entries are shown for review, not alerted as new).\n");
            int shown = 0;
            for (JSONObject t : tokens) {
                if (shown++ >= 25) break;
                details.append("Existing catalogue: ").append(t.optString("name", "Unknown"))
                    .append(" ").append(t.optString("symbol", ""))
                    .append(" ").append(t.optString("address", "")).append("\n");
            }
        }
        p.edit().putStringSet(seenKey, updated).putBoolean("baseline_litvmswap_" + chainSuffix, true)
            .putLong("last_block_" + chainSuffix, block).putLong("last_scan", System.currentTimeMillis())
            .putBoolean("mainnet_verified", mainnetAvailable).putString("mainnet_status", mainnetStatus)
            .putString("active_network_name", active.name.toUpperCase(java.util.Locale.ROOT))
            .putLong("active_chain_id", active.chainId).apply();

        // Enrich newly indexed LitVMSwap contracts with read-only contract and holder checks.
        for (JSONObject t : newTokenObjects) {
            String address = t.optString("address", "");
            try {
                JSONObject contract = ContractInspector.inspect(rpc, active, address);
                JSONObject holders = HolderAnalyzer.inspect(active, address);
                JSONObject liquidity = LiquidityInspector.inspect(rpc, t);
                String creator = t.optString("creator", t.optString("creatorAddress", t.optString("deployer", "")));
                JSONObject graph = WalletGraphAnalyzer.inspect(active, creator, holders.optJSONArray("topAddresses"));
                String pool = t.optString("poolAddress", t.optString("pairAddress", ""));
                JSONObject patterns = new JSONObject();
                if (pool.matches("(?i)^0x[0-9a-f]{40}$")) {
                    long from = Math.max(0, block - 3000);
                    patterns = TradePatternAnalyzer.inspect(rpc, address, pool, from, block);
                } else { patterns.put("status", "UNAVAILABLE"); patterns.put("note", "No verified pool address from token index"); }
                details.append("Contract screen: ").append(contract.optString("assessment"))
                    .append("; holders: ").append(holders.optString("status"))
                    .append("; liquidity: ").append(liquidity.optString("status"))
                    .append("; creator graph: ").append(graph.optString("status"))
                    .append("; pool transfer patterns: ").append(patterns.optString("status")).append("\n");
            } catch (Exception e) { details.append("Risk enrichment unavailable for ").append(address).append(": ").append(e.getMessage()).append("\n"); }
        }

        // Factory addresses are chain-specific. The bundled Notus row is a testnet rehearsal
        // configuration; new mainnet launchpad deployments must be entered separately.
        String defaultFactories = "Notus LiteForge v11 rehearsal|4441|0x39D104b3258B6A18c5d5d967CDA182Ded20Bef7F|0x696a0dd390656bd9ae82a83ea895be35c1d69569551c3f49b7cc72bd8e39995e|1|2";
        String factoryConfig = p.getString("factory_registry", defaultFactories);
        JSONArray factoryEvents = FactoryScanner.scan(rpc, p, chain, block, factoryConfig, details);
        int factoryEventCount = factoryEvents.length();
        newTokens += factoryEventCount;
        for (int i=0;i<factoryEvents.length();i++) {
            JSONObject event = factoryEvents.optJSONObject(i); if (event == null) continue;
            String token = event.optString("token", ""), creator = event.optString("creator", "");
            if (!token.matches("(?i)^0x[0-9a-f]{40}$")) continue;
            try {
                JSONObject contract = ContractInspector.inspect(rpc, active, token);
                JSONObject holders = HolderAnalyzer.inspect(active, token);
                JSONObject graph = WalletGraphAnalyzer.inspect(active, creator, holders.optJSONArray("topAddresses"));
                details.append("Factory token triage · ").append(contract.optString("assessment"))
                    .append(" · holders ").append(holders.optString("status"))
                    .append(" · creator graph ").append(graph.optString("status")).append("\n");
            } catch (Exception e) { details.append("Factory token triage unavailable for ").append(token).append(": ").append(e.getMessage()).append("\n"); }
        }

        // User-configured RSS/Atom feeds are optional and never scraped from login-walled platforms.
        String feedsRaw = p.getString("rss_feeds", "");
        if (!feedsRaw.trim().isEmpty()) {
            List<String> feedUrls = Arrays.asList(feedsRaw.split("\\s*[,;\\n]\\s*"));
            List<String> keywords = Arrays.asList(p.getString("keywords", "lester,chikun,lynx,cat,midas,silver,denario,litecoin,ltc,notus").split(","));
            List<JSONObject> feedHits = FeedScanner.scan(feedUrls, keywords);
            for (JSONObject hit : feedHits) details.append("Narrative feed hit: ").append(hit.optString("title"))
                .append(" — ").append(hit.optString("link")).append("\n");
        }

        JSONObject result = new JSONObject(); result.put("network", active.name); result.put("chainId", chain);
        result.put("block", block); result.put("litvmswapIndexedTokens", litvmswapTokenCount); result.put("newTokens", newTokens);
        result.put("notusBaseTokens", notusBaseTokens); result.put("notusBaseStatus", notusBaseStatus);
        result.put("notusBaseNewTokens", notusBaseNewTokens); result.put("notusBasePairCount", notusBasePairCount);
        result.put("factoryNewEvents", factoryEventCount); result.put("factoryEvents", factoryEvents); result.put("mainnetAvailable", mainnetAvailable); result.put("mainnetStatus", mainnetStatus);
        result.put("litvmswapFactoryStatus", "First-party token catalogue active; direct LitVMSwap factory logs require verified factory address and event ABI");
        result.put("otherLaunchpads", new JSONArray(Arrays.asList("OnmiFun: address/ABI not configured", "LitPump: address/ABI not configured", "0xPump: address/ABI not configured", "Buckyr: address/ABI not configured")));
        result.put("details", details.toString());
        result.put("dexChainSlug", dexChainSlug);
        result.put("dexScreeningStatus", dexStatus);
        result.put("dexPairCount", dexPairs.length());
        result.put("activePreset", activePreset.toJson());
        result.put("matchedTokens", matchCount);
        result.put("discoveryItems", discoveryItems);
        result.put("presetMatches", presetMatches);
        result.put("dexPairs", dexPairs);
        result.put("dexProfiles", dexProfiles);
        result.put("presetCounts", allPresetCounts);
        p.edit().putString("last_scan_result", result.toString()).apply();
        result.put("notes", "Read-only discovery monitor. New API catalogue entries and launchpad events are not buy signals.");
        if (listener != null) listener.onUpdate("Scan finished", newTokens, (int) chain, details.toString());
        return result;
    }
    private static JSONArray safeJsonArray(String raw) {
        try { return new JSONArray(raw); } catch (Exception e) { return new JSONArray(); }
    }
    private static JSONObject safeJsonObject(String raw) {
        try { return new JSONObject(raw); } catch (Exception e) { return new JSONObject(); }
    }
    private String shortError(Exception e) {
        String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        return message.length() > 120 ? message.substring(0, 117) + "…" : message;
    }
    private void appendMetric(StringBuilder out, JSONObject token, String... keys) {
        for (String key : keys) if (token.has(key) && !token.isNull(key)) {
            out.append("  ").append(key).append(": ").append(token.optString(key)).append("\n"); return;
        }
    }

}
