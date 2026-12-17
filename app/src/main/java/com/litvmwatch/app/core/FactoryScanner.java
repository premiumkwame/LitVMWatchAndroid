package com.litvmwatch.app.core;

import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.HashSet;
import java.util.Set;

/** Generic event-topic scanner for individually verified launchpad factories.
 * Config line: name|chainId|factoryAddress|topic0|tokenTopicIndex|creatorTopicIndex
 */
public final class FactoryScanner {
    public static JSONArray scan(RpcClient rpc, SharedPreferences prefs, long chainId, long latestBlock,
                                 String config, StringBuilder details) {
        JSONArray discovered = new JSONArray();
        if (config == null || config.trim().isEmpty()) return discovered;
        for (String raw : config.split("[\\r\\n]+")) {
            String[] fields = raw.trim().split("\\|");
            if (fields.length < 6) continue;
            try {
                String name = fields[0].trim(); long configChain = Long.parseLong(fields[1].trim());
                String factory = fields[2].trim(), topic0 = fields[3].trim();
                int tokenIndex = Integer.parseInt(fields[4].trim()), creatorIndex = Integer.parseInt(fields[5].trim());
                if (configChain != chainId || !factory.matches("(?i)^0x[0-9a-f]{40}$") || !topic0.matches("(?i)^0x[0-9a-f]{64}$")) continue;
                String suffix = chainId + "_" + factory.toLowerCase();
                String cursorKey = "factory_cursor_" + suffix;
                if (!prefs.contains(cursorKey)) {
                    prefs.edit().putLong(cursorKey, latestBlock + 1).apply();
                    details.append(name).append(" factory first-run baseline saved at block ").append(latestBlock).append(".\\n");
                    continue;
                }
                long start = prefs.getLong(cursorKey, latestBlock + 1);
                if (start > latestBlock) continue;
                long end = Math.min(latestBlock, start + 899);
                JSONArray params = new JSONArray(); JSONObject filter = new JSONObject();
                filter.put("fromBlock", "0x" + Long.toHexString(start)); filter.put("toBlock", "0x" + Long.toHexString(end));
                filter.put("address", factory); filter.put("topics", new JSONArray().put(topic0)); params.put(filter);
                JSONArray logs = new JSONArray(rpc.call("eth_getLogs", params));
                Set<String> seen = new HashSet<>(prefs.getStringSet("factory_seen_" + suffix, new HashSet<>()));
                for (int i=0;i<logs.length();i++) {
                    JSONObject log=logs.optJSONObject(i); if(log==null) continue;
                    String tx=log.optString("transactionHash", "");
                    if (seen.contains(tx)) continue;
                    seen.add(tx);
                    JSONArray topics=log.optJSONArray("topics");
                    String token=topicAddress(topics, tokenIndex), creator=topicAddress(topics, creatorIndex);
                    JSONObject event=new JSONObject(); event.put("source", name); event.put("factory", factory);
                    event.put("token", token); event.put("creator", creator); event.put("tx", tx);
                    event.put("block", log.optString("blockNumber", ""));
                    String data = log.optString("data", "0x");
                    String eventName = decodeDynamicString(data, 0);
                    String eventSymbol = decodeDynamicString(data, 1);
                    event.put("name", eventName);
                    event.put("symbol", eventSymbol);
                    event.put("feesToHolders", decodeBool(data, 2));
                    discovered.put(event);
                    details.append(name).append(" launch event · token ").append(token).append(" · creator ").append(creator).append(" · tx ").append(tx).append("\\n");
                }
                prefs.edit().putStringSet("factory_seen_" + suffix, seen).putLong(cursorKey, end + 1).apply();
            } catch (Exception e) { details.append("Factory connector line rejected/failed: ").append(e.getMessage()).append("\\n"); }
        }
        return discovered;
    }
    private static String topicAddress(JSONArray topics, int index) {
        if (topics == null || index < 0 || index >= topics.length()) return "";
        String topic=topics.optString(index, ""); return topic.length() >= 42 ? "0x" + topic.substring(topic.length()-40) : "";
    }
    private static String decodeDynamicString(String encoded, int headWord) {
        try {
            if (encoded == null || !encoded.startsWith("0x")) return "";
            String raw = encoded.substring(2);
            int wordStart = headWord * 64;
            if (raw.length() < wordStart + 64) return "";
            int offset = new java.math.BigInteger(raw.substring(wordStart, wordStart + 64), 16).intValue();
            int lengthStart = offset * 2;
            if (offset < 0 || raw.length() < lengthStart + 64) return "";
            int length = new java.math.BigInteger(raw.substring(lengthStart, lengthStart + 64), 16).intValue();
            int start = lengthStart + 64;
            if (length < 0 || length > 256 || raw.length() < start + length * 2) return "";
            byte[] bytes = new byte[length];
            for (int i = 0; i < length; i++) bytes[i] = (byte) Integer.parseInt(raw.substring(start + i*2, start + i*2 + 2), 16);
            return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception ignored) { return ""; }
    }
    private static boolean decodeBool(String encoded, int headWord) {
        try {
            String raw = encoded.substring(2); int start = headWord * 64;
            return raw.length() >= start + 64 && !new java.math.BigInteger(raw.substring(start, start + 64), 16).equals(java.math.BigInteger.ZERO);
        } catch (Exception ignored) { return false; }
    }
}
