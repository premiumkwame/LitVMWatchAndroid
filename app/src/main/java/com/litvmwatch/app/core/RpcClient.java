package com.litvmwatch.app.core;

import org.json.JSONArray;
import org.json.JSONObject;
import java.math.BigInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class RpcClient {
    private final String rpc;
    private final AtomicLong requestId = new AtomicLong(1);
    public RpcClient(String rpc) { this.rpc = rpc; }
    public String call(String method, JSONArray params) throws Exception {
        JSONObject req = new JSONObject(); req.put("jsonrpc", "2.0"); req.put("id", requestId.getAndIncrement());
        req.put("method", method); req.put("params", params);
        JSONObject response = new JSONObject(Http.postJson(rpc, req));
        if (response.has("error")) throw new IllegalStateException(response.getJSONObject("error").optString("message", "RPC error"));
        return response.optString("result", "");
    }
    public long chainId() throws Exception { return NetworkProfile.parseChainId(call("eth_chainId", new JSONArray())); }
    public long blockNumber() throws Exception { return new BigInteger(call("eth_blockNumber", new JSONArray()).substring(2), 16).longValue(); }
    public String getCode(String address) throws Exception { JSONArray p = new JSONArray(); p.put(address); p.put("latest"); return call("eth_getCode", p); }
    public String ethCall(String to, String data) throws Exception { JSONObject o = new JSONObject(); o.put("to", to); o.put("data", data); JSONArray p = new JSONArray(); p.put(o); p.put("latest"); return call("eth_call", p); }
    public String storage(String address, String slot) throws Exception { JSONArray p = new JSONArray(); p.put(address); p.put(slot); p.put("latest"); return call("eth_getStorageAt", p); }
}
