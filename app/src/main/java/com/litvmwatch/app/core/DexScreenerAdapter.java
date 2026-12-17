package com.litvmwatch.app.core;

import org.json.JSONArray;
import org.json.JSONObject;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Read-only DEX Screener enrichment. A chain may not be indexed; empty is not a clean bill of health. */
public final class DexScreenerAdapter {
    private DexScreenerAdapter() {}

    public static JSONArray fetchPairs(String chainSlug, List<String> tokenAddresses) throws Exception {
        JSONArray out = new JSONArray();
        if (chainSlug == null || chainSlug.trim().isEmpty() || tokenAddresses == null || tokenAddresses.isEmpty()) return out;
        List<String> addresses = new ArrayList<>();
        for (String a : tokenAddresses) if (a != null && a.matches("(?i)^0x[0-9a-f]{40}$")) addresses.add(a);
        for (int start = 0; start < addresses.size(); start += 30) {
            int end = Math.min(start + 30, addresses.size());
            StringBuilder joined = new StringBuilder();
            for (int i = start; i < end; i++) {
                if (joined.length() > 0) joined.append(",");
                joined.append(addresses.get(i));
            }
            String url = "https://api.dexscreener.com/tokens/v1/" +
                URLEncoder.encode(chainSlug.trim(), "UTF-8") + "/" + joined;
            String body = Http.get(url);
            JSONArray batch = new JSONArray(body);
            for (int i = 0; i < batch.length(); i++) {
                JSONObject pair = batch.optJSONObject(i);
                if (pair != null) out.put(pair);
            }
        }
        return out;
    }



    /** Search pairs by name/symbol text across indexed chains. Results must be chain-labelled. */
    public static JSONArray searchPairs(String query) throws Exception {
        if (query == null || query.trim().isEmpty()) return new JSONArray();
        String url = "https://api.dexscreener.com/latest/dex/search?q=" + URLEncoder.encode(query.trim(), "UTF-8");
        JSONObject payload = new JSONObject(Http.get(url));
        JSONArray pairs = payload.optJSONArray("pairs");
        return pairs == null ? new JSONArray() : pairs;
    }

    /** Latest paid/profile metadata feed; this is a discovery hint, not a complete new-pairs feed. */
    public static JSONArray fetchLatestProfiles(String chainSlug) throws Exception {
        JSONArray out = new JSONArray();
        String body = Http.get("https://api.dexscreener.com/token-profiles/latest/v1");
        String trimmed = body.trim();
        if (trimmed.startsWith("[")) {
            JSONArray src = new JSONArray(trimmed);
            for (int i = 0; i < src.length(); i++) {
                JSONObject p = src.optJSONObject(i);
                if (p != null && chainSlug.equalsIgnoreCase(p.optString("chainId", ""))) out.put(p);
            }
        } else if (trimmed.startsWith("{")) {
            JSONObject obj = new JSONObject(trimmed);
            JSONArray src = obj.optJSONArray("profiles");
            if (src == null) src = obj.optJSONArray("data");
            if (src != null) for (int i = 0; i < src.length(); i++) {
                JSONObject p = src.optJSONObject(i);
                if (p != null && chainSlug.equalsIgnoreCase(p.optString("chainId", ""))) out.put(p);
            }
            else if (chainSlug.equalsIgnoreCase(obj.optString("chainId", ""))) out.put(obj);
        }
        return out;
    }

    public static Map<String, JSONObject> bestPairsByToken(JSONArray pairs) {
        Map<String, JSONObject> best = new HashMap<>();
        if (pairs == null) return best;
        for (int i = 0; i < pairs.length(); i++) {
            JSONObject p = pairs.optJSONObject(i); if (p == null) continue;
            JSONObject base = p.optJSONObject("baseToken"), quote = p.optJSONObject("quoteToken");
            String baseAddress = base == null ? "" : base.optString("address", "").toLowerCase();
            String quoteAddress = quote == null ? "" : quote.optString("address", "").toLowerCase();
            JSONObject liq = p.optJSONObject("liquidity");
            double value = liq == null ? 0 : liq.optDouble("usd", 0);
            if (baseAddress.matches("0x[0-9a-f]{40}")) putIfBetter(best, baseAddress, p, value, "base");
            if (quoteAddress.matches("0x[0-9a-f]{40}")) putIfBetter(best, quoteAddress, p, value, "quote");
        }
        return best;
    }
    private static void putIfBetter(Map<String, JSONObject> map, String address, JSONObject pair, double liquidity, String side) {
        JSONObject old = map.get(address);
        double oldLiq = old == null || old.optJSONObject("liquidity") == null ? -1 : old.optJSONObject("liquidity").optDouble("usd", 0);
        if (old == null || liquidity > oldLiq) {
            try {
                JSONObject copy = new JSONObject(pair.toString());
                copy.put("matchedTokenAddress", address).put("matchedTokenSide", side);
                map.put(address, copy);
            } catch (Exception ignored) { map.put(address, pair); }
        }
    }
}
