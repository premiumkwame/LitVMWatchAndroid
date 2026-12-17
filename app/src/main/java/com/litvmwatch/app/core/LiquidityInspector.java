package com.litvmwatch.app.core;

import org.json.JSONObject;

/** Checks only addresses/IDs actually supplied by the launchpad index; never assumes a locker. */
public final class LiquidityInspector {
    public static JSONObject inspect(RpcClient rpc, JSONObject token) throws Exception {
        JSONObject out = new JSONObject();
        String pool = first(token, "poolAddress", "pool", "pairAddress", "pair");
        String locker = first(token, "lockerAddress", "lpLocker", "locker");
        out.put("poolAddress", pool.isEmpty() ? JSONObject.NULL : pool);
        out.put("lockerAddress", locker.isEmpty() ? JSONObject.NULL : locker);
        if (!pool.matches("(?i)^0x[0-9a-f]{40}$")) {
            out.put("status", "UNVERIFIED"); out.put("note", "Token index did not expose a pool address. Discover the actual V2 pair or V3 position before claiming liquidity exists or is locked."); return out;
        }
        String poolCode = rpc.getCode(pool); boolean poolExists = poolCode != null && poolCode.length() > 4 && !poolCode.equals("0x");
        out.put("poolCodePresent", poolExists);
        if (locker.matches("(?i)^0x[0-9a-f]{40}$")) {
            String lockerCode = rpc.getCode(locker); out.put("lockerCodePresent", lockerCode != null && lockerCode.length() > 4 && !lockerCode.equals("0x"));
            out.put("status", "POOL_AND_LOCKER_ADDRESSES_FOUND_NOT_VERIFIED");
            out.put("note", "Code presence does not prove LP ownership, lock beneficiary, duration or unlock rules. Inspect locker storage/ABI and position ownership.");
        } else {
            out.put("status", poolExists ? "POOL_FOUND_LOCK_UNVERIFIED" : "POOL_CODE_MISSING");
            out.put("note", "No independently identified locker address was supplied by the token index.");
        }
        return out;
    }
    private static String first(JSONObject j, String... keys) {
        for (String k:keys) { String s=j.optString(k, ""); if (!s.isEmpty() && !"null".equalsIgnoreCase(s)) return s; }
        return "";
    }
}
