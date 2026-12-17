# Market-screen presets

These are transparent heuristics built from public DEX-screening fields and published examples. They are not proprietary settings from a named whale or trader, and they are not a profitable strategy by themselves.

## Fields

The DEX Screener token-pair API exposes `marketCap`, `fdv`, `liquidity.usd`, `volume`, `txns`, `priceChange` and `pairCreatedAt`. The app reads those fields where present and evaluates each pair against the active preset.

## Built-in presets

All USD values are approximate screening thresholds. A chain's testnet may not expose USD pricing; missing metrics are UNKNOWN, not zero and not a pass.

| Preset | Market cap / FDV | Min liquidity | Min 24h volume | Min 24h txns | Pair age | Buy share | Volume / liquidity |
|---|---:|---:|---:|---:|---:|---:|---:|
| Launch Scout | $5K–$250K | $2.5K | $1K | 10 | 0–3h | 48% | 0.05x–18x |
| Early Builder | $10K–$500K | $5K | $2.5K | 35 | 0–24h | 50% | 0.1x–12x |
| Liquidity First | $30K–$3M | $20K | $10K | 75 | 0.5–168h | 48% | 0.25x–10x |
| Momentum Confirmed | $50K–$5M | $10K | $10K | 150 | 0.5–72h | 53% | 0.5x–12x; positive 1h price change |
| Strict Follow-through | $100K–$10M | $25K | $50K | 300 | 1–168h | 55% | 1x–10x; positive 1h price change |

The user can build a custom preset in the app with their own caps, liquidity floor, volume/transaction floors, age window, buy-share floor and turnover band.

## Why these values

These are practical presets assembled from public screening methodologies, not a claim that any named six-figure trader uses these exact settings. The thresholds are starting points that should be adjusted for chain, pool depth and trade size.

- A public DEX Screener guide published 13 December 2026 describes using a $10K–$20K minimum liquidity floor, a market-cap range such as $50K–$5M, a pair-age window under 24–72 hours, a few hundred 24-hour transactions and volume measured against liquidity. This informs Liquidity First and Strict Follow-through.
- The same guide recommends comparing transactions with unique traders, volume with liquidity, buyers with sellers, holder concentration and developer history. It explicitly warns that paid boosts and profiles are not safety checks and that DEX listing is not vetting.
- Birdeye's public Price Surge Screen exposes market-cap bands, liquidity, volume, trade count, holder count, top-10 share, developer holdings, trades-per-wallet and automatic risk exclusions in supported chains. Its example uses a $50K–$5M market-cap band, $10K minimum liquidity and $5K minimum volume. This informs Momentum Confirmed.
- DEX Screener's official API exposes pair-search, liquidity, volume, transaction, price-change, market-cap/FDV and pair-created fields. Those fields power the app's available filters; the API itself is not a security oracle.

## Interpretation rules

- A strict preset match requires every selected metric to be present and pass. Partial data can show a score, but it cannot become a match.
- A higher match count means the pair aligns with more of the app's configured screens. It does not imply higher expected return or lower rug probability.
- Volume/liquidity is a context ratio. Extremely high turnover can be bot activity, wash trading or simply unusually active trading; the ratio alone cannot identify which.
- Buy share is based on the most recent 1-hour transaction-count fields when available, not buyer-wallet counts or net flow. Many transactions from few wallets can create a misleading result.
- This build does not currently include a holder-concentration threshold in the live preset score because explorer holder data is not consistently available across all indexed chains. The manual risk report may show a partial top-holder snapshot where an explorer supports it; it must not be mistaken for a full holder graph.
- Pair age begins at pool creation and can reset on migration to a new pool. The app does not treat migration age as token age.
- DEX Screener may report market cap and FDV differently. The UI labels the displayed metric MCAP / FDV and should be checked manually when supply data is unusual.
- A new launchpad token may trade on a bonding curve before a DEX pair exists. Such tokens remain in the launchpad discovery list and are marked as waiting for DEX pair data.

## DEX Screener coverage boundary

The app uses the documented token-pairs API for known token addresses and the latest token-profile feed, filtered by the configured chain slug. These are not a complete chain-wide stream of all new pools. Complete DEX-pair launch monitoring on LitVM requires a confirmed LitVM DEX factory/pair-manager address and event ABI, or an indexer that publishes a complete new-pair feed. Do not mistake an empty DEX Screener response for an absence of launches.

## Public references

- DEX Screener API reference: https://docs.dexscreener.com/api/reference
- Dexfy Research, “How to use DEX Screener to find and check memecoins” (13 December 2026): https://dexfy.app/blog/how-to-use-dexscreener
- Birdeye, “Price Surge Screen”: https://birdeye.so/data-api/skills/skill-price-surge
