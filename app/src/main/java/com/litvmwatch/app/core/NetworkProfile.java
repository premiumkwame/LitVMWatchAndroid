package com.litvmwatch.app.core;

import org.json.JSONObject;
import java.math.BigInteger;
import java.util.Locale;

public final class NetworkProfile {
    public final String name;
    public final long chainId;
    public final String rpc;
    public final String explorer;
    public final String explorerApi;
    public final boolean official;
    public final String source;

    public NetworkProfile(String name, long chainId, String rpc, String explorer,
                          String explorerApi, boolean official, String source) {
        this.name = name; this.chainId = chainId; this.rpc = rpc;
        this.explorer = explorer; this.explorerApi = explorerApi;
        this.official = official; this.source = source;
    }

    public static NetworkProfile testnet() {
        return new NetworkProfile("LitVM LiteForge Testnet", 4441L,
            "https://rpc.testnet.liteforge.zeeve.net/",
            "https://explorer.testnet.liteforge.zeeve.net",
            "https://explorer.testnet.liteforge.zeeve.net/api", true,
            "LitVM official network configuration");
    }

    /** Explicit third-party Base profile used only for Notus' pre-migration feed. */
    public static NetworkProfile baseForNotus() {
        return new NetworkProfile("Base · Notus pre-migration", 8453L,
            "https://base-rpc.publicnode.com",
            "https://base.blockscout.com",
            "https://base.blockscout.com/api", false,
            "Notus developer documentation + Base public RPC / Blockscout");
    }

    public String id() { return chainId + "@" + rpc.toLowerCase(Locale.ROOT); }

    public static long parseChainId(String hex) {
        if (hex == null || !hex.startsWith("0x")) throw new IllegalArgumentException("Invalid chain id");
        return new BigInteger(hex.substring(2), 16).longValueExact();
    }

    public JSONObject toJson() {
        JSONObject j = new JSONObject();
        try { j.put("name", name); j.put("chainId", chainId); j.put("rpc", rpc);
            j.put("explorer", explorer); j.put("explorerApi", explorerApi);
            j.put("official", official); j.put("source", source); } catch (Exception ignored) {}
        return j;
    }
}
