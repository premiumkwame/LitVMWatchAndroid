package com.litvmwatch.app.core;

import org.json.JSONArray;
import org.json.JSONObject;

/** Uses Blockscout API v2 where available; returns UNKNOWN when the explorer does not expose holder data. */
public final class HolderAnalyzer {
    public static JSONObject inspect(NetworkProfile profile, String token) throws Exception {
        String url = profile.explorer + "/api/v2/tokens/" + token + "/holders";
        JSONObject response = new JSONObject(Http.get(url));
        JSONArray items = response.optJSONArray("items");
        JSONObject out = new JSONObject();
        if (items == null) { out.put("status", "UNAVAILABLE"); out.put("note", "Explorer did not return the Blockscout holders schema"); return out; }
        double total = 0; double top1 = 0; double top5 = 0; double top10 = 0;
        JSONArray topAddresses = new JSONArray();
        for (int i=0;i<items.length();i++) {
            JSONObject item = items.optJSONObject(i); if (item == null) continue;
            JSONObject holder = item.optJSONObject("address");
            String holderAddress = holder == null ? item.optString("address_hash", "") : holder.optString("hash", "");
            if (i < 10 && holderAddress.matches("(?i)^0x[0-9a-f]{40}$")) topAddresses.put(holderAddress);
            String valueText = item.optString("value", "0");
            double v; try { v = new java.math.BigDecimal(valueText).doubleValue(); } catch (Exception e) { v = 0; }
            if (v > 0) { total += v; if (i == 0) top1 = v; if (i < 5) top5 += v; if (i < 10) top10 += v; }
        }
        out.put("status", "PARTIAL"); out.put("returnedHolderRows", items.length()); out.put("topAddresses", topAddresses);
        out.put("top1Share", total > 0 ? top1/total : JSONObject.NULL);
        out.put("top5Share", total > 0 ? top5/total : JSONObject.NULL); out.put("top10Share", total > 0 ? top10/total : JSONObject.NULL);
        out.put("note", "Concentration is calculated only over rows returned by the explorer; verify pagination, decimals, LP/locker and burn addresses.");
        return out;
    }
}
