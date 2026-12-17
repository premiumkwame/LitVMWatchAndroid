package com.litvmwatch.app.core;

import org.json.JSONObject;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Discovers mainnet only from LitVM's official network-configuration document.
 * Never derives a chain ID or RPC by guessing from testnet values. */
public final class MainnetDiscovery {
    public static final String OFFICIAL_DOC = "https://docs.litvm.com/get-started-on-testnet/network-configuration.md";
    public static NetworkProfile discoverVerified() throws Exception {
        String md = Http.get(OFFICIAL_DOC);
        java.util.regex.Matcher heading = Pattern.compile("(?im)^#{2,4}\\s+(?:LitVM\\s+)?Mainnet\\b").matcher(md);
        if (!heading.find()) throw new IllegalStateException("Official mainnet section not published");
        String main = md.substring(heading.start());
        String chain = rowValue(main, "Chain ID");
        String rpc = rowValue(main, "RPC URL (HTTP)");
        if (rpc.isEmpty()) rpc = rowValue(main, "RPC URL");
        String explorer = rowValue(main, "Block explorer");
        if (explorer.isEmpty()) explorer = rowValue(main, "Block Explorer URL");
        if (isUnknown(chain) || isUnknown(rpc) || isUnknown(explorer))
            throw new IllegalStateException("Official docs still show TBA/unknown mainnet values");
        if (!chain.matches("[0-9]{1,12}")) throw new IllegalStateException("Mainnet chain ID is not a plain numeric value");
        if (!rpc.startsWith("https://") || !explorer.startsWith("https://"))
            throw new IllegalStateException("Mainnet endpoints must be HTTPS");
        long chainId = Long.parseLong(chain);
        NetworkProfile candidate = new NetworkProfile("LitVM Mainnet", chainId, slash(rpc), stripSlash(explorer),
            stripSlash(explorer) + "/api", true, OFFICIAL_DOC);
        RpcClient rpcClient = new RpcClient(candidate.rpc);
        if (rpcClient.chainId() != chainId) throw new IllegalStateException("RPC chain ID does not match official docs");
        return candidate;
    }
    private static String rowValue(String text, String key) {
        Pattern p = Pattern.compile("(?im)^\\|\\s*" + Pattern.quote(key) + "\\s*\\|\\s*([^|]+)\\|");
        Matcher m = p.matcher(text);
        if (m.find()) return clean(m.group(1));
        // Also accept simple `Key: Value` documentation if LitVM changes formatting.
        p = Pattern.compile("(?im)^\\s*" + Pattern.quote(key) + "\\s*:?\\s*([^\\r\\n|]+)");
        m = p.matcher(text); return m.find() ? clean(m.group(1)) : "";
    }
    private static String clean(String s) { return s.trim().replaceAll("[`<>]", "").replaceAll("\\s+", " "); }
    private static boolean isUnknown(String s) { String x = s.toLowerCase(); return x.isEmpty() || x.contains("tba") || x.contains("coming soon") || x.contains("not yet") || x.contains("unknown"); }
    private static String slash(String s) { return s.endsWith("/") ? s : s + "/"; }
    private static String stripSlash(String s) { return s.endsWith("/") ? s.substring(0, s.length()-1) : s; }
}
