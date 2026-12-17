package com.litvmwatch.app.ui;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import com.litvmwatch.app.core.BuySellSimulator;
import com.litvmwatch.app.core.ContractInspector;
import com.litvmwatch.app.core.HolderAnalyzer;
import com.litvmwatch.app.core.LiquidityInspector;
import com.litvmwatch.app.core.MainnetDiscovery;
import com.litvmwatch.app.core.MonitorEngine;
import com.litvmwatch.app.core.NarrativeSearchEngine;
import com.litvmwatch.app.core.NetworkProfile;
import com.litvmwatch.app.core.RpcClient;
import com.litvmwatch.app.core.TraderPreset;
import com.litvmwatch.app.worker.WatchWorker;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.concurrent.TimeUnit;

/** Native, read-only LitVM market intelligence interface. */
public class MainActivity extends Activity {
    private static final int BG = Color.rgb(11, 16, 14);
    private static final int SURFACE = Color.rgb(18, 26, 22);
    private static final int SURFACE_2 = Color.rgb(23, 33, 28);
    private static final int STROKE = Color.rgb(39, 53, 45);
    private static final int ACCENT = Color.rgb(190, 222, 164);
    private static final int TEXT = Color.rgb(237, 243, 237);
    private static final int MUTED = Color.rgb(151, 166, 156);
    private static final int SOFT = Color.rgb(190, 204, 194);
    private static final int AMBER = Color.rgb(220, 181, 119);
    private static final int RED = Color.rgb(219, 133, 128);
    private static final int BLUE = Color.rgb(145, 178, 199);

    private LinearLayout root, header, navBar;
    private FrameLayout screenHost;
    private TextView networkChip;
    private String activeTab = "overview";
    private JSONObject lastResult = new JSONObject();
    private boolean scanning = false;
    private boolean narrativeSearching = false;
    private String narrativeQuery = "";
    private JSONObject narrativeSearchResult = new JSONObject();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        WindowInsetsControllerCompat insetsController = new WindowInsetsControllerCompat(getWindow(), getWindow().getDecorView());
        insetsController.setAppearanceLightStatusBars(false);
        insetsController.setAppearanceLightNavigationBars(false);
        requestNotificationPermission();
        scheduleMonitoring();
        loadLastResult();
        buildShell();
        renderScreen("overview");
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 44);
        }
    }

    private void scheduleMonitoring() {
        Constraints constraints = new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(WatchWorker.class, 15, TimeUnit.MINUTES)
            .setConstraints(constraints).build();
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("litvm-watch-scan", ExistingPeriodicWorkPolicy.UPDATE, request);
    }

    private void buildShell() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(20), dp(15), dp(20), dp(14));
        root.addView(header, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout top = row(Gravity.CENTER_VERTICAL);
        TextView mark = text("L", 16, BG, true);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(round(ACCENT, 11, ACCENT, 0));
        top.addView(mark, new LinearLayout.LayoutParams(dp(34), dp(34)));
        LinearLayout brand = column();
        brand.setPadding(dp(10), 0, 0, 0);
        brand.addView(text("LITVM WATCH", 13, TEXT, true));
        brand.addView(text("MARKET INTELLIGENCE", 9, MUTED, true));
        top.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        networkChip = text("LITEFORGE  ·  4441", 10, ACCENT, true);
        networkChip.setGravity(Gravity.CENTER);
        networkChip.setPadding(dp(10), dp(8), dp(10), dp(8));
        networkChip.setBackground(round(Color.rgb(27, 42, 33), 30, STROKE, 1));
        top.addView(networkChip);
        header.addView(top);
        header.addView(space(14));
        View divider = new View(this);
        divider.setBackgroundColor(STROKE);
        header.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));

        screenHost = new FrameLayout(this);
        root.addView(screenHost, new LinearLayout.LayoutParams(-1, 0, 1));

        navBar = new LinearLayout(this);
        navBar.setOrientation(LinearLayout.HORIZONTAL);
        navBar.setPadding(dp(8), dp(8), dp(8), dp(9));
        navBar.setBackgroundColor(Color.rgb(13, 19, 16));
        View navDivider = new View(this);
        navDivider.setBackgroundColor(STROKE);
        root.addView(navDivider, new LinearLayout.LayoutParams(-1, dp(1)));
        root.addView(navBar, new LinearLayout.LayoutParams(-1, dp(68)));
        setContentView(root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            androidx.core.graphics.Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(0, bars.top, 0, bars.bottom);
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(root);
        refreshNetworkChip();
        buildNav();
    }

    private void refreshNetworkChip() {
        android.content.SharedPreferences p = getSharedPreferences("watch", MODE_PRIVATE);
        String name = lastResult.optString("network", p.getString("active_network_name", "LITEFORGE"));
        long id = lastResult.optLong("chainId", p.getLong("active_chain_id", 4441L));
        networkChip.setText(name.toUpperCase() + "  ·  " + id);
    }

    private void buildNav() {
        navBar.removeAllViews();
        addNav("overview", "◫", "Overview");
        addNav("discover", "⌕", "Discover");
        addNav("presets", "≡", "Presets");
        addNav("settings", "⚙", "Settings");
    }

    private void addNav(String id, String glyph, String title) {
        LinearLayout item = column();
        item.setGravity(Gravity.CENTER);
        boolean selected = activeTab.equals(id);
        TextView icon = text(glyph, 18, selected ? ACCENT : MUTED, true);
        icon.setGravity(Gravity.CENTER);
        TextView label = text(title, 10, selected ? TEXT : MUTED, selected);
        label.setGravity(Gravity.CENTER);
        item.addView(icon);
        item.addView(label);
        item.setPadding(0, dp(2), 0, 0);
        navBar.addView(item, new LinearLayout.LayoutParams(0, -1, 1));
        item.setOnClickListener(v -> renderScreen(id));
    }

    private void renderScreen(String tab) {
        activeTab = tab;
        buildNav();
        screenHost.removeAllViews();
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        LinearLayout body = column();
        body.setPadding(dp(20), dp(19), dp(20), dp(30));
        scroll.addView(body);
        screenHost.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        if ("overview".equals(tab)) buildOverview(body);
        else if ("discover".equals(tab)) buildDiscover(body);
        else if ("presets".equals(tab)) buildPresets(body);
        else buildSettings(body);
    }

    private void buildOverview(LinearLayout body) {
        body.addView(kicker("LITVM ECOSYSTEM · LIVE MONITORING"));
        body.addView(space(8));
        body.addView(text("Find the signal.\nVerify the evidence.", 28, TEXT, true));
        body.addView(space(8));
        body.addView(text("Launchpad discovery, market filters and on-chain risk research in one read-only workspace.", 13, MUTED, false));
        body.addView(space(18));

        LinearLayout stats = row();
        stats.addView(metricCard("NEW ITEMS", String.valueOf(lastResult.optInt("newTokens", 0)), "Last scan", ACCENT), weightParams(1, 0));
        stats.addView(spaceW(8));
        stats.addView(metricCard("PRESET MATCHES", String.valueOf(lastResult.optInt("matchedTokens", 0)), activePresetName(), BLUE), weightParams(1, 0));
        stats.addView(spaceW(8));
        stats.addView(metricCard("DEX PAIRS", String.valueOf(lastResult.optInt("dexPairCount", 0)), "Indexed pairs", AMBER), weightParams(1, 0));
        body.addView(stats);

        body.addView(space(17));
        LinearLayout actionRow = row(Gravity.CENTER_VERTICAL);
        TextView scan = primaryButton(scanning ? "SCANNING…" : "Run scan");
        scan.setEnabled(!scanning);
        actionRow.addView(scan, new LinearLayout.LayoutParams(0, dp(48), 1));
        TextView inspect = secondaryButton("Check token");
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(118), dp(48)); ip.leftMargin = dp(9);
        actionRow.addView(inspect, ip);
        body.addView(actionRow);
        scan.setOnClickListener(v -> runScan());
        inspect.setOnClickListener(v -> inspectTokenDialog());

        body.addView(space(22));
        body.addView(sectionTitle("Monitor status", "Latest scan and source health"));
        LinearLayout statusCard = card();
        String network = lastResult.optString("network", "LitVM LiteForge Testnet");
        long chain = lastResult.optLong("chainId", 4441);
        statusCard.addView(labelRow("ACTIVE PROFILE", network + " · " + chain, ACCENT));
        statusCard.addView(inCardDivider());
        statusCard.addView(labelRow("LAST SCAN", getLastScanText(), SOFT));
        statusCard.addView(inCardDivider());
        statusCard.addView(labelRow("LITVMSWAP", lastResult.optInt("litvmswapIndexedTokens", 0) + " indexed tokens", ACCENT));
        statusCard.addView(inCardDivider());
        statusCard.addView(labelRow("NOTUS · BASE", lastResult.optString("notusBaseStatus", "Notus Base catalogue not checked"),
            lastResult.optString("notusBaseStatus", "").startsWith("CONNECTED") ? ACCENT : AMBER));
        statusCard.addView(inCardDivider());
        statusCard.addView(labelRow("DEX SCREENER", dexStatusShort(), lastResult.optInt("dexPairCount", 0) > 0 ? ACCENT : AMBER));
        statusCard.addView(space(9));
        statusCard.addView(text("DEX Screener data is optional enrichment. LitVMSwap curve-stage launches remain discoverable even before a DEX pair is indexed.", 11, MUTED, false));
        body.addView(statusCard);

        body.addView(space(21));
        body.addView(sectionTitle("Priority sources", "First-party launch feeds and chain data"));
        body.addView(sourceRow("LitVMSwap Launchpad", "ACTIVE · official token catalogue", "New indexed contracts, launch metadata and curve-stage discovery.", ACCENT));
        body.addView(space(8));
        body.addView(sourceRow("Notus · Base v12", "ACTIVE · 15m catalogue sync", "New creation-order entries trigger discovery alerts. Base 8453 results are shown as pre-migration, never as live LitVM contracts.", BLUE));
        body.addView(space(8));
        body.addView(sourceRow("Notus · LiteForge", "LIMITED · testnet rehearsal", "Uses events from the last background scan; factory and ABI remain provisional and testnet-only.", AMBER));
        body.addView(space(8));
        body.addView(sourceRow("Buckyr · OnmiFun · LitPump · 0xPump", "CONNECTOR DATA REQUIRED", "No unverified factories or APIs are guessed. Add after official deployment details are validated.", MUTED));

        body.addView(space(21));
        body.addView(sectionTitle("Network migration", "Automatic mainnet readiness check"));
        LinearLayout migration = card();
        migration.addView(rowWithGlyph("↗", "Mainnet configuration gate", "Checks LitVM's official network document and verifies the published chain ID against the RPC before switching.", BLUE));
        migration.addView(space(8));
        migration.addView(text(lastResult.optString("mainnetStatus", "Official mainnet RPC and chain ID have not been published."), 11, AMBER, false));
        body.addView(migration);

        body.addView(space(21));
        body.addView(sectionTitle("Research tools", "Evidence first · execution disabled"));
        LinearLayout tools = row();
        TextView sell = secondaryButton("Sell simulation");
        tools.addView(sell, new LinearLayout.LayoutParams(0, dp(44), 1));
        TextView sources = secondaryButton("Source settings");
        LinearLayout.LayoutParams ss = new LinearLayout.LayoutParams(0, dp(44), 1); ss.leftMargin = dp(8);
        tools.addView(sources, ss);
        body.addView(tools);
        sell.setOnClickListener(v -> simulateSellDialog());
        sources.setOnClickListener(v -> showSources());
        body.addView(space(18));
        body.addView(disclaimer());
    }

    private void buildDiscover(LinearLayout body) {
        body.addView(kicker("NARRATIVE SEARCH · CROSS-SOURCE"));
        body.addView(space(7));
        body.addView(text("Search the meta", 26, TEXT, true));
        body.addView(space(5));
        body.addView(text("Search launchpad catalogues and DEX-indexed pairs together. Candidates are ranked against your active market preset, with every unknown field shown.", 12, MUTED, false));
        body.addView(space(14));

        LinearLayout searchCard = card();
        searchCard.addView(fieldLabel("NARRATIVE, MASCOT, TICKER OR KEYWORD"));
        EditText query = editField("e.g. digital silver, cat, Lester, Chikun", narrativeQuery, 1);
        query.setSingleLine(true);
        query.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        searchCard.addView(query);
        searchCard.addView(space(4));
        LinearLayout active = row(Gravity.CENTER_VERTICAL);
        active.addView(text("SCREENING WITH", 9, MUTED, true), new LinearLayout.LayoutParams(0, -2, 1));
        active.addView(statePill(activePresetName(), ACCENT));
        searchCard.addView(active);
        searchCard.addView(space(10));
        TextView search = primaryButton(narrativeSearching ? "SEARCHING SOURCES…" : "Search all sources");
        search.setEnabled(!narrativeSearching);
        searchCard.addView(search, new LinearLayout.LayoutParams(-1, dp(46)));
        search.setOnClickListener(v -> runNarrativeSearch(query.getText().toString()));
        body.addView(searchCard);
        body.addView(space(14));

        if (narrativeSearching) {
            LinearLayout progress = card();
            progress.addView(text("Searching LitVMSwap, Notus and DEX Screener", 13, TEXT, true));
            progress.addView(space(4));
            progress.addView(text("The Notus source is checked on Base as a pre-migration feed. DEX results retain the actual chain they came from.", 10, MUTED, false));
            body.addView(progress);
            body.addView(space(12));
        }

        JSONArray searchRows = narrativeSearchResult.optJSONArray("results");
        if (searchRows != null) {
            body.addView(sectionTitle("Search results", narrativeSearchResult.optInt("totalCandidates", 0) + " candidates · "
                + narrativeSearchResult.optInt("strictPresetMatches", 0) + " strict matches on " + narrativeSearchResult.optString("activePreset", activePresetName())));
            if (searchRows.length() == 0) {
                LinearLayout empty = card();
                empty.addView(text("No matching token identities found", 14, TEXT, true));
                empty.addView(space(5));
                empty.addView(text("Try a mascot name, ticker, synonym or a broader narrative. Unindexed launchpads cannot return results until their official feeds are connected.", 11, MUTED, false));
                body.addView(empty);
            } else {
                for (int i = 0; i < searchRows.length() && i < 40; i++) {
                    JSONObject item = searchRows.optJSONObject(i); if (item == null) continue;
                    LinearLayout resultWrap = column();
                    LinearLayout rankRow = row(Gravity.CENTER_VERTICAL);
                    rankRow.addView(text(String.format(java.util.Locale.US, "%02d", i + 1), 10, ACCENT, true));
                    rankRow.addView(spaceW(8));
                    rankRow.addView(text(compactSourceName(item.optString("source", "SOURCE")), 9, MUTED, true));
                    rankRow.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
                    JSONObject screen = item.optJSONObject("screen");
                    boolean matched = screen != null && screen.optBoolean("matched", false);
                    rankRow.addView(statePill(matched ? "PRESET MATCH" : (screen == null ? "UNKNOWN" : screen.optString("status", "PARTIAL")), matched ? ACCENT : AMBER));
                    resultWrap.addView(rankRow);
                    resultWrap.addView(space(6));
                    resultWrap.addView(discoveryCard(item));
                    body.addView(resultWrap);
                    body.addView(space(9));
                }
            }

            JSONArray sourceRows = narrativeSearchResult.optJSONArray("sources");
            if (sourceRows != null) {
                body.addView(space(7));
                body.addView(sectionTitle("Source coverage", "Live connectors are separated from feeds awaiting verified integration"));
                LinearLayout sourceCard = card();
                for (int i = 0; i < sourceRows.length(); i++) {
                    JSONObject source = sourceRows.optJSONObject(i); if (source == null) continue;
                    sourceCard.addView(labelRow(source.optString("name", "Source"), source.optString("status", "UNKNOWN"),
                        source.optString("status", "").startsWith("CONNECTED") ? ACCENT : AMBER));
                    if (source.optInt("matches", 0) > 0)
                        sourceCard.addView(text(source.optInt("matches") + " candidate(s) returned", 9, MUTED, false));
                    if (i < sourceRows.length() - 1) sourceCard.addView(inCardDivider());
                }
                body.addView(sourceCard);
            }
            body.addView(space(8));
            body.addView(text(narrativeSearchResult.optString("limitations", "Search coverage depends on the public endpoints and indexes available for each source."), 10, MUTED, false));
        }

        body.addView(space(18));
        body.addView(sectionTitle("Monitored catalogue", "Launchpad entries stay visible before they have a public DEX pair"));
        JSONArray items = lastResult.optJSONArray("discoveryItems");
        if (items == null || items.length() == 0) {
            LinearLayout empty = card();
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(22), dp(24), dp(22), dp(24));
            empty.addView(text("No background scan yet", 15, TEXT, true));
            empty.addView(space(6));
            empty.addView(text("Run a monitor scan to load LitVMSwap, Notus Base catalogue entries and Notus LiteForge rehearsal events.", 11, MUTED, false));
            body.addView(empty);
        } else {
            int shown = 0;
            for (int i = 0; i < items.length() && shown < 25; i++) {
                JSONObject item = items.optJSONObject(i); if (item == null) continue;
                body.addView(discoveryCard(item));
                body.addView(space(9));
                shown++;
            }
        }
        body.addView(space(10));
        body.addView(text("DEX Screener chain slug: " + lastResult.optString("dexChainSlug", getDexChainSlug()), 10, MUTED, false));
        body.addView(text(lastResult.optString("dexScreeningStatus", "Run a scan to check the index."), 11, MUTED, false));
        body.addView(space(14));
        TextView scan = secondaryButton("Refresh monitored catalogue");
        body.addView(scan, new LinearLayout.LayoutParams(-1, dp(44)));
        scan.setOnClickListener(v -> runScan());
    }

    private void runNarrativeSearch(String query) {
        String trimmed = query == null ? "" : query.trim();
        if (trimmed.length() < 2) {
            new android.app.AlertDialog.Builder(this).setTitle("Enter a narrative")
                .setMessage("Enter at least two characters, for example: digital silver, cat, Lester or Chikun.")
                .setPositiveButton("OK", null).show();
            return;
        }
        narrativeQuery = trimmed;
        narrativeSearching = true;
        narrativeSearchResult = new JSONObject();
        renderScreen("discover");
        new Thread(() -> {
            try {
                JSONObject result = new NarrativeSearchEngine(this).search(trimmed);
                runOnUiThread(() -> {
                    narrativeSearchResult = result;
                    narrativeSearching = false;
                    renderScreen("discover");
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    narrativeSearching = false;
                    renderScreen("discover");
                    new android.app.AlertDialog.Builder(this).setTitle("Narrative search unavailable")
                        .setMessage(e.getMessage() == null ? "The selected sources could not be reached." : e.getMessage())
                        .setPositiveButton("OK", null).show();
                });
            }
        }).start();
    }

    private View discoveryCard(JSONObject item) {
        LinearLayout c = card();
        JSONObject pair = item.optJSONObject("dexPair");
        JSONObject screen = item.optJSONObject("screen");
        JSONObject base = pair == null ? null : pair.optJSONObject("baseToken");
        JSONObject quoteToken = pair == null ? null : pair.optJSONObject("quoteToken");
        JSONObject matchedToken = pair == null ? null : ("quote".equals(pair.optString("matchedTokenSide", "base")) ? quoteToken : base);
        String name = item.optString("name", item.optString("symbol", "Unknown token"));
        String symbol = item.optString("symbol", "");
        if (matchedToken != null && "DEX Screener profile".equals(item.optString("source", ""))) {
            name = matchedToken.optString("name", name);
            symbol = matchedToken.optString("symbol", symbol);
        }
        if (name.trim().isEmpty()) name = "Unknown token";
        if (symbol.trim().isEmpty() && base != null) symbol = base.optString("symbol", "");
        LinearLayout top = row(Gravity.CENTER_VERTICAL);
        LinearLayout identity = column();
        identity.addView(text(name, 15, TEXT, true));
        identity.addView(text(symbol.isEmpty() ? shortAddress(item.optString("address", "")) : "$" + symbol, 11, MUTED, false));
        top.addView(identity, new LinearLayout.LayoutParams(0, -2, 1));
        String stage = item.optString("stage", "INDEXED");
        top.addView(statePill(screen == null ? stage : screen.optString("status", stage), screen != null && screen.optBoolean("matched", false) ? ACCENT : (pair == null ? AMBER : BLUE)));
        c.addView(top);
        c.addView(space(11));
        c.addView(text("CONTRACT  " + shortAddress(item.optString("tokenAddress", item.optString("address", "—"))), 10, MUTED, false));
        String networkLabel = item.optString("networkLabel", item.optString("chainId", ""));
        if (!networkLabel.isEmpty()) {
            c.addView(space(4));
            c.addView(text("NETWORK  " + networkLabel, 9, MUTED, true));
        }
        JSONObject riskReport = item.optJSONObject("riskReport");
        if (riskReport != null) {
            c.addView(space(5));
            c.addView(labelRow("FIRST-PASS RISK REVIEW", riskReport.optString("status", "PARTIAL"), AMBER));
            JSONObject holders = riskReport.optJSONObject("holders");
            JSONObject contract = riskReport.optJSONObject("contract");
            String contractStatus = contract == null ? "contract check unknown" : contract.optString("assessment", "partial");
            String holderStatus = holders == null ? "holder data unavailable" : holders.optString("status", "unknown");
            c.addView(text(contractStatus + "  ·  holders " + holderStatus,
                9, MUTED, false));
        }
        String matchedTerms = item.optString("narrativeMatch", "");
        if (!matchedTerms.isEmpty()) {
            c.addView(space(4));
            c.addView(text("NARRATIVE MATCH  " + matchedTerms, 9, ACCENT, false));
        }
        c.addView(space(10));
        if (pair != null) {
            LinearLayout metrics = row();
            metrics.addView(metricMini("MCAP / FDV", money(pair.optDouble("marketCap", pair.optDouble("fdv", 0)))), new LinearLayout.LayoutParams(0, -2, 1));
            metrics.addView(metricMini("LIQUIDITY", money(nested(pair, "liquidity", "usd"))), new LinearLayout.LayoutParams(0, -2, 1));
            metrics.addView(metricMini("24H VOLUME", money(nested(pair, "volume", "h24"))), new LinearLayout.LayoutParams(0, -2, 1));
            c.addView(metrics);
            c.addView(space(9));
            int score = screen == null ? 0 : screen.optInt("score", 0);
            int coverage = screen == null ? 0 : screen.optInt("dataCoverage", 0);
            c.addView(labelRow("ACTIVE PRESET SCORE", coverage + "% data coverage", coverage >= 90 ? ACCENT : AMBER));
            c.addView(scoreBar(score, coverage));
            c.addView(space(6));
            c.addView(labelRow("FILTER ALIGNMENT", item.optInt("presetMatchCount", 0) + " / 5 presets matched", item.optInt("presetMatchCount", 0) >= 3 ? ACCENT : MUTED));
            JSONObject presetScores = item.optJSONObject("presetScores");
            if (presetScores != null) {
                StringBuilder matchedNames = new StringBuilder();
                for (TraderPreset preset : TraderPreset.all()) {
                    JSONObject evaluation = presetScores.optJSONObject(preset.id);
                    if (evaluation != null && evaluation.optBoolean("matched", false)) {
                        if (matchedNames.length() > 0) matchedNames.append(" · ");
                        matchedNames.append(preset.name);
                    }
                }
                c.addView(space(5));
                c.addView(text(matchedNames.length() == 0 ? "MATCHED PRESETS  None · partial metrics remain visible" : "MATCHED PRESETS  " + matchedNames,
                    9, matchedNames.length() == 0 ? MUTED : ACCENT, false));
            }
        } else {
            c.addView(text("Awaiting a DEX Screener pair. This token may still be trading on its launchpad bonding curve.", 11, MUTED, false));
            String progress = firstPresent(item, "curveProgress", "bondingProgress", "progress");
            if (!progress.isEmpty()) c.addView(text("LAUNCHPAD PROGRESS  " + progress, 10, ACCENT, true));
        }
        c.addView(space(11));
        LinearLayout actions = row(Gravity.CENTER_VERTICAL);
        String sourceName = compactSourceName(item.optString("source", "Launchpad / DEX source"));
        TextView source = text(sourceName, 9, MUTED, true); source.setLetterSpacing(.04f);
        actions.addView(source, new LinearLayout.LayoutParams(0, -2, 1));
        long currentChain = narrativeSearchResult.optLong("activeChainId", lastResult.optLong("chainId", 4441L));
        boolean onActiveChain = item.optString("chainId", "").equals(String.valueOf(currentChain));
        TextView inspect = text(onActiveChain ? "Inspect contract  ↗" : "Open source  ↗", 11, ACCENT, true);
        actions.addView(inspect);
        c.addView(actions);
        inspect.setOnClickListener(v -> openDiscoveryItem(item));
        c.setOnClickListener(v -> openDiscoveryItem(item));
        return c;
    }

    private void buildPresets(LinearLayout body) {
        body.addView(kicker("SCREENING WORKSPACE"));
        body.addView(space(7));
        body.addView(text("Trader presets", 26, TEXT, true));
        body.addView(space(5));
        body.addView(text("Five editable starting profiles built from public screener fields. They rank candidates; they do not predict returns.", 12, MUTED, false));
        body.addView(space(15));

        String active = getActivePresetId();
        LinearLayout customCard = card();
        customCard.addView(labelRow("PERSONAL FILTER", "CUSTOM PROFILE", "custom".equals(active) ? ACCENT : MUTED));
        customCard.addView(space(6));
        customCard.addView(text("Build your own market-cap, liquidity, volume, age and activity thresholds.", 11, MUTED, false));
        customCard.addView(space(10));
        TextView customAction = secondaryButton("Create / edit custom filters");
        customCard.addView(customAction, new LinearLayout.LayoutParams(-1, dp(42)));
        customAction.setOnClickListener(v -> showCustomPresetDialog());
        customCard.setOnClickListener(v -> showCustomPresetDialog());
        body.addView(customCard);
        body.addView(space(9));

        TraderPreset[] presets = TraderPreset.all();
        for (TraderPreset preset : presets) {
            boolean isActive = preset.id.equals(active);
            LinearLayout c = card();
            if (isActive) c.setBackground(round(SURFACE_2, 17, ACCENT, 1));
            LinearLayout titleRow = row(Gravity.CENTER_VERTICAL);
            LinearLayout texts = column();
            texts.addView(text(preset.name, 15, TEXT, true));
            texts.addView(text(preset.intent, 11, MUTED, false));
            titleRow.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
            titleRow.addView(statePill(isActive ? "ACTIVE" : "SELECT", isActive ? ACCENT : MUTED));
            c.addView(titleRow);
            c.addView(space(13));
            c.addView(presetMetricGrid(preset));
            c.addView(space(11));
            TextView activate = text(isActive ? "Currently active" : "Activate this preset  →", 11, isActive ? ACCENT : SOFT, true);
            c.addView(activate);
            activate.setOnClickListener(v -> {
                getSharedPreferences("watch", MODE_PRIVATE).edit().putString("active_preset", preset.id).apply();
                renderScreen("presets");
            });
            c.setOnClickListener(v -> {
                getSharedPreferences("watch", MODE_PRIVATE).edit().putString("active_preset", preset.id).apply();
                renderScreen("presets");
            });
            body.addView(c);
            body.addView(space(9));
        }

        LinearLayout note = card();
        note.addView(text("How to read these filters", 14, TEXT, true));
        note.addView(space(7));
        note.addView(text("Liquidity is a first-pass tradability floor. Market-cap bands keep the scan focused on the stage you want. Volume should be compared with pool depth; unusually high turnover can be bot activity. Buy/sell imbalance and pair age add context, not certainty.", 11, MUTED, false));
        body.addView(note);
        body.addView(space(12));
        TextView research = secondaryButton("Research basis & field definitions");
        body.addView(research, new LinearLayout.LayoutParams(-1, dp(44)));
        research.setOnClickListener(v -> showPresetResearch());
    }

    private View presetMetricGrid(TraderPreset p) {
        LinearLayout wrap = column();
        LinearLayout r1 = row();
        r1.addView(metricMini("MARKET CAP", "$" + TraderPreset.compact(p.minMcap) + "–$" + TraderPreset.compact(p.maxMcap)), new LinearLayout.LayoutParams(0, -2, 1));
        r1.addView(metricMini("MIN LIQUIDITY", "$" + TraderPreset.compact(p.minLiquidity)), new LinearLayout.LayoutParams(0, -2, 1));
        wrap.addView(r1);
        wrap.addView(space(9));
        LinearLayout r2 = row();
        r2.addView(metricMini("24H VOLUME", "$" + TraderPreset.compact(p.minVolume24h)), new LinearLayout.LayoutParams(0, -2, 1));
        r2.addView(metricMini("24H TRANSACTIONS", TraderPreset.compact(p.minTransactions24h)), new LinearLayout.LayoutParams(0, -2, 1));
        wrap.addView(r2);
        wrap.addView(space(9));
        LinearLayout r3 = row();
        r3.addView(metricMini("POOL AGE", p.minAgeHours + "–" + TraderPreset.compact(p.maxAgeHours) + "h"), new LinearLayout.LayoutParams(0, -2, 1));
        r3.addView(metricMini("BUY SHARE", Math.round(p.minBuyShare * 100) + "% minimum"), new LinearLayout.LayoutParams(0, -2, 1));
        wrap.addView(r3);
        wrap.addView(space(9));
        LinearLayout r4 = row();
        r4.addView(metricMini("VOLUME / LIQUIDITY", String.format(java.util.Locale.US, "%.1f×–%.1f×", p.minVolumeLiquidity, p.maxVolumeLiquidity)), new LinearLayout.LayoutParams(0, -2, 1));
        r4.addView(metricMini("1H MOMENTUM", p.requirePositiveH1 ? "Positive required" : "Not required"), new LinearLayout.LayoutParams(0, -2, 1));
        wrap.addView(r4);
        return wrap;
    }

    private void buildSettings(LinearLayout body) {
        body.addView(kicker("APP CONFIGURATION"));
        body.addView(space(7));
        body.addView(text("Settings", 26, TEXT, true));
        body.addView(space(5));
        body.addView(text("Network identity, monitoring sources and research tools.", 12, MUTED, false));
        body.addView(space(16));

        LinearLayout network = card();
        network.addView(text("Network profile", 15, TEXT, true));
        network.addView(space(7));
        network.addView(labelRow("ACTIVE NETWORK", lastResult.optString("network", "LitVM LiteForge Testnet"), ACCENT));
        network.addView(inCardDivider());
        network.addView(labelRow("CHAIN ID", String.valueOf(lastResult.optLong("chainId", 4441)), SOFT));
        network.addView(inCardDivider());
        network.addView(labelRow("MAINNET", lastResult.optBoolean("mainnetAvailable", false) ? "VERIFIED · ACTIVE" : "WAITING FOR OFFICIAL PARAMETERS", AMBER));
        network.addView(space(9));
        network.addView(text("The monitor checks LitVM's official configuration and validates eth_chainId before switching. Testnet and mainnet scan identities remain separate.", 11, MUTED, false));
        body.addView(network);

        body.addView(space(12));
        LinearLayout data = card();
        data.addView(text("Discovery sources", 15, TEXT, true));
        data.addView(space(9));
        data.addView(labelRow("LITVMSWAP", "Official catalogue adapter", ACCENT));
        data.addView(inCardDivider());
        data.addView(labelRow("DEX SCREENER", "Pair-metric enrichment", BLUE));
        data.addView(inCardDivider());
        data.addView(labelRow("NOTUS", "Testnet rehearsal connector · provisional", AMBER));
        data.addView(space(10));
        TextView editSources = secondaryButton("Configure feeds and chain slug");
        data.addView(editSources, new LinearLayout.LayoutParams(-1, dp(43)));
        editSources.setOnClickListener(v -> showSources());
        body.addView(data);

        body.addView(space(12));
        LinearLayout tools = card();
        tools.addView(text("Manual research", 15, TEXT, true));
        tools.addView(space(8));
        TextView check = secondaryButton("Inspect a contract");
        tools.addView(check, new LinearLayout.LayoutParams(-1, dp(43)));
        TextView simulate = secondaryButton("Run read-only sell simulation");
        LinearLayout.LayoutParams sm = new LinearLayout.LayoutParams(-1, dp(43)); sm.topMargin = dp(8);
        tools.addView(simulate, sm);
        check.setOnClickListener(v -> inspectTokenDialog());
        simulate.setOnClickListener(v -> simulateSellDialog());
        body.addView(tools);

        body.addView(space(12));
        LinearLayout privacy = card();
        privacy.addView(text("Read-only by design", 14, TEXT, true));
        privacy.addView(space(7));
        privacy.addView(text("No wallet connection, seed phrase, private key, transaction signature or automatic trading. All monitoring calls are public read-only HTTP/RPC requests.", 11, MUTED, false));
        body.addView(privacy);
        body.addView(space(12));
        TextView limitations = secondaryButton("Coverage and limitations");
        body.addView(limitations, new LinearLayout.LayoutParams(-1, dp(43)));
        limitations.setOnClickListener(v -> showLimitations());
    }

    private void runScan() {
        if (scanning) return;
        scanning = true;
        renderScreen(activeTab);
        new Thread(() -> {
            try {
                JSONObject result = new MonitorEngine(this).run(null);
                getSharedPreferences("watch", MODE_PRIVATE).edit()
                    .putString("active_network_name", result.optString("network", "LitVM LiteForge"))
                    .putLong("active_chain_id", result.optLong("chainId", 4441)).apply();
                lastResult = result;
                runOnUiThread(() -> {
                    scanning = false;
                    refreshNetworkChip();
                    renderScreen(activeTab);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    scanning = false;
                    renderScreen(activeTab);
                    new android.app.AlertDialog.Builder(this).setTitle("Scan could not complete")
                        .setMessage(e.getMessage() == null ? "Network or data source unavailable." : e.getMessage())
                        .setPositiveButton("OK", null).show();
                });
            }
        }).start();
    }

    private void loadLastResult() {
        String raw = getSharedPreferences("watch", MODE_PRIVATE).getString("last_scan_result", "");
        if (!raw.isEmpty()) try { lastResult = new JSONObject(raw); } catch (Exception ignored) {}
    }

    private void showSources() {
        android.content.SharedPreferences p = getSharedPreferences("watch", MODE_PRIVATE);
        LinearLayout form = column(); form.setPadding(dp(18), dp(8), dp(18), dp(4));
        EditText feeds = editField("RSS / Atom feed URLs, one per line", p.getString("rss_feeds", ""), 4);
        EditText keywords = editField("Narrative keywords, comma separated", p.getString("keywords", "lester,chikun,lynx,cat,midas,silver,denario,litecoin,ltc,notus"), 2);
        EditText dexSlug = editField("DEX Screener chain slug (for indexed pairs)", p.getString("dex_chain_slug", "litvm"), 1);
        EditText factories = editField("Verified factory rows: name|chainId|factory|topic0|tokenTopicIndex|creatorTopicIndex",
            p.getString("factory_registry", "Notus LiteForge v11 rehearsal|4441|0x39D104b3258B6A18c5d5d967CDA182Ded20Bef7F|0x696a0dd390656bd9ae82a83ea895be35c1d69569551c3f49b7cc72bd8e39995e|1|2"), 4);
        form.addView(fieldLabel("SOCIAL / COMMUNITY FEEDS")); form.addView(feeds);
        form.addView(fieldLabel("NARRATIVE MONITORING")); form.addView(keywords);
        form.addView(fieldLabel("DEX DATA SOURCE")); form.addView(dexSlug);
        form.addView(fieldLabel("VERIFIED FACTORY REGISTRY")); form.addView(factories);
        new android.app.AlertDialog.Builder(this).setTitle("Sources & connectors").setView(form)
            .setPositiveButton("Save settings", (d, w) -> p.edit()
                .putString("rss_feeds", feeds.getText().toString().trim())
                .putString("keywords", keywords.getText().toString().trim())
                .putString("dex_chain_slug", dexSlug.getText().toString().trim())
                .putString("factory_registry", factories.getText().toString().trim()).apply())
            .setNeutralButton("Connector status", (d, w) -> new android.app.AlertDialog.Builder(this)
                .setTitle("Connector coverage")
                .setMessage("LitVMSwap: official public token catalogue and launchpad discovery are active. Direct factory-log monitoring is not wired because a verified factory address / event ABI was not published in the reviewed partner docs.\n\nNotus Base v12: public creation-order catalogue on chain 8453 is active as a separate pre-migration source. Up to five new launches per scan receive a bounded first-pass contract / holder review. LP custody is not proven.\n\nNotus LiteForge v11: rehearsal testnet factory row is provisional and must be revalidated against deployed bytecode and live events.\n\nDEX Screener: narrative pair search and known-address pair enrichment. LitVM must be indexed under the configured chain slug. Search results are not a complete all-pairs stream.\n\nOnmiFun, LitPump, 0xPump and Buckyr: only add factory addresses and event ABIs from official sources, then independently confirm deployed bytecode and live events.\n\nRSS / Atom feeds: keyword matching enabled for configured URLs. Authenticated X / Telegram APIs are not connected.\n\nNever paste a wallet seed phrase or private key.")
                .setPositiveButton("Close", null).show())
            .setNegativeButton("Cancel", null).show();
    }

    private void inspectTokenDialog() {
        EditText address = editField("Token contract 0x…", "", 1);
        new android.app.AlertDialog.Builder(this).setTitle("Inspect contract")
            .setMessage("Read-only checks against the active verified LitVM network.")
            .setView(address).setPositiveButton("Inspect", (d, w) -> inspectAddress(address.getText().toString().trim()))
            .setNegativeButton("Cancel", null).show();
    }


    private String compactSourceName(String source) {
        String s = source == null ? "" : source.toLowerCase(java.util.Locale.ROOT);
        if (s.contains("litvmswap")) return "LITVMSWAP";
        if (s.contains("notus") && s.contains("liteforge")) return "NOTUS · LITEFORGE";
        if (s.contains("notus")) return "NOTUS · BASE";
        if (s.contains("dex screener")) return "DEX SCREENER";
        if (s.contains("buckyr")) return "BUCKYR";
        return source == null ? "SOURCE" : source.toUpperCase(java.util.Locale.ROOT);
    }

    private void openDiscoveryItem(JSONObject item) {
        String address = item.optString("tokenAddress", item.optString("address", ""));
        String chain = item.optString("chainId", "");
        String pairUrl = item.optString("pairUrl", "");
        JSONObject riskReport = item.optJSONObject("riskReport");
        if (riskReport != null) {
            showRiskReport("Notus Base · first-pass review", riskReport,
                "https://base.blockscout.com/token/" + address);
            return;
        }
        long currentChain = narrativeSearchResult.optLong("activeChainId", lastResult.optLong("chainId", 4441L));
        if (chain.equals(String.valueOf(currentChain)) && address.matches("(?i)^0x[0-9a-f]{40}$")) {
            inspectAddress(address);
            return;
        }
        if ("8453".equals(chain) && address.matches("(?i)^0x[0-9a-f]{40}$")) {
            openUrl("https://base.blockscout.com/token/" + address);
            return;
        }
        if ("4441".equals(chain) && address.matches("(?i)^0x[0-9a-f]{40}$")) {
            openUrl("https://explorer.testnet.liteforge.zeeve.net/address/" + address);
            return;
        }
        if (!pairUrl.isEmpty()) {
            openUrl(pairUrl);
            return;
        }
        inspectAddress(address);
    }

    private void inspectAddress(String address) {
        if (address == null || !address.matches("(?i)^0x[0-9a-f]{40}$")) {
            new android.app.AlertDialog.Builder(this).setTitle("Invalid contract address")
                .setMessage("Enter a 20-byte EVM contract address beginning with 0x.").setPositiveButton("OK", null).show();
            return;
        }
        new Thread(() -> {
            try {
                NetworkProfile profile = activeProfile();
                RpcClient rpc = new RpcClient(profile.rpc);
                JSONObject report = ContractInspector.inspect(rpc, profile, address);
                JSONObject holders = HolderAnalyzer.inspect(profile, address);
                JSONObject liquidity = LiquidityInspector.inspect(rpc, new JSONObject());
                report.put("holders", holders); report.put("liquidity", liquidity);
                runOnUiThread(() -> showJsonReport("Evidence report · " + profile.name, report));
            } catch (Exception e) { runOnUiThread(() -> showError("Inspection unavailable", e)); }
        }).start();
    }

    private void simulateSellDialog() {
        LinearLayout form = column(); form.setPadding(dp(18), dp(8), dp(18), dp(4));
        EditText token = editField("Token address to sell", "", 1);
        EditText quote = editField("Quote asset address (e.g. zkLTC / wzkLTC)", "", 1);
        EditText amount = editField("Token amount (human units)", "", 1); amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText wallet = editField("Public address for eth_call only", "", 1);
        form.addView(token); form.addView(quote); form.addView(amount); form.addView(wallet);
        new android.app.AlertDialog.Builder(this).setTitle("Read-only sell simulation")
            .setMessage("Quote and eth_call only. No wallet connection, signature or broadcast.")
            .setView(form).setPositiveButton("Simulate", (d, w) -> new Thread(() -> {
                try {
                    NetworkProfile profile = activeProfile();
                    JSONObject result = BuySellSimulator.simulate(token.getText().toString().trim(), quote.getText().toString().trim(),
                        amount.getText().toString().trim(), wallet.getText().toString().trim(), new RpcClient(profile.rpc));
                    runOnUiThread(() -> showJsonReport("Simulation · " + profile.name, result));
                } catch (Exception e) { runOnUiThread(() -> showError("Simulation unavailable", e)); }
            }).start()).setNegativeButton("Cancel", null).show();
    }

    private NetworkProfile activeProfile() throws Exception {
        try { return MainnetDiscovery.discoverVerified(); }
        catch (Exception e) { return NetworkProfile.testnet(); }
    }

    private void showJsonReport(String title, JSONObject data) {
        ScrollView scroll = new ScrollView(this);
       TextView report = text(prettyJson(data), 11, SOFT, false);
        report.setPadding(dp(18), dp(12), dp(18), dp(12));
        scroll.addView(report);
        new android.app.AlertDialog.Builder(this).setTitle(title).setView(scroll).setPositiveButton("Close", null).show();
    }

    private void showRiskReport(String title, JSONObject data, String explorerUrl) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout reportBody = column();
        reportBody.setPadding(dp(16), dp(12), dp(16), dp(12));
        reportBody.addView(text("PARTIAL EVIDENCE ONLY", 11, AMBER, true));
        reportBody.addView(space(7));
        reportBody.addView(text("This screen is not a safety verdict. An unavailable owner() call is not proof of renounced ownership; returned holder rows may be incomplete; LP lock conditions remain unverified.",
            11, MUTED, false));
        reportBody.addView(space(10));
        reportBody.addView(text(prettyJson(data), 10, SOFT, false));
        scroll.addView(reportBody);
        new android.app.AlertDialog.Builder(this).setTitle(title).setView(scroll)
            .setPositiveButton("Open Base explorer", (dialog, which) -> openUrl(explorerUrl))
            .setNegativeButton("Close", null).show();
    }

    private void showError(String title, Exception e) {
        new android.app.AlertDialog.Builder(this).setTitle(title)
            .setMessage(e.getMessage() == null ? "The source did not return enough information." : e.getMessage())
            .setPositiveButton("OK", null).show();
    }

    private void showCustomPresetDialog() {
        TraderPreset current = getActivePreset();
        LinearLayout form = column(); form.setPadding(dp(18), dp(8), dp(18), dp(4));
        ScrollView scroll = new ScrollView(this); scroll.addView(form);
        EditText minMc = customField(form, "Minimum market cap / FDV (USD)", String.valueOf(current.minMcap));
        EditText maxMc = customField(form, "Maximum market cap / FDV (USD)", String.valueOf(current.maxMcap));
        EditText minLiq = customField(form, "Minimum liquidity (USD)", String.valueOf(current.minLiquidity));
        EditText minVol = customField(form, "Minimum 24h volume (USD)", String.valueOf(current.minVolume24h));
        EditText minTx = customField(form, "Minimum 24h transactions", String.valueOf(current.minTransactions24h));
        EditText minAge = customField(form, "Minimum pair age (hours)", String.valueOf(current.minAgeHours));
        EditText maxAge = customField(form, "Maximum pair age (hours)", String.valueOf(current.maxAgeHours));
        EditText buyShare = customField(form, "Minimum buy share (percent)", String.valueOf(Math.round(current.minBuyShare * 100)));
        EditText minRatio = customField(form, "Minimum volume / liquidity ratio", String.valueOf(current.minVolumeLiquidity));
        EditText maxRatio = customField(form, "Maximum volume / liquidity ratio", String.valueOf(current.maxVolumeLiquidity));
        CheckBox h1 = new CheckBox(this); h1.setText("Require positive 1-hour price change"); h1.setTextColor(TEXT); h1.setTextSize(12);
        h1.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT)); h1.setChecked(current.requirePositiveH1); form.addView(h1);
        new android.app.AlertDialog.Builder(this).setTitle("Custom market filters").setView(scroll)
            .setPositiveButton("Save & activate", (d, w) -> {
                try {
                    double a = number(minMc), b = number(maxMc), c = number(minLiq), v = number(minVol),
                        t = number(minTx), ageMin = number(minAge), ageMax = number(maxAge),
                        share = number(buyShare) / 100d, ratioMin = number(minRatio), ratioMax = number(maxRatio);
                    if (a < 0 || b <= a || c < 0 || v < 0 || t < 0 || ageMin < 0 || ageMax <= ageMin || share < 0 || share > 1 || ratioMin < 0 || ratioMax <= ratioMin) {
                        throw new IllegalArgumentException("Check your ranges: maximum must exceed minimum, and buy share must be 0–100%.");
                    }
                    JSONObject saved = new JSONObject();
                    saved.put("minMcap", a).put("maxMcap", b).put("minLiquidity", c)
                        .put("minVolume24h", v).put("minTransactions24h", t).put("minAgeHours", ageMin)
                        .put("maxAgeHours", ageMax).put("minBuyShare", share)
                        .put("minVolumeLiquidity", ratioMin).put("maxVolumeLiquidity", ratioMax)
                        .put("requirePositiveH1", h1.isChecked());
                    getSharedPreferences("watch", MODE_PRIVATE).edit()
                        .putString("custom_preset", saved.toString()).putString("active_preset", "custom").apply();
                    renderScreen("presets");
                } catch (Exception ex) {
                    new android.app.AlertDialog.Builder(this).setTitle("Filter values not valid")
                        .setMessage(ex.getMessage() == null ? "Use valid numeric values." : ex.getMessage())
                        .setPositiveButton("OK", null).show();
                }
            }).setNegativeButton("Cancel", null).show();
    }

    private EditText customField(LinearLayout form, String label, String value) {
        form.addView(fieldLabel(label.toUpperCase()));
        EditText e = editField(label, value, 1);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        form.addView(e); return e;
    }
    private double number(EditText e) { return Double.parseDouble(e.getText().toString().trim()); }

    private void showPresetResearch() {
        String message = "These are transparent starter heuristics, not secret settings copied from a named trader. They use public screening dimensions: market cap / FDV, liquidity, pair age, volume, transactions, buy/sell activity and volume-to-liquidity context.\n\nA public DEX screener guide suggests starting around $10K–$20K liquidity, a chosen $50K–$5M market-cap band, pair age under 24–72h, a few hundred transactions and volume several times liquidity. A Birdeye public surge-screen example uses $50K–$5M market cap, $10K minimum liquidity and $5K minimum volume.\n\nLitVM testnet pools may be too small or unindexed for these mainnet-derived bands. For curve-stage launches, use the launchpad feed and treat unavailable DEX metrics as UNKNOWN.\n\nSources:\n• DEX Screener API docs: docs.dexscreener.com/api/reference\n• Dexfy DEX Screener guide: dexfy.app/blog/how-to-use-dexscreener\n• Birdeye price surge screen: birdeye.so/data-api/skills/skill-price-surge";
        new android.app.AlertDialog.Builder(this).setTitle("Preset methodology")
            .setMessage(message).setPositiveButton("Open DEX Screener docs", (d, w) -> openUrl("https://docs.dexscreener.com/api/reference"))
            .setNeutralButton("Close", null).show();
    }

    private void showLimitations() {
        String message = "This is a discovery and evidence-triage monitor, not an anti-rug oracle. It does not guarantee safety or profitability.\n\nCurrent capabilities include: LitVMSwap catalogue monitoring, Notus Base pre-migration catalogue alerts, bounded first-pass contract and holder review for up to five newly detected Notus Base tokens per scan, Notus LiteForge rehearsal events, DEX Screener narrative search / pair enrichment, editable market filters, verified chain ID selection, code presence checks, EIP-1967 / minimal-proxy hints, owner() probes, sensitive selector hints, partial holder data and explorer-based wallet-flow heuristics where inputs are available.\n\nNot guaranteed / not complete: full bytecode decompilation, every proxy family, exhaustive admin-role enumeration, robust creator / holder clustering, LP-lock proof, universal real buy/sell simulation, wash-trading detection, every launchpad / factory, authenticated X / Telegram monitoring or guaranteed mainnet coverage. Other launchpads remain unwired until their official feeds or factory ABIs are verified.\n\nAn owner() call that reverts does not prove ownership is renounced. Missing data is UNKNOWN, never SAFE. Alerts and preset matches are not buy signals.";
        new android.app.AlertDialog.Builder(this).setTitle("Coverage & limitations").setMessage(message).setPositiveButton("Understood", null).show();
    }

    private void openUrl(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception ignored) {}
    }

    private String getActivePresetId() { return getSharedPreferences("watch", MODE_PRIVATE).getString("active_preset", "launch_scout"); }
    private TraderPreset getActivePreset() {
        android.content.SharedPreferences p = getSharedPreferences("watch", MODE_PRIVATE);
        return "custom".equals(getActivePresetId())
            ? TraderPreset.fromJson(parseJson(p.getString("custom_preset", "{}")))
            : TraderPreset.byId(getActivePresetId());
    }
    private JSONObject parseJson(String raw) { try { return new JSONObject(raw); } catch (Exception e) { return new JSONObject(); } }
    private String activePresetName() { return getActivePreset().name; }
    private String getDexChainSlug() { return getSharedPreferences("watch", MODE_PRIVATE).getString("dex_chain_slug", "litvm"); }
    private String getLastScanText() {
        long when = getSharedPreferences("watch", MODE_PRIVATE).getLong("last_scan", 0);
        return when == 0 ? "Not scanned in this session" : android.text.format.DateFormat.format("dd MMM · HH:mm", when).toString();
    }
    private String dexStatusShort() {
        String s = lastResult.optString("dexScreeningStatus", "Waiting for first scan");
        return s.length() > 48 ? s.substring(0, 45) + "…" : s;
    }

    private String firstPresent(JSONObject o, String... keys) {
        for (String k : keys) if (o.has(k) && !o.isNull(k)) return o.optString(k, "");
        return "";
    }
    private double nested(JSONObject o, String parent, String child) {
        JSONObject x = o.optJSONObject(parent); return x == null ? 0 : x.optDouble(child, 0);
    }
    private String money(double v) {
        if (v <= 0) return "—";
        if (v >= 1000000) return String.format(java.util.Locale.US, "$%.2fM", v / 1000000d);
        if (v >= 1000) return String.format(java.util.Locale.US, "$%.1fK", v / 1000d);
        return String.format(java.util.Locale.US, "$%.0f", v);
    }
    private String shortAddress(String address) {
        if (address == null || address.length() < 12) return address == null || address.isEmpty() ? "—" : address;
        return address.substring(0, 7) + "…" + address.substring(address.length() - 5);
    }

    // ----- Design system primitives -----
    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private LinearLayout row() { return row(Gravity.CENTER_VERTICAL); }
    private LinearLayout row(int gravity) { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(gravity); return l; }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        t.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        t.setGravity(Gravity.START); t.setLineSpacing(dp(2), 1f); return t;
    }
    private TextView kicker(String value) { TextView t = text(value, 9, ACCENT, true); t.setLetterSpacing(.14f); return t; }
    private View space(int h) { View v = new View(this); v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(h))); return v; }
    private View spaceW(int w) { View v = new View(this); v.setLayoutParams(new LinearLayout.LayoutParams(dp(w), 1)); return v; }
    private LinearLayout.LayoutParams weightParams(float weight, int marginLeft) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, weight); p.leftMargin = dp(marginLeft); return p; }
    private GradientDrawable round(int color, int radius, int stroke, int strokeWidth) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius));
        if (strokeWidth > 0) d.setStroke(dp(strokeWidth), stroke); return d;
    }
    private LinearLayout card() {
        LinearLayout c = column(); c.setPadding(dp(15), dp(14), dp(15), dp(14));
        c.setBackground(round(SURFACE, 17, STROKE, 1)); return c;
    }
    private LinearLayout metricCard(String label, String value, String hint, int tint) {
        LinearLayout c = card(); c.setPadding(dp(12), dp(12), dp(10), dp(12));
        c.addView(text(label, 8, MUTED, true)); c.addView(space(6));
        c.addView(text(value, 22, TEXT, true)); c.addView(space(3));
        c.addView(text(hint, 9, tint, false)); return c;
    }
    private LinearLayout metricMini(String label, String value) {
        LinearLayout c = column();
        c.addView(text(label, 8, MUTED, true)); c.addView(space(4));
        c.addView(text(value, 12, TEXT, true)); return c;
    }
    private View inCardDivider() { View v = new View(this); v.setBackgroundColor(STROKE); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(1)); p.topMargin=dp(8); p.bottomMargin=dp(8); v.setLayoutParams(p); return v; }
    private View sectionTitle(String title, String subtitle) {
        LinearLayout l = column(); l.addView(text(title, 16, TEXT, true)); l.addView(space(3)); l.addView(text(subtitle, 11, MUTED, false)); l.addView(space(10)); return l;
    }
    private View labelRow(String label, String value, int color) {
        LinearLayout l = row(Gravity.CENTER_VERTICAL);
        l.addView(text(label, 9, MUTED, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView v = text(value, 10, color, true); v.setGravity(Gravity.END); v.setMaxWidth(dp(205));
        l.addView(v); return l;
    }
    private TextView statePill(String value, int color) {
        TextView t = text(value.toUpperCase(), 8, color, true); t.setGravity(Gravity.CENTER);
        t.setPadding(dp(8), dp(6), dp(8), dp(6)); t.setBackground(round(Color.rgb(28, 39, 33), 30, STROKE, 1));
        return t;
    }
    private View scoreBar(int score, int coverage) {
        LinearLayout wrap = column(); wrap.setPadding(0, dp(5), 0, 0);
        LinearLayout line = row(); line.setBackground(round(STROKE, 5, STROKE, 0));
        View fill = new View(this); fill.setBackground(round(coverage < 70 ? AMBER : ACCENT, 5, 0, 0));
        line.addView(fill, new LinearLayout.LayoutParams(0, dp(5), Math.max(1, score)));
        View remain = new View(this); line.addView(remain, new LinearLayout.LayoutParams(0, dp(5), Math.max(1, 100 - score)));
        wrap.addView(line); return wrap;
    }
    private View sourceRow(String title, String status, String description, int tint) {
        LinearLayout c = card();
        c.addView(text(title, 14, TEXT, true)); c.addView(space(4));
        c.addView(text(status, 9, tint, true)); c.addView(space(6));
        c.addView(text(description, 11, MUTED, false)); return c;
    }
    private View rowWithGlyph(String glyph, String title, String desc, int tint) {
        LinearLayout outer = row(Gravity.TOP);
        TextView g = text(glyph, 18, tint, true); g.setGravity(Gravity.CENTER);
        outer.addView(g, new LinearLayout.LayoutParams(dp(28), dp(28)));
        LinearLayout texts = column(); texts.setPadding(dp(10), 0, 0, 0);
        texts.addView(text(title, 14, TEXT, true)); texts.addView(space(4)); texts.addView(text(desc, 11, MUTED, false));
        outer.addView(texts, new LinearLayout.LayoutParams(0, -2, 1)); return outer;
    }
    private TextView primaryButton(String label) {
        TextView b = text(label, 12, BG, true); b.setGravity(Gravity.CENTER); b.setPadding(dp(15), 0, dp(15), 0);
        b.setBackground(round(ACCENT, 13, ACCENT, 1)); return b;
    }
    private TextView secondaryButton(String label) {
        TextView b = text(label, 11, TEXT, true); b.setGravity(Gravity.CENTER); b.setPadding(dp(12), 0, dp(12), 0);
        b.setBackground(round(SURFACE_2, 13, STROKE, 1)); return b;
    }
    private View disclaimer() {
        LinearLayout c = card(); c.setBackground(round(Color.rgb(25, 25, 21), 14, Color.rgb(76, 63, 42), 1));
        c.addView(text("RESEARCH TOOL · NOT A BUY SIGNAL", 9, AMBER, true)); c.addView(space(5));
        c.addView(text("Preset matches and alerts only indicate that observed data meets selected filters. They do not establish safety, organic demand or future performance. You remain responsible for independent research and trading risk.", 10, MUTED, false));
        return c;
    }
    private EditText editField(String hint, String value, int lines) {
        EditText e = new EditText(this); e.setText(value); e.setHint(hint); e.setTextColor(TEXT); e.setHintTextColor(MUTED);
        e.setTextSize(12); e.setPadding(dp(12), dp(10), dp(12), dp(10)); e.setMinLines(lines); e.setGravity(Gravity.TOP | Gravity.START);
        e.setBackground(round(SURFACE_2, 10, STROKE, 1));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.bottomMargin = dp(8); e.setLayoutParams(p); return e;
    }
    private TextView fieldLabel(String label) { TextView t = text(label, 9, MUTED, true); t.setPadding(0, dp(6), 0, dp(6)); return t; }
    
    // Convert density-independent pixels (dp) to screen pixels.
    private int dp(float value) {
        return (int) (value * getResources()
                .getDisplayMetrics().density + 0.5f);
    }

    // Safely format JSON for display.
    private String prettyJson(org.json.JSONObject data) {
        try {
            return data.toString(2);
        } catch (org.json.JSONException e) {
            return data.toString();
        }
    }

}
