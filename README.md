# Hazelcast token cluster: LAN test app

A small proof of concept for a pharmacy POS. Prescription, payment and issue counters share
"tokens" (priced bills) through an embedded Hazelcast cluster that runs on a few laptops over a wired LAN.
There is no server and no internet.

Each laptop runs the same Spring Boot app. The app contains one Hazelcast member, keeps its own
H2 file with a full copy of all tokens, and serves a web page that refreshes every 2 seconds.

- Java 21, Spring Boot 3.5, Hazelcast **Community Edition 5.5.0**. No Enterprise feature is used:
  no CP Subsystem, no Persistence/Hot Restart, no TLS.
- Swagger UI: `http://<laptop>:8080/swagger-ui.html`. H2 console: `http://<laptop>:8080/h2-console`.

**To install, build, connect the laptops and start the app, follow [SETUP.md](SETUP.md).**
This README covers the tests, the web page and how the app works.

---

## 1. Test script

Use three laptops set up as in [SETUP.md](SETUP.md): L1 = 192.168.1.10, L2 = .11, L3 = .12.
"Start" a laptop means running its `start.bat`. Open the page on every laptop and keep each laptop's console window visible.
On one PC, scenarios a–f, h and i also work with three instances ([SETUP.md Part F](SETUP.md#part-f-trying-it-on-one-pc-no-lan)).

### a. Start laptops one by one
1. Start L1. The header shows **members 1** and **writes REFUSED** in red, because min-members is 2.
   The cluster data section shows a 503 banner, and the Members table shows `?` counts.
   The log shows `RELOAD waiting: cluster is below the minimum member count`.
2. Start L2. Both pages show **members 2** and **writes allowed**. Both logs show `MEMBER ADDED` and
   `RELOAD ...: loaded N ...`. Hazelcast logs no split-brain protection event when the minimum is reached for the
   first time. `SPLIT-BRAIN PROTECTION LOST/OK` lines appear later, when a member loss drops the cluster below
   the minimum or it recovers.
3. Seed 20 tokens (test panel), then start L3. Logs show `MIGRATION STARTED/FINISHED`. In the **Members** table the
   owned and backup counts and bars rebalance until each laptop owns about a third.
   **Cluster safe** is red for a moment while partitions move, then turns green.

### b. Create on L1, see it everywhere
Create a token on L1. Within 2 s it appears on L2 and L3, with the row highlighted. The **Owner** column is often L2 or L3:
the data lives where its partition lives, not where it was created. Open **Local DB copy** on each laptop: every laptop's H2 holds it.

### c. Lock race
1. On L1 and L2, click **Lock** on the same WAITING token at the same moment. Exactly one gets `locked by ...`.
   The other gets `being paid at LAPTOP-x` (409).
2. Test panel: pick a WAITING token, **Race lock** with 10–50 racers. Expected: `1 of N succeeded ✔ exactly one`.
   You can also call `POST /api/test/race/{key}?racers=50` from Swagger on several laptops at once.

### d. Full flow across counters
1. Create on L1 (version 1, WAITING_PAYMENT).
2. Lock on L2 (v2, IN_PAYMENT, locked by L2). **Pay** on L2 (v3, PAID, invoice `INV-LAPTOP-2-...`).
3. **Issue** on L3 (v4, ISSUED).
4. Then check the refusals:
   - Issue again on any laptop: `already issued at <time> by LAPTOP-3`.
   - Pay on L1 while L2 holds the lock: refused.
   - Void a paid token: refused.
   - Pay twice with the same invoice no (the invoice field in the test panel): the second shows `(no change)`.

### e. Kill a laptop
1. Note a few tokens owned by L3 and their versions.
2. Kill L3's process (Task Manager → End task, or `taskkill /F /IM java.exe` on L3).
   Within about a second L1/L2 log `MEMBER REMOVED`, because the socket closes.
   The tokens are still there with **the same version**, and the owner moves to L1/L2.
3. Restart L3, then pull its **power or cable** instead. This time nothing closes the socket:
   L1/L2 notice only after the **heartbeat timeout (15 s)**.
   During that time, operations on L3's partitions wait (requests may take up to about 15 s or return 503 `CLUSTER_CHANGING`),
   then everything continues with the same data.
   Watch the event log on L1's page and count how long actions failed. Expect about 15–20 s.

### f. Graceful shutdown
Test panel on L3: **Safe shutdown this laptop**. The app waits until `isClusterSafe()` is true,
then the member hands its partitions over before leaving. The other pages never show an error. Logs show `MIGRATION` and `MEMBER REMOVED`.

### g. Split brain (cable pull)
3 laptops, min-members = 2.
1. Pull L3's cable. After about 15 s L3's log shows `MEMBER REMOVED` twice and `SPLIT-BRAIN PROTECTION LOST`.
   Its page shows **members 1** and **writes REFUSED: below 2 members**, and its cluster data section shows the 503 banner.
   Its **Local DB copy** still works. L1 and L2 show members 2 and keep working: create, lock, pay.
2. Plug L3 back in. Within about 30–60 s (merge check interval, set to 30 s), L3's log shows
   `LIFECYCLE MERGING` / `MERGED`, and then
   `AFTER SPLIT-BRAIN MERGE: listener re-registered, local DB caught up N tokens from the cluster`.
   Where both sides had a copy of a token, L1/L2 (the side L3 merges into) log `Split-brain merge <key>: ... keep ...`.
   L3 comes back with the majority's data, and its **Local DB copy** shows no `≠` markers.
3. "Higher version wins": L3 could not write while isolated (protection), so the majority's copy wins.
   Split-brain detection needs the heartbeat timeout, so a write on L3 in the first ~15 s after the pull may still go through.
   If it does, that write's higher version wins on merge. The unit test `HigherVersionMergePolicyTest` covers every tie case.

### h. Restart everything
1. Note a few tokens with status and version, and the highest token number of today.
2. Stop all three (Ctrl+C, or Safe shutdown on each).
3. Start them in a **different order**, for example L3, then L1, then L2.
4. When the second laptop joins, both log
   `RELOAD 20261223: loaded N tokens from local DB, applied A newer, ignored S stale, ...; counter[20261223]=X`.
5. Every token is back with its latest status and version. Create a new token: its number is X+1, with no duplicate number.

### i. Stale copy
1. Stop L3.
2. On L1/L2, create, lock, pay and issue a few tokens.
3. Start L3. Its log shows `ignored S stale`, because its old copies lost to the newer versions in the cluster,
   and `local DB caught up U tokens from the cluster`. Its **Local DB copy** shows no `≠` markers afterwards.

## 2. What each part of the page means

| Section | Shows |
|---|---|
| Header | This laptop's name, member count, coordinator (oldest member), cluster state, **cluster safe** (every partition has an in-sync backup; safe to stop a laptop), **writes allowed** (split-brain protection), clock warning, last reload summary. |
| Members | Every member with node name, address, UUID, flags, and how many `tokens` entries it **owns** (primary copy) and **backs up**. Bars show the spread; watch them move when a laptop joins or leaves. Counts show `?` while that member is below min-members. |
| Create token / Test panel | Create with 1–3 lines (totals calculated on the server). Seed, race lock, force release (supervisor), invoice no for Pay, safe shutdown. |
| Cluster data | Every token: status badge, version, current **owner** laptop and partition, lock, invoice, last change. Rows changed in the last 5 s are highlighted. Buttons run the entry processors; the result (or the refusal reason) appears above the table. |
| Local DB copy | This laptop's H2 rows. `≠` marks a row whose version differs from the cluster's (normal for a moment, or on a stale laptop before catch-up). |
| Event log | The last 50 actions and results from this page, plus member joined/left notes. |

## 3. How it works

### All changes are entry processors
`LockProcessor`, `ReleaseProcessor`, `MarkPaidProcessor`, `MarkIssuedProcessor`, `VoidProcessor`,
`MergeIfNewerProcessor`, `NextNumberProcessor`, `SetIfHigherProcessor`.

- A processor runs **on the partition owner**, one at a time per key. That is why two laptops can never both lock a token.
  With `get → change → put`, both could read WAITING_PAYMENT and both win.
- Every real change does `version + 1` and sets `lastChangedByNode/At`. These are set centrally in `TokenChangeProcessor.commit`.
- **Safe to run twice.** Hazelcast runs the processor again on the backup, and retries it on the new owner if a member dies mid call.
  The timestamp is therefore passed in by the caller, not read inside the processor. Repeats return `ok, changed=false`:
  - lock by the same node,
  - release of a released token,
  - pay with the same invoice,
  - issue or void where node + timestamp show it is a retry of the same call.

  A **new** second issue is refused.
- **Create** takes the next number from `token-counters[yyyyMMdd]`, where the date comes from **cluster time**, then calls `putIfAbsent`.
  If the key exists, it takes the next number and never overwrites. Each create carries a `createRequestId`,
  so a `putIfAbsent` that Hazelcast retried recognises its own token instead of creating a second one.

### Persistence without Enterprise
- The maps are opened on first use (`TokenMaps`), not at startup. Opening a map builds its indexes, which Hazelcast counts as a write.
  A laptop that starts alone, below min-members, would otherwise fail to start.
- An entry listener on every member (`addEntryListener(listener, includeValue=true)`) receives **all** add, update and merge events.
  It saves a token to the local H2 table `t_token` only if the version is higher.
  Saves run on a single writer thread, never on Hazelcast's event thread, and one writer means an older version can never overwrite a newer one.
- On startup the reloader waits for the minimum member count, then registers that listener and publishes today's local tokens
  with `MergeIfNewerProcessor`. This is not a plain `put`, because a laptop that was off has stale copies and a put would roll tokens back.
  It then raises the day counter with `SetIfHigherProcessor`, and pulls every cluster token into its own H2 (catch-up).
- After a split brain heals (lifecycle `MERGED`), the laptop re-registers its listener and runs the same catch-up.
  The data it receives in a merge arrives by partition migration, which fires no entry events.
- `HigherVersionMergePolicy` applies the same "newer" rule (`TokenOrder`) when a split brain heals.
  `HigherCounterMergePolicy` keeps the higher day counter.

### Serialization choice
`Token` and the processors use **Java `Serializable`**:
- Processors must be serialisable anyway.
- Nothing needs registering.
- Indexes and predicates on `status` and `invoiceNo` work through reflection.

**Compact** serialization would be faster and smaller, could query fields without deserialising, and supports schema evolution.
For a PoC with a few hundred tokens a day, Java serialization keeps the code smallest.
Moving to Compact later is local to the model classes. All laptops must still run the same build, as they must now.

### Known limits (PoC)
- During the heartbeat timeout after a cable pull, the isolated laptop does not yet know it is alone,
  so split-brain protection cannot block it in that window. This is how Hazelcast's protection works.
- If a laptop with an old H2 file creates tokens **before** the other laptops rejoin after a full restart,
  a token number can collide with one stored only on an absent laptop.
  The reload then logs a `conflict` and keeps the cluster's token rather than overwriting it.
  Start all laptops (or at least the last ones that were running) before creating tokens.
- Tokens of earlier days stay in memory until restart. Only today's tokens are re-published on reload.
