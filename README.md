# LitVM Watch Android — v2.3.0

A native, read-only Android market-intelligence app for LitVM/LiteForge and connected launchpad/DEX sources. The interface is designed as a restrained trading terminal: dark charcoal surfaces, controlled green accent, compact data hierarchy, clean navigation and no decorative neon/glow treatment.

## Core workflows

### Overview and background monitoring

- WorkManager scan every 15 minutes while the device has network access.
- LitVMSwap official token catalogue polling. Curve-stage candidates remain discoverable before they have a DEX pair.
- Notus Base v12 creation-order catalogue polling using its documented stable `orderId` cursor. The first scan saves a baseline; later launches create discovery alerts and receive Base DEX-pair enrichment. The source remains labelled Base / pre-migration.
- Bounded first-pass contract and holder checks for up to five queued Notus Base tokens per scan, plus a pool-code existence check when DEX Screener identifies a pair. Results are surfaced as partial evidence, not a safety grade; LP custody/lock rules remain unverified.
- Notus LiteForge v11 rehearsal events from the configured testnet factory (provisional; see connector guide).
- Read-only contract triage for newly observed LitVMSwap / factory tokens: bytecode, proxy hints, owner probe, sensitive selectors, holder snapshot where the explorer supports it, wallet-flow indicators, liquidity metadata and route-dependent trade simulation tools.
- User-configurable RSS/Atom feeds and narrative keywords. Feed support does not scrape login-walled social networks.
- Background mainnet readiness check on each scan.

### Discover — search any narrative

Open **Discover → Search the meta** and enter a phrase such as `digital silver`, `cat`, `Lynx`, `Lester`, `Chikun`, `Midas`, a ticker or a custom narrative.

The app searches:

1. **LitVMSwap Launchpad** — first-party token catalogue, including curve-stage entries before DEX liquidity exists.
2. **Notus Launchpad · Base pre-migration** — recent Notus v12 catalogue entries on Base chain 8453, with ERC-20 names/symbols resolved by read-only RPC calls. Background monitoring uses the stable creation-order cursor and alerts after a first-run baseline.
3. **Notus · LiteForge rehearsal** — matching events from the latest background testnet scan.
4. **DEX Screener** — free-text pair search across the networks indexed by DEX Screener, with actual chain identity retained.

For each result the screen shows source, chain, contract, narrative terms matched, MCAP/FDV, liquidity, 24h volume, active preset score, data coverage, strict match state and the specific built-in presets the pair matches.

Search ranking is: active strict preset match → count of other built-in preset matches → active preset score → data coverage → active LitVM chain → narrative relevance. Missing data is UNKNOWN, never a pass. Launchpad curve-stage tokens remain visible without a pair but cannot receive a strict DEX-metric match.

**Not currently connected:** Buckyr, OnmiFun, LitPump and 0xPump do not have verified public endpoints/deployments wired in this build. MidasHand is present as an ecosystem narrative watch, not a claimed launchpad token feed. See `docs/NARRATIVE-SEARCH.md` before treating the source coverage panel as exhaustive.

### Trader presets

Five built-in starting screens and one editable custom profile:

- Launch Scout
- Early Builder
- Liquidity First
- Momentum Confirmed
- Strict Follow-through
- Custom thresholds

Filters include market cap / FDV, minimum liquidity, 24-hour volume and transaction count, pair age, hourly buy share, volume/liquidity band and optional positive 1-hour price change. The presets are informed by public screener methodology, not copied from a private or authenticated list of “whale settings.” Exact thresholds and caveats are in `docs/TRADER-PRESETS.md`.

### Risk research

The app includes best-effort checks for bytecode patterns, EIP-1967 proxy hints, minimal-proxy patterns, owner() behavior, sensitive selector hints, explorer holder snapshots, wallet-flow heuristics and liquidity evidence where source data is available. Newly detected Notus Base launches receive up to five bounded contract/holder checks per scan. A reverting `owner()` call is not proof that ownership is renounced. Holder pages may be partial or paginated. No single result is a full security audit.

The manual sell simulator is route-dependent and read-only (quote / `eth_call` only where configured). No transaction is signed or broadcast.

## Mainnet migration

The monitor and narrative search fetch LitVM's official network-configuration document. The active profile switches from LiteForge testnet only after the official document publishes a concrete HTTPS RPC, numeric chain ID and explorer **and** that RPC returns the same chain ID from `eth_chainId`. If values remain TBA, fail validation or disagree, the app stays on testnet. The background scan runs every 15 minutes; narrative search re-checks the official document when invoked.

Notus Base (8453) is always a separate source. The Notus LiteForge rehearsal factory is not reused on mainnet. A Notus migration plan is not proof that any individual token is already migrated.

## Build the APK

This is a complete Android Studio / Gradle project. A debug APK is generated at:

`app/build/outputs/apk/debug/app-debug.apk`

### Build with the included GitHub Actions workflow

1. Create a repository on GitHub.
2. Upload the contents of this project folder to the repository root (including `.github/workflows/build-apk.yml`).
3. Push to the `main` branch or open **Actions → Build LitVM Watch APK → Run workflow**.
4. When the workflow finishes, download the `LitVM-Watch-debug-apk` artifact.
5. Transfer the APK to your Android device, allow installation from that source, install and allow notifications.

The workflow uses JDK 17, Android SDK Platform 35, Build Tools 35.0.0 and Gradle 8.9. The current project version is 2.3.0.

### Build with Android Studio

Open this folder in Android Studio with JDK 17, Android SDK Platform 35 and Gradle 8.9. Sync the project and run the `assembleDebug` Gradle task.

**Build limitation in this session:** the current build container has Java but no Android SDK, Gradle installation, `aapt2` or `d8`. I have therefore packaged the full Android project and build workflow, but I cannot truthfully provide a compiled/installable APK binary from this environment. The GitHub Actions workflow or Android Studio can produce it.

## Safety and data scope

- Read-only monitoring; no embedded wallet, private-key storage, signing or automatic trading.
- A narrative match, alert or preset score is not a buy signal.
- The app does not guarantee rug detection or profitability.
- It does not currently provide full bytecode decompilation, exhaustive proxy/admin-role analysis, robust holder clustering, verified creator-wallet graph attribution for Notus Base tokens, universal LP-lock verification, universal real buy/sell simulation, reliable wash-trading detection, every launchpad factory or a complete new-pair feed for every DEX.
- Unknown means unavailable, not safe.
- The user is responsible for all independent checks and trading decisions.

## Source references

- LitVM network configuration: https://docs.litvm.com/get-started-on-testnet/network-configuration
- LitVMSwap launch: https://www.litvmswap.com/launch
- LitVMSwap explorer: https://www.litvmswap.com/explore
- LitVMSwap partner API: https://www.litvmswap.com/docs/partner-api
- Notus developer / API notes: https://notus-pad.fun/developers
- Notus source repository: https://github.com/giupy997/launch-pad
- DEX Screener API: https://docs.dexscreener.com/api/reference
- Dexfy public DEX Screener methodology: https://dexfy.app/blog/how-to-use-dexscreener
- Birdeye public Price Surge Screen: https://birdeye.so/data-api/skills/skill-price-surge
