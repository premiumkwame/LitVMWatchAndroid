package com.litvmwatch.app.core;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.HashMap;
import java.util.Map;

/** Transfer-log pattern screen for a known pool. Transfer churn is NOT measured swap volume. */
public final class TradePatternAnalyzer {
    private static final String TRANSFER_TOPIC = "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef";
    public static JSONObject inspect(RpcClient rpc, String token, String pool, long fromBlock, long toBlock) throws Exception {
        JSONObject out = new JSONObject();
        if (!pool.matches("(?i)^0x[0-9a-f]{40}$")) { out.put("status", "UNAVAILABLE"); out.put("note", "A verified pool/pair address is required before pool-directed transfer analysis."); return out; }
        JSONArray p = new JSONArray(); JSONObject filter = new JSONObject(); filter.put("fromBlock", "0x"+Long.toHexString(fromBlock));
        filter.put("toBlock", "0x"+Long.toHexString(toBlock)); filter.put("address", token); filter.put("topics", new JSONArray().put(TRANSFER_TOPIC)); p.put(filter);
        JSONArray logs = new JSONArray(rpc.call("eth_getLogs", p));
        Map<String,Integer> txCounts = new HashMap<>();
        Map<String,Integer> buys = new HashMap<>(); Map<String,Integer> sells = new HashMap<>();
        int involvingPool=0;
        for (int i=0;i<logs.length();i++) {
            JSONObject log=logs.optJSONObject(i); if(log==null) continue; JSONArray topics=log.optJSONArray("topics"); if(topics==null||topics.length()<3)continue;
            String from=topicAddr(topics.optString(1)); String to=topicAddr(topics.optString(2));
            if(from.equalsIgnoreCase(pool)||to.equalsIgnoreCase(pool)) {
                involvingPool++; String tx=log.optString("transactionHash",""); txCounts.put(tx,txCounts.getOrDefault(tx,0)+1);
                if (from.equalsIgnoreCase(pool) && !to.isEmpty()) buys.put(to,buys.getOrDefault(to,0)+1);
                if (to.equalsIgnoreCase(pool) && !from.isEmpty()) sells.put(from,sells.getOrDefault(from,0)+1);
            }
        }
        int bothDirections=0, repeatActivity=0;
        for (Map.Entry<String,Integer> e : buys.entrySet()) {
            int sellCount=sells.getOrDefault(e.getKey(),0);
            if(sellCount>0) bothDirections++;
            if(e.getValue()+sellCount>=5) repeatActivity++;
        }
        int multiTransferTx=0; for(int n:txCounts.values()) if(n>2) multiTransferTx++;
        out.put("status", "PARTIAL"); out.put("poolDirectedTransferLogs", involvingPool); out.put("uniqueTransactions", txCounts.size());
        out.put("poolToWalletTransferEvents", sum(buys)); out.put("walletToPoolTransferEvents", sum(sells));
        out.put("walletsWithBothDirections", bothDirections); out.put("walletsWithFivePlusPoolTransfers", repeatActivity);
        out.put("transactionsWithThreePlusTransfers", multiTransferTx);
        out.put("note", "Repeated transfer patterns are only a triage hint. This is not wash-trading detection or verified swap volume; routers, aggregators and LP mechanics can create normal multi-transfer routes.");
        return out;
    }
    private static int sum(Map<String,Integer> values){int total=0;for(int v:values.values())total+=v;return total;}
    private static String topicAddr(String t){return t.length()>=42?"0x"+t.substring(t.length()-40):"";}
}
