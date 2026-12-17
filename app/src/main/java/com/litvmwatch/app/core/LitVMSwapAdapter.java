package com.litvmwatch.app.core;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** First-party LitVMSwap discovery adapter using its documented public token catalogue. */
public final class LitVMSwapAdapter {
    public static final String TOKEN_INDEX = "https://litvmswap.com/api/partner/tokens";
    public static final String EXPLORE = "https://www.litvmswap.com/explore";
    public static final String LAUNCH = "https://www.litvmswap.com/launch";
    public static List<JSONObject> fetchTokens() throws Exception {
        JSONObject payload = new JSONObject(Http.get(TOKEN_INDEX));
        JSONArray arr = payload.optJSONArray("tokens");
        List<JSONObject> result = new ArrayList<>();
        if (arr == null) throw new IllegalStateException("LitVMSwap token catalogue returned no 'tokens' array");
        for (int i=0;i<arr.length();i++) {
            JSONObject t = arr.optJSONObject(i); if (t == null) continue;
            String address = t.optString("address", "");
            if (address.matches("(?i)^0x[0-9a-f]{40}$")) result.add(t);
        }
        return result;
    }
    public static JSONObject quote(String fromToken, String toToken, String amount) throws Exception {
        String url = "https://litvmswap.com/api/partner/quote?fromToken=" + fromToken + "&toToken=" + toToken + "&amount=" + amount + "&partnerFeeBps=0";
        return new JSONObject(Http.get(url));
    }
}
