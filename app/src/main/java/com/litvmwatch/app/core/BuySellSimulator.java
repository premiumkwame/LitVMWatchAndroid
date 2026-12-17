package com.litvmwatch.app.core;

import org.json.JSONObject;

/** Read-only LitVMSwap quote + eth_call simulation. Never broadcasts a transaction. */
public final class BuySellSimulator {
    public static JSONObject simulate(String fromToken, String toToken, String amount, String publicAddress, RpcClient rpc) throws Exception {
        if (!publicAddress.matches("(?i)^0x[0-9a-f]{40}$")) throw new IllegalArgumentException("Enter a public address for eth_call simulation; no private key is used.");
        JSONObject request = new JSONObject(); request.put("fromToken", fromToken); request.put("toToken", toToken);
        request.put("amount", amount); request.put("userAddress", publicAddress);
        request.put("referrerAddress", publicAddress); request.put("partnerFeeBps", 0);
        JSONObject quote = new JSONObject(Http.get("https://litvmswap.com/api/partner/quote?fromToken="+fromToken+"&toToken="+toToken+"&amount="+amount+"&partnerFeeBps=0"));
        JSONObject swap = new JSONObject(Http.postJson("https://litvmswap.com/api/partner/swap", request));
        JSONObject tx = swap.optJSONObject("transaction"); if (tx == null) tx = swap;
        String to = tx.optString("to", ""); String data = tx.optString("data", ""); String value = tx.optString("value", "0x0");
        if (!to.matches("(?i)^0x[0-9a-f]{40}$") || !data.startsWith("0x")) {
            JSONObject out = new JSONObject(); out.put("status", "QUOTE_ONLY"); out.put("quote", quote);
            out.put("note", "Swap endpoint response did not expose a simulation-ready transaction object. No transaction was submitted."); return out;
        }
        JSONObject call = new JSONObject(); call.put("from", publicAddress); call.put("to", to); call.put("data", data); call.put("value", value);
        org.json.JSONArray params = new org.json.JSONArray(); params.put(call); params.put("latest");
        String result = rpc.call("eth_call", params);
        JSONObject out = new JSONObject(); out.put("status", "ETH_CALL_SUCCEEDED"); out.put("quote", quote); out.put("simulationResult", result);
        out.put("note", "A successful eth_call is a state-dependent dry-run only; it does not guarantee execution, slippage, allowance, tax or future sellability. No transaction was signed or broadcast."); return out;
    }
}
