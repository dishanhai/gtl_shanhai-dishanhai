# Star Lifter review fixes

- **Time rewind:** Terminal and command mutations, extraction ticks, and automatic legacy grants check the replay write barrier before changing data. Read-only telemetry remains available. A rejected input does not mark the rewind as a storage conflict. The ledger also refuses to write through that barrier.
- **Harvest catalyst:** The selected plan's circuit must match before energy or inputs are drawn, progress advances, or the batch settles. Export of already-settled product continues independently. Missing circuits hold existing progress instead of deleting it.
- **Star types:** Ledger schema 2 stores stable `TypeId` values. Schema 1 migrates with the shipped profile order, even if today's profile order differs. For an older world created with a custom order, back up the save and set `legacy_star_type_order` in the datapack's `gt_shanhai:star_lifter/evolution.json` to the exact former list of profile IDs before the first load. Numeric v1 saves did not record that list. A removed profile stays in the ledger and cannot be harvested until restored.
- **Terminal count:** The card and its tooltip show the same 64-bit harvest parallel count as the workspace and Jade. Zero stays zero. Classic recipes retain their original minimum display of one.

## Acceptance

Check research, promotion, queue, and upgrades during and after rewind; try the command and terminal paths. Pull the catalyst before starting and during a cycle, then restore it; compare energy, progress, and output independently. Load schema 1, swap two profiles in the datapack, and confirm actual stage requirements, reward rates, and reserve survive. Check the card and tooltip at 0, 2,147,483,648, and 9,223,372,036,854,775,807 parallels. On a dedicated server, collect SHDT P95/P99 tick samples across staggered and concurrent machines. This patch preserves the previously consolidated synchronous journal; it does not change its durability semantics.

Local checks: Java 21 syntax, the replay guard's two JUnit tests, an isolated Java check for reordered, missing and duplicate profiles, and verification of the shipped schema 1 mapping and replay messages in all three locales. The Minecraft-backed tests cover schema migration and the terminal count and require the Forge test classpath.
