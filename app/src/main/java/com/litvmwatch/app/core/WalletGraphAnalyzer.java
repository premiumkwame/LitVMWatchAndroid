package com.litvmwatch.app.core;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Explorer-derived funding-counterparty overlap. Heuristic only; common exchanges/services create false links. */
public final class WalletGraphAnalyzer {
    public static JSONObject inspect(NetworkProfile network, String creator, JSONArray topHolders) throws Exception {
        JSONObject out = new JSONObject();
        if (creator == null || !creator.matches("(?i)^0x[0-9a-f]{40}$")) {
            out.put("status", "UNAVAILABLE"); out.put("note", "Creator address missing from token index"); return out;
        }
        Set<String> creatorFunders = funders(network, creator);
        Map<String,Integer> overlap = new HashMap<>();
        int checked = 0;
        if (topHolders != null) for (int i=0;i<Math.min(10,topHolders.length());i++) {
            String holder = topHolders.optString(i, "");
            if (!holder.matches("(?i)^0x[0-9a-f]{40}$") || holder.equalsIgnoreCase(creator)) continue;
            checked++;
            for (String f : funders(network, holder)) if (creatorFunders.contains(f)) overlap.put(f, overlap.getOrDefault(f,0)+1);
        }
        JSONArray shared = new JSONArray();
        for (Map.Entry<String,Integer> e : overlap.entrySet()) {
            JSONObject row = new JSONObject(); row.put("fundingAddress", e.getKey()); row.put("holderLinks", e.getValue()); shared.put(row);
        }
        out.put("status", "PARTIAL"); out.put("creator", creator); out.put("holdersChecked", checked);
        out.put("sharedFundingCounterparties", shared);
        out.put("note", "Only recent explorer-visible transaction counterparties are compared. Shared exchanges, bridges, faucets or relayers can create false positives; this is not proof of common ownership.");
        return out;
    }
    private static Set<String> funders(NetworkProfile network, String address) throws Exception {
        String url = network.explorer + "/api/v2/addresses/" + address + "/transactions";
        JSONObject payload = new JSONObject(Http.get(url)); JSONArray items = payload.optJSONArray("items");
        Set<String> found = new HashSet<>(); if (items == null) return found;
        for (int i=0;i<Math.min(30,items.length());i++) {
            JSONObject tx = items.optJSONObject(i); if (tx == null) continue;
            JSONObject to = tx.optJSONObject("to"); JSONObject from = tx.optJSONObject("from");
            String toHash = to == null ? "" : to.optString("hash", "");
            String fromHash = from == null ? "" : from.optString("hash", "");
            String value = tx.optString("value", "0");
            // Native-value transfers into the address are a weak signal of funding.
            if (toHash.equalsIgnoreCase(address) && !value.equals("0") && fromHash.matches("(?i)^0x[0-9a-f]{40}$")) found.add(fromHash.toLowerCase());
        }
        return found;
    }
}
