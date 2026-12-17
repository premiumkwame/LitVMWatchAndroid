# Risk-engine scope and interpretation

## Implemented first-pass checks

- Official LiteForge network identity check (chain ID 4441).
- Mainnet discovery from LitVM's official network configuration and `eth_chainId` verification; separate chain-specific seen-token cursors.
- LitVMSwap official token-catalogue polling.
- DEX Screener latest token-profile hints and pair-metric enrichment for known token addresses where the configured chain slug is indexed.
- Five transparent presets plus a user-defined preset: market-cap / FDV band, liquidity floor, 24h volume, 24h transactions, pool age, buy-share floor, volume/liquidity band and optional positive 1h momentum.
- Candidates are ordered by count of strict built-in preset matches. Partial data is never a full match.
- Contract code existence.
- EIP-1967 implementation/admin/beacon storage slots.
- EIP-1167 minimal-proxy bytecode pattern hint.
- `owner()` read with explicit unknown/reverted wording.
- Selector hints for mint, pause, unpause, ownership transfer, renounce, blacklist, allowance, transfer and approve.
- Blockscout v2 holder rows / approximate top concentration where the explorer supports the expected endpoint.
- Creator / wallet funding-counterparty heuristics where explorer data is available. Shared funders may be exchanges or faucets.
- Newly indexed LitVMSwap addresses and configured Notus rehearsal factory events (provisional).
- Notus Base v12 new-launch triage (up to five newly detected tokens per background scan): bytecode / proxy hints, owner() probe, explorer-verified-source hints, partial Blockscout holder snapshot and pair-code existence when a DEX Screener pair is available. The app displays this as partial first-pass review.
- User-configured RSS/Atom feed keyword matching.
- Android periodic scan with best-effort 15-minute WorkManager cadence plus manual refresh.

## Not implemented / cannot be guaranteed

- Full EVM bytecode decompilation or semantic analysis.
- All proxy families, diamonds, custom dispatchers or hidden admin paths.
- Complete AccessControl role enumeration or owner multisig/timelock validation.
- Creator-wallet provenance and robust sybil/holder clustering. Notus Base tokens currently have no verified creator-graph adapter in this build.
- LP NFT or fungible LP custody and lock beneficiary/unlock enforcement. A pair contract code check is not an LP-lock verification.
- Universal real buy/sell simulation across routers, tax-on-transfer tokens and allowance states. The manual simulation is route-dependent and may be unavailable.
- Wash trading / volume authenticity determination.
- A complete DEX Screener chain-wide new-pair stream. The app reads latest profiles and pairs for known addresses only.
- Full direct factory monitoring for LitVMSwap, OnmiFun, LitPump, 0xPump and Buckyr until verified contract addresses and event ABIs are published.
- Full social monitoring; X/Twitter and Telegram authenticated APIs are not wired.

A selector match is only a hint. A selector can appear in metadata, dead code or unrelated logic; absence does not prove a capability is absent. `owner()` reverting is not proof that ownership is renounced. Holder share is calculated only over rows returned by the explorer; verify pagination, decimals, LP/locker and burn addresses. Pair data and launchpad graduation are not safety verdicts. Missing data is UNKNOWN, never SAFE. A preset match or notification is not a buy signal.
