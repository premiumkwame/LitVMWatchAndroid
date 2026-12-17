package com.litvmwatch.app.core;

import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Heuristic read-only checks. Selector/code matches are hints, not proof of behavior. */
public final class ContractInspector {
    public static JSONObject inspect(RpcClient rpc, String address) throws Exception {
        return inspect(rpc, null, address);
    }
    public static JSONObject inspect(RpcClient rpc, NetworkProfile profile, String address) throws Exception {
        JSONObject out = new JSONObject(); List<String> notes = new ArrayList<>();
        String code = rpc.getCode(address);
        boolean hasCode = code != null && code.length() > 4 && !code.equals("0x");
        out.put("hasCode", hasCode);
        if (!hasCode) notes.add("No bytecode returned at this address");
        String hex = code == null ? "" : code.toLowerCase(Locale.ROOT);
        // EIP-1967 implementation/beacon/admin slots. Non-zero slot values require manual confirmation.
        String impl = safeStorage(rpc, address, "0x360894a13ba1a3210667c828492db98dca3e2076cc3735a920a3ca505d382bbc");
        String admin = safeStorage(rpc, address, "0xb53127684a568b3173ae13b9f8a6016e243e63b6e8ee1178d6a717850b5d6103");
        String beacon = safeStorage(rpc, address, "0xa3f0ad74e5423aebfd80d3ef4346578335a9a72aeaee59ff6cb3582b35133d50");
        boolean hasImpl = nonZero(impl), hasAdmin = nonZero(admin), hasBeacon = nonZero(beacon);
        out.put("eip1967ImplementationSlot", hasImpl); out.put("eip1967AdminSlot", hasAdmin); out.put("eip1967BeaconSlot", hasBeacon);
        if (hasImpl || hasAdmin || hasBeacon) notes.add("EIP-1967 proxy/admin/beacon storage is non-zero; verify implementation and upgrade authority");
        boolean clone = hex.contains("363d3d373d3d3d363d73") && hex.contains("5af43d82803e903d91602b57fd5bf3");
        out.put("minimalProxyPattern", clone);
        if (clone) notes.add("Bytecode resembles an EIP-1167 minimal proxy; inspect its implementation address");
        String owner = "unknown";
        try { String ret = rpc.ethCall(address, "0x8da5cb5b"); if (ret != null && ret.length() >= 66) owner = "0x" + ret.substring(ret.length()-40); }
        catch (Exception e) { owner = "unavailable/reverted"; }
        out.put("ownerProbe", owner);
        if ("unavailable/reverted".equals(owner)) notes.add("owner() unavailable or reverted — NOT proof that ownership is renounced");
        else if (!"unknown".equals(owner) && !owner.equalsIgnoreCase("0x0000000000000000000000000000000000000000")) notes.add("owner() returned a non-zero address; inspect its permissions");
        out.put("tokenName", readString(rpc, address, "0x06fdde03"));
        out.put("tokenSymbol", readString(rpc, address, "0x95d89b41"));
        out.put("decimals", readUint(rpc, address, "0x313ce567"));
        out.put("totalSupplyRaw", readUint(rpc, address, "0x18160ddd"));
        // Selector strings only indicate possible code paths; selectors may be present in metadata/dead code.
        String[][] selectors = {{"40c10f19","mint(address,uint256)"},{"8456cb59","pause()"},{"3f4ba83a","unpause()"},{"f2fde38b","transferOwnership(address)"},{"715018a6","renounceOwnership()"},{"e47d6060","blacklist(address)"},{"dd62ed3e","allowance(address,address)"},{"a9059cbb","transfer(address,uint256)"},{"095ea7b3","approve(address,uint256)"}};
        List<String> selectorHints = new ArrayList<>();
        for (String[] s : selectors) if (hex.contains(s[0])) selectorHints.add(s[1]);
        out.put("selectorHints", new org.json.JSONArray(selectorHints));
        if (profile != null) out.put("verifiedSource", VerifiedSourceInspector.inspect(profile, address));
        else out.put("verifiedSource", "not queried (network profile not supplied)");
        out.put("notes", new org.json.JSONArray(notes));
        out.put("assessment", hasCode ? (hasImpl || hasAdmin || hasBeacon ? "MANUAL REVIEW REQUIRED" : "PARTIAL SCREEN ONLY") : "NO BYTECODE / CHECK ADDRESS");
        out.put("scope", "Heuristic bytecode and read-call inspection. No decompilation, full role graph, formal verification or exploit proof.");
        return out;
    }
    private static String safeStorage(RpcClient rpc, String a, String slot) { try { return rpc.storage(a, slot); } catch (Exception e) { return "0x"; } }
    private static String readUint(RpcClient rpc, String address, String selector) {
        try { String value = rpc.ethCall(address, selector); if (value == null || value.length() < 66) return "unknown";
            return new java.math.BigInteger(value.substring(value.length()-64),16).toString();
        } catch (Exception e) { return "unavailable"; }
    }
    private static String readString(RpcClient rpc, String address, String selector) {
        try {
            String value = rpc.ethCall(address, selector); if (value == null || value.length() < 66) return "unknown";
            String hex = value.startsWith("0x") ? value.substring(2) : value;
            if (hex.length() == 64) return stripNul(new String(hexBytes(hex), java.nio.charset.StandardCharsets.UTF_8).trim());
            int offset = new java.math.BigInteger(hex.substring(0,64),16).intValueExact()*2;
            int lenPos = offset; int len = new java.math.BigInteger(hex.substring(lenPos,lenPos+64),16).intValueExact();
            int dataPos = lenPos+64; return stripNul(new String(hexBytes(hex.substring(dataPos,Math.min(hex.length(),dataPos+len*2))), java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception e) { return "unavailable"; }
    }
    private static String stripNul(String value) { int nul = value.indexOf((char)0); return nul >= 0 ? value.substring(0,nul) : value; }
    private static byte[] hexBytes(String hex) {
        int length = hex.length(); byte[] out = new byte[length/2];
        for (int i=0;i<out.length;i++) out[i]=(byte)Integer.parseInt(hex.substring(i*2,i*2+2),16);
        return out;
    }
    private static boolean nonZero(String value) { if (value == null || value.length() < 3) return false; return !value.substring(2).matches("0+"); }
}
