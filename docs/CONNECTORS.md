# Launchpad and market-data connector register

## LitVMSwap — priority / active catalogue connector

- Official launch: https://www.litvmswap.com/launch
- Explore: https://www.litvmswap.com/explore
- Documented token index: `https://litvmswap.com/api/partner/tokens`
- Documented read-only quote endpoint: `https://litvmswap.com/api/partner/quote?fromToken=...&toToken=...&amount=...&partnerFeeBps=...`
- The app polls the official token catalogue, retains curve-stage launches even without DEX pairs and searches indexed metadata by narrative.
- DEX Screener enrichment is separate. A missing pair is not treated as a failed rug check or a safe token.
- The public developer material reviewed for this build does not disclose a factory deployment and complete event ABI sufficient for independent factory-log scanning. The app does not guess these values.
- The launch interface describes graduation to V2 with locked LP. This is a launchpad claim, not independent proof for a token. Verification must identify the actual pool/position, LP token or NFT, locker, beneficiary and unlock terms.

## DEX Screener — global text search and pair enrichment

- API reference: https://docs.dexscreener.com/api/reference
- Search pairs: `https://api.dexscreener.com/latest/dex/search?q={query}`
- Latest token profiles: `https://api.dexscreener.com/token-profiles/latest/v1`
- Token pairs for known addresses: `https://api.dexscreener.com/tokens/v1/{chainId}/{tokenAddresses}` (maximum 30 addresses per request according to public docs)
- Public pair fields used: `marketCap`, `fdv`, `liquidity.usd`, `volume`, `txns`, `priceChange`, `pairCreatedAt`, chain ID, DEX ID, token names and symbols.
- Narrative search returns indexed pairs across networks; every result preserves the actual DEX Screener chain slug. Base is labelled chain `8453`; LiteForge is labelled `4441` when its configured slug resolves to that chain.
- This is not a complete chain-wide new-pool stream. Full new-pair coverage requires a verified chain factory/pair-manager event feed or a complete indexer.
- DEX listing, paid profile, boost or volume figures do not establish contract safety or organic demand.

## Notus — current Base launchpad and LitForge rehearsal are separate

### Current public launchpad (Base v12)

- Chain ID: `8453` (Base).
- Developer notes and API contract: https://notus-pad.fun/developers
- Public token list: `https://notus-pad.fun/api/launchpad/tokens?orderId={start}&limit={limit}` (up to 1,000 rows; cached for five minutes; respect cache headers)
- Current launchpad address documented for Base: `0x23231924281B34Bb28F10D854DB8D2DcBd7F78c5`
- The official developer page describes `tokenCount()` / `allTokens(i)` as the canonical on-chain list and identifies `TokenCreated`, `Bought`, `Sold` and `Graduated` events.
- RPC identity is checked against `https://base-rpc.publicnode.com` before reading contract state.
- The adapter calls `tokenCount()` (selector `0x9f181b5e`) to estimate the newest sequential order-ID window, then reads ERC-20 `name()` and `symbol()` from token contracts. JSON-RPC batches are preferred; the fallback only attempts bounded metadata reads for the newest subset. The public list endpoint's stable `orderId` and timestamp fields remain the primary catalogue metadata.
- Results are always labelled **Base pre-migration**. Notus' published migration plan does not mean the Base tokens are already deployed on LitVM.
- For newly detected tokens, the Android monitor runs a capped first-pass check (up to five per scan) using Base RPC and Blockscout: bytecode / proxy hints, `owner()` probe, verified-source / ABI hints, a partial holder snapshot and pair-address code existence if a DEX Screener pair is present. The review is shown in the candidate detail. It is not an LP-lock, creator-cluster or wash-trading verdict.

### LiteForge rehearsal (testnet only)

- Chain ID `4441`.
- Previous v11 rehearsal factory reference: `0x39D104b3258B6A18c5d5d967CDA182Ded20Bef7F`.
- Prior starter event signature: `TokenCreated(address,address,string,string,bool)`; verify the event topic and argument indexes against actual deployed source/bytecode and live logs before depending on this integration.
- This is a testnet rehearsal address. Do not reuse it on mainnet unless Notus officially confirms the deployment.

### Security scope

- Notus is a separate third-party launchpad. Cohort membership or integration does not imply LitVM endorsement.
- The public materials reviewed for this build do not establish a formal third-party audit for every live token or contract.
- Ticker/name matches are not canonical token identities. Always compare chain ID and contract address.

## Buckyr / OnmiFun / LitPump / 0xPump / MidasHand

No factory address/event ABI or stable token-list API is hardcoded for these projects in this build. Add each only after recording:

1. First-party official source and current application URL.
2. Exact chain ID and RPC/explorer.
3. Official factory or token catalogue endpoint.
4. Deployed address, deployment block and bytecode verification.
5. Exact event ABI/topic and a test event observed on the stated chain.
6. DEX router, pool factory/manager and LP locker/position manager where relevant.

Until that verification is done, these sources are visibly marked as **not wired** or **project watch** in the search source-coverage panel.

## Mainnet cutover checklist

1. Confirm LitVM's official network configuration publishes mainnet chain ID, HTTPS RPC and explorer.
2. Validate `eth_chainId` from that exact official RPC.
3. Resolve mainnet versions of each factory, router, pool manager, position manager and locker. Do not reuse testnet addresses without official confirmation.
4. Start separate `chainId:address` cursors; do not mix testnet and mainnet token identity.
5. Revalidate DEX Screener chain slug from actual returned `chainId` values. Do not assume the indexer supports LitVM.
6. Keep Notus Base chain 8453 distinct until a specific token's LitVM migration is independently verified.
