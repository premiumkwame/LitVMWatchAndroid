package com.litvmwatch.app.core;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Reads explorer verification metadata/ABI where the Blockscout-style endpoint is available. */
public final class VerifiedSourceInspector {
    public static JSONObject inspect(NetworkProfile network, String address) {
        JSONObject out = new JSONObject();
        try {
            JSONObject payload = new JSONObject(Http.get(network.explorer + "/api/v2/smart-contracts/" + address));
            boolean verified = payload.optBoolean("is_verified", payload.optBoolean("verified", false));
            out.put("status", verified ? "VERIFIED_SOURCE_AVAILABLE" : "NOT_VERIFIED_OR_UNKNOWN");
            out.put("compilerVersion", payload.optString("compiler_version", "unknown"));
            out.put("name", payload.optString("name", "unknown"));
            JSONArray abi = payload.optJSONArray("abi");
            List<String> adminFunctions = new ArrayList<>();
            if (abi != null) for (int i=0;i<abi.length();i++) {
                JSONObject item=abi.optJSONObject(i); if(item==null || !"function".equals(item.optString("type"))) continue;
                String name=item.optString("name", ""); String lower=name.toLowerCase(Locale.ROOT);
                if (containsAny(lower,"mint","pause","unpause","blacklist","whitelist","settax","setfee","setmax","settrading","upgrade","grantrole","revokerole","renounceownership","transferownership","setowner")) adminFunctions.add(name);
            }
            out.put("privilegedFunctionHints", new JSONArray(adminFunctions));
            JSONArray implementations=payload.optJSONArray("implementations");
            out.put("implementationEntries", implementations == null ? 0 : implementations.length());
            String source=payload.optString("source_code", "");
            if (!source.isEmpty()) {
                String lower=source.toLowerCase(Locale.ROOT);
                out.put("sourceMentionsOnlyOwner", lower.contains("onlyowner"));
                out.put("sourceMentionsAccessControl", lower.contains("accesscontrol") || lower.contains("hasrole("));
                out.put("sourceMentionsBlacklist", lower.contains("blacklist"));
                out.put("sourceMentionsTaxOrFee", lower.contains("tax") || lower.contains("fee"));
            }
            out.put("note", "Explorer verification means source was submitted and matched by that explorer. It does not prove the contract is safe or audited. ABI/source hints need manual semantic review.");
        } catch (Exception e) {
            try { out.put("status", "UNAVAILABLE"); out.put("note", "Explorer verification endpoint unavailable: " + e.getMessage()); }
            catch (Exception ignored) {}
        }
        return out;
    }
    private static boolean containsAny(String s, String... patterns) { for(String p:patterns) if(s.contains(p)) return true; return false; }
}
