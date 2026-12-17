package com.litvmwatch.app.core;

import org.json.JSONObject;

/**
 * Editable DEX-screening presets. Thresholds are research heuristics, not signals.
 * Missing data is represented as UNKNOWN and is never treated as a pass.
 */
public final class TraderPreset {
    public final String id;
    public final String name;
    public final String intent;
    public final double minMcap, maxMcap, minLiquidity, minVolume24h, minTransactions24h;
    public final double minBuyShare, minVolumeLiquidity, maxVolumeLiquidity, maxTop10SharePct;
    public final double minAgeHours, maxAgeHours;
    public final boolean requirePositiveH1;

    public TraderPreset(String id, String name, String intent,
                        double minMcap, double maxMcap, double minLiquidity,
                        double minVolume24h, double minTransactions24h,
                        double minBuyShare, double minVolumeLiquidity,
                        double maxVolumeLiquidity, double maxTop10SharePct, double minAgeHours,
                        double maxAgeHours, boolean requirePositiveH1) {
        this.id = id; this.name = name; this.intent = intent;
        this.minMcap = minMcap; this.maxMcap = maxMcap; this.minLiquidity = minLiquidity;
        this.minVolume24h = minVolume24h; this.minTransactions24h = minTransactions24h;
        this.minBuyShare = minBuyShare; this.minVolumeLiquidity = minVolumeLiquidity;
        this.maxVolumeLiquidity = maxVolumeLiquidity; this.maxTop10SharePct = maxTop10SharePct;
        this.minAgeHours = minAgeHours; this.maxAgeHours = maxAgeHours; this.requirePositiveH1 = requirePositiveH1;
    }

    public static TraderPreset[] all() {
        return new TraderPreset[] {
            new TraderPreset("launch_scout", "Launch Scout", "Very early pools · accept more uncertainty",
                5000, 250000, 2500, 1000, 10, 0.48, 0.05, 18, 100, 0, 3, false),
            new TraderPreset("early_build", "Early Builder", "Early discovery · developing liquidity",
                10000, 500000, 5000, 2500, 35, 0.50, 0.10, 12, 100, 0, 24, false),
            new TraderPreset("liquidity_first", "Liquidity First", "Prioritise depth and tradability",
                30000, 3000000, 20000, 10000, 75, 0.48, 0.25, 10, 100, 0.5, 168, false),
            new TraderPreset("momentum", "Momentum Confirmed", "Demand and follow-through confirmation",
                50000, 5000000, 10000, 10000, 150, 0.53, 0.5, 12, 100, 0.5, 72, true),
            new TraderPreset("strict_follow", "Strict Follow-through", "Higher activity bar · fewer candidates",
                100000, 10000000, 25000, 50000, 300, 0.55, 1.0, 10, 100, 1, 168, true)
        };
    }

    public static TraderPreset byId(String id) {
        for (TraderPreset p : all()) if (p.id.equals(id)) return p;
        return all()[0];
    }

    public static TraderPreset fromJson(JSONObject o) {
        if (o == null) return all()[0];
        return new TraderPreset("custom", "Custom screen", "Your own market filters",
            o.optDouble("minMcap", 10000), o.optDouble("maxMcap", 5000000),
            o.optDouble("minLiquidity", 10000), o.optDouble("minVolume24h", 5000),
            o.optDouble("minTransactions24h", 50), o.optDouble("minBuyShare", 0.50),
            o.optDouble("minVolumeLiquidity", 0.10), o.optDouble("maxVolumeLiquidity", 15),
            o.optDouble("maxTop10SharePct", 100), o.optDouble("minAgeHours", 0), o.optDouble("maxAgeHours", 72),
            o.optBoolean("requirePositiveH1", false));
    }

    public String summary() {
        return "$" + compact(minMcap) + "–$" + compact(maxMcap) + " MC  ·  ≥$" + compact(minLiquidity)
            + " liquidity  ·  ≤" + compact(maxAgeHours) + "h age";
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id); o.put("name", name); o.put("intent", intent);
            o.put("minMcap", minMcap); o.put("maxMcap", maxMcap); o.put("minLiquidity", minLiquidity);
            o.put("minVolume24h", minVolume24h); o.put("minTransactions24h", minTransactions24h);
            o.put("minBuyShare", minBuyShare); o.put("minVolumeLiquidity", minVolumeLiquidity);
            o.put("maxVolumeLiquidity", maxVolumeLiquidity); o.put("maxTop10SharePct", maxTop10SharePct); o.put("minAgeHours", minAgeHours);
            o.put("maxAgeHours", maxAgeHours); o.put("requirePositiveH1", requirePositiveH1);
        } catch (Exception ignored) {}
        return o;
    }

    /** Returns evidence, explicit unknowns, a score, and a strict match decision. */
    public JSONObject evaluate(JSONObject pair) { return evaluate(pair, null); }

    public JSONObject evaluate(JSONObject pair, JSONObject holderData) {
        JSONObject r = new JSONObject();
        int possible = 0, passed = 0, known = 0;
        try {
            double mcap = pair.optDouble("marketCap", 0);
            if (mcap <= 0) mcap = pair.optDouble("fdv", 0);
            double liq = pair.optJSONObject("liquidity") == null ? 0 : pair.optJSONObject("liquidity").optDouble("usd", 0);
            JSONObject vol = pair.optJSONObject("volume");
            JSONObject tx = pair.optJSONObject("txns");
            JSONObject pc = pair.optJSONObject("priceChange");
            double volume24 = vol == null ? 0 : vol.optDouble("h24", 0);
            double txn24 = 0;
            if (tx != null && tx.optJSONObject("h24") != null) {
                JSONObject h24 = tx.optJSONObject("h24"); txn24 = h24.optDouble("buys", 0) + h24.optDouble("sells", 0);
            }
            double buys1 = 0, sells1 = 0;
            if (tx != null && tx.optJSONObject("h1") != null) {
                JSONObject h1 = tx.optJSONObject("h1"); buys1 = h1.optDouble("buys", 0); sells1 = h1.optDouble("sells", 0);
            }
            long created = pair.optLong("pairCreatedAt", 0);
            double ageHours = created <= 0 ? -1 : Math.max(0, (System.currentTimeMillis() - created) / 3600000d);
            double priceH1 = pc == null ? 0 : pc.optDouble("h1", 0);
            double buyShare = (buys1 + sells1) == 0 ? -1 : buys1 / (buys1 + sells1);
            double volLiq = liq <= 0 ? -1 : volume24 / liq;

            possible += 2; boolean mcKnown = mcap > 0;
            boolean mcPass = mcKnown && mcap >= minMcap && mcap <= maxMcap;
            if (mcKnown) known += 2;
            if (mcPass) passed += 2;
            r.put("marketCap", mcap).put("marketCapKnown", mcKnown).put("marketCapPass", mcPass);

            possible += 2; boolean liqKnown = liq > 0;
            boolean liqPass = liqKnown && liq >= minLiquidity;
            if (liqKnown) known += 2; if (liqPass) passed += 2;
            r.put("liquidity", liq).put("liquidityKnown", liqKnown).put("liquidityPass", liqPass);

            possible++; boolean volumeKnown = vol != null && vol.has("h24");
            boolean volumePass = volumeKnown && volume24 >= minVolume24h;
            if (volumeKnown) known++; if (volumePass) passed++;
            r.put("volume24h", volume24).put("volumeKnown", volumeKnown).put("volumePass", volumePass);

            possible++; boolean txKnown = tx != null && tx.optJSONObject("h24") != null;
            boolean txPass = txKnown && txn24 >= minTransactions24h;
            if (txKnown) known++; if (txPass) passed++;
            r.put("transactions24h", txn24).put("transactionsKnown", txKnown).put("transactionsPass", txPass);

            possible++; boolean ageKnown = ageHours >= 0;
            boolean agePass = ageKnown && ageHours >= minAgeHours && ageHours <= maxAgeHours;
            if (ageKnown) known++; if (agePass) passed++;
            r.put("ageHours", ageHours).put("ageKnown", ageKnown).put("agePass", agePass);

            possible++; boolean ratioKnown = volLiq >= 0;
            boolean ratioPass = ratioKnown && volLiq >= minVolumeLiquidity && volLiq <= maxVolumeLiquidity;
            if (ratioKnown) known++; if (ratioPass) passed++;
            r.put("volumeLiquidityRatio", volLiq).put("volumeLiquidityKnown", ratioKnown).put("volumeLiquidityPass", ratioPass);

            possible++; boolean buyKnown = buyShare >= 0;
            boolean buyPass = buyKnown && buyShare >= minBuyShare;
            if (buyKnown) known++; if (buyPass) passed++;
            r.put("buyShare", buyShare).put("buyShareKnown", buyKnown).put("buySharePass", buyPass);

            if (requirePositiveH1) {
                possible++; boolean h1Known = pc != null && pc.has("h1");
                boolean h1Pass = h1Known && priceH1 > 0;
                if (h1Known) known++; if (h1Pass) passed++;
                r.put("priceChangeH1", priceH1).put("priceChangeH1Known", h1Known).put("priceChangeH1Pass", h1Pass);
            }
            if (maxTop10SharePct < 100) {
                possible++;
                boolean holderKnown = holderData != null && holderData.has("top10Share") && !holderData.isNull("top10Share")
                    && holderData.optDouble("top10Share", -1) >= 0;
                double top10Pct = holderKnown ? holderData.optDouble("top10Share", 0) * 100d : -1;
                boolean holderPass = holderKnown && top10Pct <= maxTop10SharePct;
                if (holderKnown) known++;
                if (holderPass) passed++;
                r.put("top10SharePct", top10Pct).put("top10ShareKnown", holderKnown).put("top10SharePass", holderPass);
            }
            int score = possible == 0 ? 0 : Math.round(100f * passed / possible);
            boolean complete = known == possible;
            r.put("score", score).put("dataCoverage", possible == 0 ? 0 : Math.round(100f * known / possible));
            r.put("matched", complete && passed == possible);
            r.put("status", !complete ? "PARTIAL DATA" : (passed == possible ? "MATCHED" : "DOES NOT MATCH"));
            r.put("passedChecks", passed).put("knownChecks", known).put("totalChecks", possible);
            r.put("reason", !complete ? "One or more required DEX metrics are unavailable; no match awarded." :
                (passed == possible ? "All active preset filters passed." : "One or more preset filters were not met."));
        } catch (Exception e) {
            try { r.put("status", "UNAVAILABLE").put("matched", false).put("reason", e.getMessage()); } catch (Exception ignored) {}
        }
        return r;
    }

    public static String compact(double n) {
        if (n >= 1000000) return String.format(java.util.Locale.US, "%.1fM", n / 1000000d);
        if (n >= 1000) return String.format(java.util.Locale.US, "%.1fK", n / 1000d);
        return String.format(java.util.Locale.US, "%.0f", n);
    }
}
