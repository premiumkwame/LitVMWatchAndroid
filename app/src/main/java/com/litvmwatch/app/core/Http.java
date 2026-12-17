package com.litvmwatch.app.core;

import org.json.JSONObject;
import org.json.JSONArray;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public final class Http {
    private Http() {}
    public static String get(String url) throws Exception { return request("GET", url, null, null); }
    public static String postJson(String url, JSONObject body) throws Exception {
        return request("POST", url, body.toString(), "application/json");
    }
    public static String postJsonArray(String url, JSONArray body) throws Exception {
        return request("POST", url, body.toString(), "application/json");
    }
    private static String request(String method, String target, String body, String contentType) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(target).openConnection();
        c.setRequestMethod(method); c.setConnectTimeout(12000); c.setReadTimeout(16000);
        c.setRequestProperty("User-Agent", "LitVM-Watch-Android/2.3.0");
        c.setRequestProperty("Accept", "application/json,text/plain,*/*");
        if (body != null) {
            c.setDoOutput(true); c.setRequestProperty("Content-Type", contentType);
            try (OutputStream out = c.getOutputStream()) { out.write(body.getBytes(StandardCharsets.UTF_8)); }
        }
        int code = c.getResponseCode();
        InputStream in = (code >= 200 && code < 300) ? c.getInputStream() : c.getErrorStream();
        StringBuilder sb = new StringBuilder();
        if (in != null) try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line; while ((line = r.readLine()) != null) sb.append(line).append('\n');
        }
        c.disconnect();
        if (code < 200 || code >= 300) throw new IllegalStateException("HTTP " + code + " from " + target + ": " + sb);
        return sb.toString();
    }
}
