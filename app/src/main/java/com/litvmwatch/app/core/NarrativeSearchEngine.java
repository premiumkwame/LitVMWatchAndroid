package com.litvmwatch.app.core;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Cross-source narrative discovery. It searches official catalogues and DEX-indexed pairs,
 * then applies the active preset to every candidate that has usable pair metrics. */
public final class NarrativeSearchEngine {
    private final Context context;
    public NarrativeSearchEngine(Context context) { this.context = context.getApplicationContext(); }

    public JSONObject search(String query) throws Exception {
        String q = query == null ? "" : query.trim();
        if (q.length() < 2) throw new IllegalArgumentException("Enter at least two characters for a narrative search.");

        SharedPreferences prefs = context.getSharedPreferences("watch", Context.MODE_PRIVATE);
        String dexSlug = prefs.getString("dex_chain_slug", "litvm");
        // Follow the same official-documents-only network cutover rule as the monitor.
        // If mainnet is unpublished or its RPC identity cannot be verified, stay on LiteForge.
        NetworkProfile activeNetwork;
        try { activeNetwork = MainnetDiscovery.discoverVerified(); }
        catch (Exception ignored) { activeNetwork = NetworkProfile.testnet(); }
        long activeChain = activeNetwork.chainId;
        String activeId = prefs.getString("active_preset", "launch_scout");
        TraderPreset activePreset = "custom".equals(activeId)
            ? TraderPreset.fromJson(new JSONObject(prefs.getString("custom_preset", "{}")))
            : TraderPreset.byId(activeId);

        List<String> terms = narrativeTerms(q);
        Map<String, JSONObject> candidates = new LinkedHashMap<>();
        Map<String, JSONObject> cachedRiskReports = new HashMap<>();
        try {
            String cachedScan = prefs.getString("last_scan_result", "");
            if (!cachedScan.isEmpty()) {
                JSONArray cachedItems = new JSONObject(cachedScan).optJSONArray("discoveryItems");
                if (cachedItems != null) for (int i = 0; i < cachedItems.length(); i++) {
                    JSONObject cached = cachedItems.optJSONObject(i); if (cached == null) continue;
                    JSONObject risk = cached.optJSONObject("riskReport");
                    if (risk != null && String.valueOf(NotusAdapter.BASE_CHAIN_ID).equals(cached.optString("chainId", ""))) {
                        cachedRiskReports.put(identity(cached), risk);
                    }
                }
            }
        } catch (Exception ignored) {}
        JSONArray sourceStatus = new JSONArray();
        int litvmswapFound = 0, notusFound = 0, notusLiteforgeFound = 0, dexPairsFound = 0;
        String litvmswapStatus, notusStatus, dexStatus;

        // 1) LitVMSwap: first-party token index, including launches before a DEX pair exists.
        List<JSONObject> litTokens = new ArrayList<>();
        try {
            litTokens = LitVMSwapAdapter.fetchTokens();
            for (JSONObject token : litTokens) {
                if (!matchesNarrative(token.toString(), terms)) continue;
                JSONObject item = new JSONObject(token.toString());
                long tokenChainId = token.optLong("chainId", activeChain);
                item.put("chainId", tokenChainId);
                item.put("source", "LitVMSwap Launchpad");
                item.put("stage", token.optString("stage", "LITVMSWAP · LAUNCHPAD"));
                String tokenNetwork = tokenChainId == 4441L ? "LiteForge testnet · 4441"
                    : (tokenChainId == activeChain ? activeNetwork.name + " · " + activeChain : "External EVM chain · " + tokenChainId);
                item.put("networkLabel", tokenNetwork);
                item.put("tokenAddress", token.optString("address", ""));
                item.put("narrativeRelevance", relevance(token.toString(), terms));
                item.put("narrativeMatch", matchedTerms(token.toString(), terms));
                candidates.put(identity(item), item);
                litvmswapFound++;
            }
            litvmswapStatus = "CONNECTED · " + litTokens.size() + " indexed tokens checked";
        } catch (Exception e) {
            litvmswapStatus = "UNAVAILABLE · " + shortError(e);
        }

        // 2) Notus: current v12 public index is on Base. Official docs describe a future
        // Base -> LitVM mainnet migration, so results are explicitly labelled pre-migration.
        try {
            JSONObject notus = NotusAdapter.fetchRecentTokens(180);
            JSONArray rows = notus.optJSONArray("tokens");
            if (rows != null) for (int i = 0; i < rows.length(); i++) {
                JSONObject token = rows.optJSONObject(i); if (token == null) continue;
                String searchable = token.toString();
                if (!matchesNarrative(searchable, terms)) continue;
                JSONObject item = new JSONObject(token.toString());
                item.put("tokenAddress", token.optString("address", ""));
                item.put("source", "Notus Launchpad · Base pre-migration");
                item.put("stage", "NOTUS · BASE / MIGRATION WATCH");
                item.put("chainId", NotusAdapter.BASE_CHAIN_ID);
                item.put("networkLabel", "Base · chain 8453");
                item.put("narrativeRelevance", relevance(searchable, terms));
                item.put("narrativeMatch", matchedTerms(searchable, terms));
                item.put("migrationTarget", "LitVM mainnet (planned; not yet confirmed on-chain)");
                String baseAddress = token.optString("address", "").toLowerCase(Locale.ROOT);
                JSONObject cachedRisk = cachedRiskReports.get(identity(item));
                if (cachedRisk == null) {
                    try { cachedRisk = new JSONObject(prefs.getString("notus_base_risk_cache", "{}")).optJSONObject(baseAddress); }
                    catch (Exception ignored) {}
                }
                if (cachedRisk != null) item.put("riskReport", cachedRisk);
                candidates.put(identity(item), item);
                notusFound++;
            }
            notusStatus = notus.optString("status", "CONNECTED · Notus catalogue checked");
        } catch (Exception e) {
            notusStatus = "UNAVAILABLE · " + shortError(e);
        }

        // 3) Include any new Notus LiteForge events already found by the background monitor.
        try {
            String last = prefs.getString("last_scan_result", "");
            if (!last.isEmpty()) {
                JSONArray events = new JSONObject(last).optJSONArray("factoryEvents");
                if (events != null) for (int i = 0; i < events.length(); i++) {
                    JSONObject event = events.optJSONObject(i); if (event == null) continue;
                    if (!matchesNarrative(event.toString(), terms)) continue;
                    JSONObject item = new JSONObject(event.toString());
                    item.put("name", event.optString("name", "Notus testnet launch"));
                    item.put("symbol", event.optString("symbol", ""));
                    item.put("tokenAddress", event.optString("token", ""));
                    item.put("chainId", 4441L);
                    item.put("source", "Notus · LiteForge v11 rehearsal");
                    item.put("stage", "LITEFORGE TESTNET · CURVE");
                    item.put("networkLabel", "LiteForge testnet · 4441");
                    item.put("narrativeRelevance", relevance(item.toString(), terms));
                    item.put("narrativeMatch", matchedTerms(item.toString(), terms));
                    candidates.put(identity(item), item);
                    notusLiteforgeFound++;
                }
            }
        } catch (Exception ignored) {}

        // 4) Add token-pair enrichment for known launchpad addresses.
        List<String> litAddresses = new ArrayList<>(), baseAddresses = new ArrayList<>();
        for (JSONObject item : candidates.values()) {
            String address = item.optString("tokenAddress", item.optString("address", ""));
            if (!address.matches("(?i)^0x[0-9a-f]{40}$")) continue;
            if (item.optLong("chainId", activeChain) == NotusAdapter.BASE_CHAIN_ID) baseAddresses.add(address);
            else litAddresses.add(address);
        }
        // Keep chain namespaces separate: EVM addresses can be identical on different chains.
        Map<String, JSONObject> pairByToken = new HashMap<>();
        try {
            if (!litAddresses.isEmpty()) {
                JSONArray pairs = DexScreenerAdapter.fetchPairs(dexSlug, litAddresses);
                Map<String, JSONObject> found = DexScreenerAdapter.bestPairsByToken(pairs);
                for (Map.Entry<String, JSONObject> e : found.entrySet()) pairByToken.put("lit:" + e.getKey(), e.getValue());
            }
        } catch (Exception ignored) {}
        try {
            if (!baseAddresses.isEmpty()) {
                JSONArray pairs = DexScreenerAdapter.fetchPairs("base", baseAddresses);
                Map<String, JSONObject> found = DexScreenerAdapter.bestPairsByToken(pairs);
                for (Map.Entry<String, JSONObject> e : found.entrySet()) pairByToken.put("8453:" + e.getKey(), e.getValue());
            }
        } catch (Exception ignored) {}

        // 5) DEX Screener free-text pair search, with narrative expansions. This is a pair
        // search, not a complete chain-wide new-pair feed. Results retain their actual chain.
        Set<String> seenPairs = new HashSet<>();
        List<String> dexTerms = new ArrayList<>(terms);
        // DEX Screener's search endpoint is query-based, not a complete pair feed.
        // A handful of narrative expansions is enough to broaden coverage without flooding requests.
        if (dexTerms.size() > 8) dexTerms = dexTerms.subList(0, 8);
        List<String> dexErrors = new ArrayList<>();
        for (String term : dexTerms) {
            try {
                JSONArray pairs = DexScreenerAdapter.searchPairs(term);
                for (int i = 0; i < pairs.length(); i++) {
                    JSONObject pair = pairs.optJSONObject(i); if (pair == null) continue;
                    String pairId = pair.optString("chainId", "") + ":" + pair.optString("pairAddress", "");
                    if (!seenPairs.add(pairId)) continue;
                    JSONObject selectedToken = bestNarrativeToken(pair, terms);
                    if (selectedToken == null) continue;
                    String tokenAddress = selectedToken.optString("address", "");
                    JSONObject item = new JSONObject();
                    item.put("name", selectedToken.optString("name", "Unknown token"));
                    item.put("symbol", selectedToken.optString("symbol", ""));
                    item.put("tokenAddress", tokenAddress);
                    item.put("address", tokenAddress);
                    String pairChainSlug = pair.optString("chainId", "").toLowerCase(Locale.ROOT);
                    String canonicalChainId = canonicalChainId(pairChainSlug, dexSlug, activeChain);
                    item.put("chainId", canonicalChainId);
                    item.put("dexChainSlug", pairChainSlug);
                    item.put("networkLabel", networkLabel(pairChainSlug, canonicalChainId));
                    item.put("source", "DEX Screener · pair search");
                    item.put("stage", "DEX PAIR INDEXED");
                    item.put("dexPair", pair);
                    item.put("pairUrl", pair.optString("url", ""));
                    item.put("narrativeRelevance", relevance(selectedToken.toString(), terms));
                    item.put("narrativeMatch", matchedTerms(selectedToken.toString(), terms));
                    String key = identity(item);
                    JSONObject existing = candidates.get(key);
                    if (existing != null) {
                        JSONObject oldPair = existing.optJSONObject("dexPair");
                        double oldLiquidity = oldPair == null || oldPair.optJSONObject("liquidity") == null ? -1 : oldPair.optJSONObject("liquidity").optDouble("usd", 0);
                        double newLiquidity = pair.optJSONObject("liquidity") == null ? 0 : pair.optJSONObject("liquidity").optDouble("usd", 0);
                        if (oldPair == null || newLiquidity > oldLiquidity) {
                            existing.put("dexPair", pair);
                            existing.put("pairUrl", pair.optString("url", ""));
                        }
                        if (!existing.optString("source", "").contains("DEX Screener"))
                            existing.put("pairSource", "DEX Screener");
                    } else {
                        candidates.put(key, item);
                    }
                    dexPairsFound++;
                }
            } catch (Exception e) { dexErrors.add(term + ": " + shortError(e)); }
        }

        // 6) Score every result against all built-in presets and the selected preset.
        List<JSONObject> ranked = new ArrayList<>();
        int strictMatches = 0;
        for (JSONObject item : candidates.values()) {
            String address = item.optString("tokenAddress", item.optString("address", "")).toLowerCase(Locale.ROOT);
            JSONObject pair = item.optJSONObject("dexPair");
            String chainIdentity = item.optString("chainId", "");
            String pairLookupKey = NotusAdapter.BASE_CHAIN_ID + ":" + address;
            if (!String.valueOf(NotusAdapter.BASE_CHAIN_ID).equals(chainIdentity)) pairLookupKey = "lit:" + address;
            if (pair == null && !address.isEmpty()) pair = pairByToken.get(pairLookupKey);
            if (pair != null) item.put("dexPair", pair);
            if (pair != null) {
                JSONObject activeScreen = activePreset.evaluate(pair);
                JSONObject scores = new JSONObject();
                int presetMatches = 0;
                for (TraderPreset preset : TraderPreset.all()) {
                    JSONObject evaluation = preset.evaluate(pair);
                    scores.put(preset.id, evaluation);
                    if (evaluation.optBoolean("matched", false)) presetMatches++;
                }
                item.put("screen", activeScreen);
                item.put("presetScores", scores);
                item.put("presetMatchCount", presetMatches);
                item.put("activePresetMatched", activeScreen.optBoolean("matched", false));
                item.put("stage", item.optString("stage", "DEX PAIR INDEXED"));
                if (activeScreen.optBoolean("matched", false)) strictMatches++;
            } else {
                item.put("screen", new JSONObject().put("status", "WAITING FOR DEX METRICS")
                    .put("matched", false).put("score", 0).put("dataCoverage", 0)
                    .put("reason", "Launchpad curve or token catalogue entry has no matched DEX pair yet. Market-cap, liquidity and volume filters are UNKNOWN, not failed or safe."));
                item.put("presetMatchCount", 0);
                item.put("activePresetMatched", false);
            }
            ranked.add(item);
        }

        final String targetChain = String.valueOf(activeChain);
        Collections.sort(ranked, new Comparator<JSONObject>() {
            @Override public int compare(JSONObject a, JSONObject b) {
                int active = Boolean.compare(b.optBoolean("activePresetMatched", false), a.optBoolean("activePresetMatched", false));
                if (active != 0) return active;
                int count = Integer.compare(b.optInt("presetMatchCount", 0), a.optInt("presetMatchCount", 0));
                if (count != 0) return count;
                JSONObject as = a.optJSONObject("screen"), bs = b.optJSONObject("screen");
                int score = Integer.compare(bs == null ? 0 : bs.optInt("score", 0), as == null ? 0 : as.optInt("score", 0));
                if (score != 0) return score;
                int coverage = Integer.compare(bs == null ? 0 : bs.optInt("dataCoverage", 0), as == null ? 0 : as.optInt("dataCoverage", 0));
                if (coverage != 0) return coverage;
                boolean aTarget = a.optString("chainId", "").equals(targetChain);
                boolean bTarget = b.optString("chainId", "").equals(targetChain);
                int target = Boolean.compare(bTarget, aTarget);
                if (target != 0) return target;
                return Integer.compare(b.optInt("narrativeRelevance", 0), a.optInt("narrativeRelevance", 0));
            }
        });

        JSONArray resultRows = new JSONArray();
        int cap = Math.min(100, ranked.size());
        for (int i = 0; i < cap; i++) resultRows.put(ranked.get(i));
        sourceStatus.put(source("LitVMSwap Launchpad", litvmswapStatus, litvmswapFound));
        sourceStatus.put(source("Notus · Base pre-migration", notusStatus, notusFound));
        sourceStatus.put(source("Notus · LiteForge rehearsal", "Last background scan · testnet factory events only", notusLiteforgeFound));
        sourceStatus.put(source("DEX Screener", dexErrors.isEmpty() ? "CONNECTED · free-text pair search completed" : "PARTIAL · " + dexErrors.size() + " query failure(s)", dexPairsFound));
        sourceStatus.put(source("Buckyr", "NOT WIRED · no stable public token-search endpoint/factory ABI verified", 0));
        sourceStatus.put(source("OnmiFun / LitPump / 0xPump", "NOT WIRED · verified deployment details required before enabling", 0));
        sourceStatus.put(source("MidasHand", "PROJECT WATCH · not confirmed as a token launchpad feed", 0));

        JSONObject output = new JSONObject();
        output.put("query", q);
        output.put("expandedTerms", new JSONArray(terms));
        output.put("activePreset", activePreset.name);
        output.put("activeNetwork", activeNetwork.name);
        output.put("activeChainId", activeChain);
        output.put("dexChainSlug", dexSlug);
        output.put("results", resultRows);
        output.put("totalCandidates", ranked.size());
        output.put("strictPresetMatches", strictMatches);
        output.put("litvmswapMatches", litvmswapFound);
        output.put("notusMatches", notusFound);
        output.put("dexPairHits", dexPairsFound);
        output.put("sources", sourceStatus);
        output.put("limitations", "Ranking is based on narrative text relevance and selected public screener metrics. External-chain pairs are shown with their real chain. DEX Screener search is not a full pair feed; unsupported launchpads remain visibly unwired rather than guessed.");
        return output;
    }

    private JSONObject source(String name, String status, int count) throws Exception {
        return new JSONObject().put("name", name).put("status", status).put("matches", count);
    }

    private static String canonicalChainId(String slug, String activeSlug, long activeChain) {
        if ("base".equalsIgnoreCase(slug)) return String.valueOf(NotusAdapter.BASE_CHAIN_ID);
        if (slug != null && slug.equalsIgnoreCase(activeSlug)) return String.valueOf(activeChain);
        return slug == null ? "" : slug.toLowerCase(Locale.ROOT);
    }

    private static String networkLabel(String slug, String canonicalId) {
        if ("base".equalsIgnoreCase(slug)) return "Base · chain 8453";
        if ("litvm".equalsIgnoreCase(slug) || "liteforge".equalsIgnoreCase(slug)) return "LitVM-indexed · " + canonicalId;
        if (slug == null || slug.isEmpty()) return "Unknown chain";
        return slug.toUpperCase(Locale.ROOT) + " · chain " + canonicalId;
    }

    private static String identity(JSONObject item) {
        String chain = item.optString("chainId", "");
        String address = item.optString("tokenAddress", item.optString("address", "")).toLowerCase(Locale.ROOT);
        if (address.matches("0x[0-9a-f]{40}")) return chain + ":" + address;
        return item.optString("source", "") + ":" + item.optString("symbol", "") + ":" + item.optString("name", "");
    }

    private static JSONObject bestNarrativeToken(JSONObject pair, List<String> terms) {
        JSONObject base = pair.optJSONObject("baseToken");
        JSONObject quote = pair.optJSONObject("quoteToken");
        int baseScore = base == null ? 0 : relevance(base.toString(), terms);
        int quoteScore = quote == null ? 0 : relevance(quote.toString(), terms);
        if (baseScore == 0 && quoteScore == 0) return null;
        return baseScore >= quoteScore ? base : quote;
    }

    private static boolean matchesNarrative(String text, List<String> terms) { return relevance(text, terms) > 0; }

    private static int relevance(String text, List<String> terms) {
        String hay = " " + normalize(text) + " ";
        int score = 0;
        for (String term : terms) {
            String needle = normalize(term);
            if (needle.length() >= 2 && hay.contains(" " + needle + " ")) score += needle.contains(" ") ? 3 : 1;
        }
        return score;
    }

    private static String matchedTerms(String text, List<String> terms) {
        String hay = " " + normalize(text) + " ";
        List<String> found = new ArrayList<>();
        for (String term : terms) {
            String needle = normalize(term);
            if (!needle.isEmpty() && hay.contains(" " + needle + " ")) found.add(term);
        }
        return join(found, ", ");
    }

    private static String normalize(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    private static List<String> narrativeTerms(String query) {
        LinkedHashMap<String, Boolean> terms = new LinkedHashMap<>();
        addTerm(terms, query);
        String normalized = normalize(query);
        for (String part : normalized.split("\\s+")) if (part.length() > 2) addTerm(terms, part);
        if (normalized.contains("silver") || normalized.contains("digital silver") || normalized.contains("litecoin")) {
            addTerms(terms, "digital silver", "silver", "litecoin", "ltc", "zkltc", "wzkltc", "litecoinvm");
        }
        if (normalized.contains("cat") || normalized.contains("feline") || normalized.contains("lynx")) {
            addTerms(terms, "cat", "cats", "feline", "lynx", "kitty", "kitten");
        }
        if (normalized.contains("lester") || normalized.contains("mascot")) addTerms(terms, "lester", "lester labs", "mascot");
        if (normalized.contains("chikun")) addTerms(terms, "chikun", "chicken", "chickun");
        if (normalized.contains("midas")) addTerms(terms, "midas", "midas hand", "golden hand");
        return new ArrayList<>(terms.keySet());
    }

    private static void addTerms(Map<String, Boolean> map, String... values) { for (String value : values) addTerm(map, value); }
    private static void addTerm(Map<String, Boolean> map, String value) {
        String v = value == null ? "" : value.trim();
        if (v.length() >= 2) map.put(v.toLowerCase(Locale.ROOT), true);
    }
    private static String join(List<String> values, String separator) {
        StringBuilder b = new StringBuilder();
        for (String value : values) { if (b.length() > 0) b.append(separator); b.append(value); }
        return b.toString();
    }
    private static String shortError(Exception e) {
        String value = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        return value.length() > 100 ? value.substring(0, 97) + "…" : value;
    }
}
