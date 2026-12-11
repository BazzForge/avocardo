# AvoCARDo History development and recovery

## Android device history

Open **History** in the navigation drawer. Device history starts only after you enable **Keep encrypted history on this device**. Select a date range and refresh. Then combine provider, device, content type and genre filters and refresh again. Weeks begin on Monday. Local dates use the phone or TV timezone. The chart covers the selected range. On Android the numeric list shows the latest 31 days; choose a shorter custom range to inspect earlier daily values. Genre labels can overlap, so genre totals can exceed total viewing duration.

The local history store keeps confirmed, advancing media-session intervals. Uncertain TiviMate overlay observations, pauses, seeks, large timing gaps and missing playback positions do not count. Current retention is bounded to 30 days and approximately 50,000 intervals. Under continuous playback the interval cap can shorten coverage. Disabling recording stops new intervals. **Clear device history** deletes the local rows without changing household statistics or the upload queue. Older rows are excluded from queries and pruned on a later write.

The payload, including title, provider and genre, is authenticated and encrypted with a dedicated Android Keystore AES-GCM key. Exact times and timing evidence are encrypted too. The database keeps an opaque row ID and a coarse UTC day index in Android app-private storage. Device history is excluded from portable settings and QR backups. This local store is independent of the existing optional MQTT journal, which still handles enrollment, queue acknowledgements and household accounting ownership. The two History views are separate totals, even when they describe some of the same viewing.

## Household History

Use the existing MQTT broker connection. In Android History select **Household via Home Assistant** and refresh. No separate credentials or QR codes. The integration serves bounded read-only requests at `avocardo/<device>/history/query/<nonce>` and non-retained replies at `avocardo/<device>/history/result/<nonce>`. The existing broker authentication and ACLs govern access; any permitted MQTT client can retrieve household totals and titles if title recording is enabled. For restricted accounts, permit the device's request and reply topics. Local encrypted history and offline accounting are unchanged.

## Optional Home Assistant dashboard

Open **Settings → Devices & services → AvoCARDo History → Configure**. Enable **Install AvoCARDo History dashboard** and optionally **Show dashboard in sidebar**. The integration registers its packaged local card and creates a native Lovelace dashboard at `/avocardo-history/history`. Install defaults off. Existing dashboard collisions are left untouched. Disabling installation removes only an unchanged, integration-owned dashboard; edited dashboards and viewing data are retained. The card resource is retained to avoid breaking other dashboards using it. YAML-managed resource installations must register `/avocardo-history-assets/history-0110.js` as a module before installation. Personal navigation changes and removal of the legacy Viewmetry dashboard are separate from the distributable integration.

## Recovery and acceptance

The v0.2.73 branch starts at the exact tagged Android v0.2.72 build. The branded integration comes from the recovered 0.1.8 package on `recovery/history-018-20261210`; the dashboard layout and create-only installation fixtures come from `review/optional-history-dashboard-20261210`. The separation of read-only authorization from journal upload follows `review/https-history-sync-20261210`. The optional dashboard uses native Lovelace configuration so it does not replace existing dashboard resources automatically.

Keep a copy of the existing Home Assistant config entry, its consistently backed-up SQLite database, and the dashboard configuration before attempting an upgrade. The branded database name is `avocardo_history_<entry_id>.sqlite`. Test the upgrade on a disposable clone and confirm the same entry ID, matching totals and title consent. The older Viewmetry-to-branded migration is a separate operation. Use the private branded migration fixture for rehearsal, and do not run two accounting integrations against the same device state in a live migration.

From the repository root, use `bash private-tests/history-dashboard/run-history-runtime.sh` for a disposable Home Assistant and MQTT acceptance test. Pass `--migration` to rehearse staging legacy data and preserving totals, consent and replay protection. The runner uses an isolated Docker network and fictional data. Run `node private-tests/history-dashboard/query-browser.cjs` with Playwright and Chromium installed to check responsive layout, filtering and the visual editor. Source-level Android validation uses `compileDebugJavaWithJavac`, `lintDebug`, `compileReleaseJavaWithJavac` and `lintRelease`, with release checks for both values of `avocardoPrivateEpg`.

Physical checks still need an existing signed installation and cover encryption key survival, TV D-pad/date fields, Android background restrictions, MQTT query access and end-to-end sync after a network interruption.

