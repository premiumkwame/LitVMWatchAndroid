package com.litvmwatch.app.core;

import org.json.JSONArray;
import org.json.JSONObject;
import java.math.BigInteger;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Notus v12 discovery adapter.
 * Notus' current public pad is on Base (8453); its published migration plan says the
 * coins are intended to be recreated on LitVM mainnet. These are therefore shown as
 * PRE-MIGRATION candidates, never as tokens already live on LitVM.
 */
public final class NotusAdapter {
    public static final long BASE_CHAIN_ID = 8453L;
    public static final String BASE_RPC = "https://base-rpc.publicnode.com";
    public static final String PAD = "0x23231924281B34Bb28F10D854DB8D2DcBd7F78c5";
    private static final String TOKEN_LIST = "https://notus-pad.fun/api/launchpad/tokens";
    private static final int MAX_RECENT = 180;

    private NotusAdapter() {}

    public static JSONObject fetchRecentTokens(int requestedLimit) throws Exception {
        RpcClient rpc = checkedBaseRpc();
        String countHex = rpc.ethCall(PAD, "0x9f181b5e"); // tokenCount()
        BigInteger countBig = new BigInteger(countHex.substring(2), 16);
        long count = countBig.min(BigInteger.valueOf(Long.MAX_VALUE)).longValue();
        int limit = Math.max(1, Math.min(MAX_RECENT, requestedLimit));
        long start = Math.max(0, count - limit);
        return fetchPage(start, limit, count);
    }

    /** Incremental catalogue page keyed by Notus' stable creation orderId. */
    public static JSONObject fetchTokensFromOrder(long startOrderId, int requestedLimit) throws Exception {
        checkedBaseRpc();
        int limit = Math.max(1, Math.min(1000, requestedLimit));
        return fetchPage(Math.max(0, startOrderId), limit, -1L);
    }

    private static RpcClient checkedBaseRpc() throws Exception {
        RpcClient rpc = new RpcClient(BASE_RPC);
        long actualChain = rpc.chainId();
        if (actualChain != BASE_CHAIN_ID) {
            throw new IllegalStateException("Notus RPC identity mismatch: expected Base 8453, received " + actualChain);
        }
        return rpc;
    }

    private static JSONObject fetchPage(long start, int limit, long totalCount) throws Exception {
        String url = TOKEN_LIST + "?orderId=" + start + "&limit=" + limit;
        JSONObject payload = new JSONObject(Http.get(url));
        JSONArray rows = payload.optJSONArray("result");
        if (rows == null || payload.optInt("code", 1) == 0)
            throw new IllegalStateException("Notus token endpoint did not return a complete result page");

        List<JSONObject> tokens = new ArrayList<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null) continue;
            String address = row.optString("address", "");
            if (!address.matches("(?i)^0x[0-9a-f]{40}$")) continue;
            JSONObject token = new JSONObject(row.toString());
            token.put("address", address);
            token.put("chainId", BASE_CHAIN_ID);
            token.put("source", "Notus Launchpad · Base pre-migration");
            token.put("stage", "NOTUS · BASE / MIGRATION WATCH");
            token.put("migrationTarget", "LitVM mainnet (planned; verify each token's migration independently)");
            tokens.add(token);
        }

        Map<String, String> metadata = readNamesAndSymbols(tokens);
        for (JSONObject token : tokens) {
            String address = token.optString("address", "").toLowerCase();
            token.put("name", metadata.getOrDefault(address + ":name", "Unresolved token name"));
            token.put("symbol", metadata.getOrDefault(address + ":symbol", ""));
            token.put("networkLabel", "Base · chain 8453");
        }

        JSONArray outTokens = new JSONArray();
        for (JSONObject token : tokens) outTokens.put(token);
        JSONObject result = new JSONObject();
        result.put("count", totalCount);
        result.put("startOrderId", start);
        result.put("returned", outTokens.length());
        result.put("tokens", outTokens);
        result.put("status", "CONNECTED · " + outTokens.length() + " Notus Base catalogue row(s) from orderId " + start);
        result.put("note", "Base launchpad tokens are tracked as potential LitVM migration candidates. A migration plan is not proof that a specific token has already migrated.");
        return result;
    }

    private static Map<String, String> readNamesAndSymbols(List<JSONObject> tokens) throws Exception {
        Map<String, String> result = new HashMap<>();
        int id = 1;
        for (int start = 0; start < tokens.size(); start += 45) {
            int end = Math.min(tokens.size(), start + 45);
            JSONArray batch = new JSONArray();
            Map<Integer, String> keyById = new HashMap<>();
            int batchId = id;
            for (int i = start; i < end; i++) {
                JSONObject token = tokens.get(i);
                String address = token.optString("address", "");
                JSONObject nameCall = new JSONObject();
                nameCall.put("jsonrpc", "2.0").put("id", id).put("method", "eth_call");
                nameCall.put("params", new JSONArray().put(new JSONObject().put("to", address).put("data", "0x06fdde03")).put("latest"));
                batch.put(nameCall); keyById.put(id++, address.toLowerCase() + ":name");

                JSONObject symbolCall = new JSONObject();
                symbolCall.put("jsonrpc", "2.0").put("id", id).put("method", "eth_call");
                symbolCall.put("params", new JSONArray().put(new JSONObject().put("to", address).put("data", "0x95d89b41")).put("latest"));
                batch.put(symbolCall); keyById.put(id++, address.toLowerCase() + ":symbol");
            }
            try {
                JSONArray responses = new JSONArray(Http.postJsonArray(BASE_RPC, batch));
                for (int i = 0; i < responses.length(); i++) {
                    JSONObject response = responses.optJSONObject(i);
                    if (response == null || response.has("error")) continue;
                    int responseId = response.optInt("id", -1);
                    String key = keyById.get(responseId);
                    String value = decodeAbiString(response.optString("result", ""));
                    if (key != null && value != null && !value.trim().isEmpty()) result.put(key, value.trim());
                }
            } catch (Exception batchError) {
                // Some public RPC gateways disable JSON-RPC batch requests. Fall back to
                // individual calls for the newest 40 contracts, while keeping the source partial.
                RpcClient rpc = new RpcClient(BASE_RPC);
                int fallbackStart = Math.max(0, tokens.size() - 40);
                for (int i = fallbackStart; i < tokens.size(); i++) {
                    String address = tokens.get(i).optString("address", "");
                    try {
                        String name = decodeAbiString(rpc.ethCall(address, "0x06fdde03"));
                        String symbol = decodeAbiString(rpc.ethCall(address, "0x95d89b41"));
                        if (name != null && !name.trim().isEmpty()) result.put(address.toLowerCase() + ":name", name.trim());
                        if (symbol != null && !symbol.trim().isEmpty()) result.put(address.toLowerCase() + ":symbol", symbol.trim());
                    } catch (Exception ignored) {}
                }
                // Do not retry the remaining older pages: preserve response time and show
                // unresolved metadata as unknown rather than inventing a name or ticker.
                break;
            }
            id = Math.max(id, batchId + batch.length());
        }
        return result;
    }

    private static String decodeAbiString(String value) {
        try {
            if (value == null || !value.startsWith("0x")) return "";
            String raw = value.substring(2);
            if (raw.length() < 64) return "";
            int start;
            int length;
            // Standard ABI dynamic string: offset word, length word, UTF-8 bytes.
            long offset = new BigInteger(raw.substring(0, 64), 16).longValue();
            if (offset >= 32 && offset * 2 + 64 <= raw.length()) {
                start = (int) (offset * 2);
                length = new BigInteger(raw.substring(start, start + 64), 16).intValue();
                start += 64;
            } else {
                // Accommodate older bytes32-style ERC-20 metadata returns.
                start = 0;
                length = Math.min(32, raw.length() / 2);
            }
            if (length <= 0 || length > 512 || start + length * 2 > raw.length()) return "";
            byte[] bytes = new byte[length];
            for (int i = 0; i < length; i++) bytes[i] = (byte) Integer.parseInt(raw.substring(start + i * 2, start + i * 2 + 2), 16);
            int clean = 0;
            while (clean < bytes.length && bytes[clean] != 0) clean++;
            return new String(bytes, 0, clean, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception ignored) { return ""; }
    }
}
