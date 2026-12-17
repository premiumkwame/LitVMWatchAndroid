package com.litvmwatch.app.core;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Configurable RSS/Atom reader. No scraping or authentication bypass. */
public final class FeedScanner {
    public static List<JSONObject> scan(List<String> urls, List<String> keywords) {
        List<JSONObject> hits = new ArrayList<>();
        for (String url : urls) try {
            String xml = Http.get(url);
            Matcher entries = Pattern.compile("(?is)<(item|entry)\\b.*?</\\1>").matcher(xml);
            while (entries.find()) {
                String entry = entries.group();
                String title = field(entry, "title"); String link = field(entry, "link");
                String summary = field(entry, "description"); if (summary.isEmpty()) summary = field(entry, "summary");
                String searchable = (title + " " + summary).toLowerCase(Locale.ROOT);
                JSONArray matched = new JSONArray(); for (String k : keywords) if (searchable.contains(k.toLowerCase(Locale.ROOT))) matched.put(k);
                if (matched.length() > 0) { JSONObject hit = new JSONObject(); hit.put("title", title); hit.put("link", link); hit.put("summary", summary); hit.put("keywords", matched); hit.put("feed", url); hits.add(hit); }
            }
        } catch (Exception ignored) {}
        return hits;
    }
    private static String field(String entry, String tag) {
        Matcher m = Pattern.compile("(?is)<" + tag + "(?:\\s+[^>]*)?>(.*?)</" + tag + ">").matcher(entry);
        if (m.find()) return clean(m.group(1));
        if ("link".equals(tag)) {
            m = Pattern.compile("(?is)<link[^>]*href=[\\\"']([^\\\"']+)").matcher(entry);
            if (m.find()) return clean(m.group(1));
        }
        return "";
    }
    private static String clean(String text) {
        return text.replaceAll("(?is)<[^>]+>", " ").replace("&amp;", "&").replace("&lt;", "<")
            .replace("&gt;", ">").replace("&quot;", "\\\"").replace("&#39;", "'").trim();
    }
}
