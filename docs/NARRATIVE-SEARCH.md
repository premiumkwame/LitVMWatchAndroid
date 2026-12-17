# Narrative search and candidate ranking

## User workflow

Enter a narrative, mascot, ticker, project name or keyword in **Discover → Search the meta**. The app expands a small set of curated aliases for known themes, queries connected launchpad catalogues and DEX Screener's free-text pair search, deduplicates EVM token identities by `chainId:address`, and ranks candidates against the active screener preset.

For each candidate the result card shows:

- Name, symbol, contract address and actual network label.
- Source attribution and narrative terms that matched.
- MCAP/FDV, available liquidity and 24-hour volume when a DEX pair exists.
- Active preset score, data coverage, strict match state and the built-in presets that also match.
- A waiting/unknown state when a launchpad token has not yet been indexed as a DEX pair.

Ranking priority: active strict preset match → number of other strict preset matches → active preset score → data coverage → active LitVM network → narrative text relevance. This is a sorting rule, not a buy signal.

## Connected sources

### LitVMSwap Launchpad

- First-party token catalogue: `https://litvmswap.com/api/partner/tokens`
- Launch interface: `https://www.litvmswap.com/launch`
- Explore page: `https://www.litvmswap.com/explore`
- Curve-stage candidates are retained even before a DEX pair is available.
- Token chain identity is taken from the catalogue when present; otherwise the app assigns only the currently verified LitVM network profile.
- Public partner documentation reviewed for this build does not provide enough verified factory deployment/event details for direct factory-log scanning. The app therefore uses the official catalogue and does not guess a factory address.

### Notus current launchpad — Base pre-migration

- Public catalogue: `https://notus-pad.fun/api/launchpad/tokens?orderId={start}&limit={limit}`
- Current v12 Base launchpad: `0x23231924281B34Bb28F10D854DB8D2DcBd7F78c5`
- Chain ID: `8453` (Base), RPC identity checked against `https://base-rpc.publicnode.com`.
- API rows expose token addresses and order/timing metadata; ERC-20 `name()` and `symbol()` are read from Base using JSON-RPC. Batched calls are used first, with a bounded individual-call fallback for gateways that reject batch requests.
- Results are labelled **Notus · Base pre-migration**. Notus' published migration plan is not proof that an individual Base token has migrated to LitVM. The app never treats Base as LitVM. The Notus developer page says the token list is paged in creation order, the token `orderId` is stable, the endpoint is cached for five minutes and clients should respect the published cache headers.
- New Notus Base launches receive a capped (five per scan) contract/holder first-pass check and, if a DEX pair is indexed, a pair-code existence check. Review results are attached to the candidate detail; LP custody and locking are not proven.

### Notus LiteForge rehearsal

- The app can use token-created events already found by the background scanner on chain `4441`.
- The bundled v11 rehearsal factory is provisional and testnet-only. Revalidate its deployment, event ABI, topic hash and logs before relying on it.
- These are last-scan events, not a newly queried live launchpad catalogue on each search.

### DEX Screener

- Pair search: `https://api.dexscreener.com/latest/dex/search?q={query}`
- Known-address enrichment: `https://api.dexscreener.com/tokens/v1/{chainId}/{tokenAddresses}`
- Pair search can return indexed networks beyond LitVM. Every result retains the DEX Screener chain slug and is labelled with that chain. Base aliases are canonicalised to chain ID 8453 so Base and LitVM contracts with the same address do not merge.
- Pair search is not a complete new-pair feed and is not a guaranteed index of every token or chain. Results are limited by DEX Screener's coverage and text search relevance.

## Not yet wired

- Buckyr: no stable public token catalogue endpoint / factory ABI was verified for this build.
- OnmiFun, LitPump and 0xPump: exact official factory addresses, chain IDs and event ABIs still need verification.
- MidasHand: tracked as an ecosystem/project narrative, but no official token-launch feed was verified.
- Other new LitVM launchpads can be added through the source registry after the source has been independently checked.

The UI shows these connectors as **not wired** instead of inventing token results or deployment addresses.

## Narrative aliases

The first-pass aliases are intentionally modest and editable in source:

- Digital silver / Litecoin: `digital silver`, `silver`, `litecoin`, `ltc`, `zkltc`, `wzkltc`, `litecoinvm`.
- Cat / feline: `cat`, `cats`, `feline`, `lynx`, `kitty`, `kitten`.
- Lester / mascot: `lester`, `lester labs`, `mascot`.
- Chikun: `chikun`, `chicken`, `chickun`.
- Midas: `midas`, `midas hand`, `golden hand`.

Searches also keep the original user phrase and its individual meaningful words. Matching uses whole normalized words/phrases rather than broad accidental substrings such as `cat` in `catalogue`.

## Screener matching semantics

The five built-in presets use public DEX-screening dimensions: market cap/FDV, liquidity, 24-hour volume, 24-hour transaction count, pair age, hourly buy share, volume-to-liquidity ratio and optional positive 1-hour change. See `TRADER-PRESETS.md` for exact starting values and research references.

- A strict match requires every selected field to be present and within range.
- Incomplete data is **UNKNOWN / PARTIAL**, never a pass.
- Launchpad tokens without a DEX pair remain discoverable but cannot earn a strict DEX preset match.
- Current pair search results are sorted by the selected preset first; the app also calculates match counts for the five built-in presets.
- The UI's match score is an alignment score, not probability of profit, a safety rating or a recommendation.

## Network cutover

Before every background monitor scan and every narrative search, the app reads LitVM's official network-configuration document. It switches from LiteForge testnet only when that official document provides a concrete HTTPS RPC, numeric chain ID and explorer, and the published RPC returns exactly that chain ID from `eth_chainId`. If any part is missing or mismatched, it remains on LiteForge testnet. Notus Base remains a separate chain and the Notus testnet rehearsal factory is never silently reused on mainnet.

## External references

- DEX Screener API: https://docs.dexscreener.com/api/reference
- LitVM network configuration: https://docs.litvm.com/get-started-on-testnet/network-configuration
- LitVMSwap: https://www.litvmswap.com/launch and https://www.litvmswap.com/docs/partner-api
- Notus API documentation: https://notus-pad.fun/developers
- Notus repository/deployments: https://github.com/Notus-Fun/notus-launchpad
