# Bonbon Bloom — Release Changelog

All notable changes to the Bonbon Bloom mobile application and backend services are documented in this file.

---

## [12.11.36] (Version Code: 121136) - 2026-12-14

### Google Play Production Launch Release — Full Audit, Billing Entitlement Resilience & Booster Telemetry Fix
- **Play Billing Entitlement Resilience (`PlayBillingManager`)**: Seeded `hasRemovedAds` and `isVipActive` immediately from the signed local Room profile on startup so offline launches of Remove Ads / VIP buyers never show stray ads, and guarded `queryAndRestorePurchases()` so transient Play Store/network failures never wipe active entitlements.
- **Complete Booster Telemetry & Audio Feedback (`GameViewModel`)**: Wired instant boosters (`ExtraMoves`, `Shuffle`, `CosmicBlast`) to record usage in `SmartGameIntelligenceEngine`, dismiss active booster hints, and play booster sound effects consistently with targeted boosters.
- **Gradle Wrapper Alignment (`gradle-wrapper.properties`)**: Aligned wrapper to Gradle 9.3.1 matching AGP 9.1.1 for clean reproducible builds.
- **Full Production Release Verification**: Verified all 90/90 pure-JVM unit & regression tests across 8 suites, live Production AdMob App ID (`ca-app-pub-9950623744691218~4994758991`), Play Policy compliance, Sentry crash/ANR/NDK integration, and signed Release APK (10.48 MB) + Play Store AAB (17.40 MB) with embedded R8 ProGuard map and 16 native debug symbol tables.

---

## [12.11.35] (Version Code: 121135) - 2026-12-06

### Sentry Crash Monitoring, Exact Relogin Wallet Persistence, Test Ads Fix & Smart Match-3 Engine V2.5
- **Sentry Crash, ANR & NDK Device Monitoring (`com.example.monitoring.SentryCrashReporter`, `io.sentry:sentry-android:8.14.0`)**: Captures uncaught Java/Kotlin crashes, 5-second ANR freezes, native NDK crashes, and crash-free session telemetry across all Android devices with manufacturer/model/API/ABI/RAM tier tags and navigation/gameplay breadcrumbs. Privacy-scrubbed via `beforeSend` (zero raw emails, IPs, or auth/purchase tokens) and configured via `SENTRY_DSN` in AI Studio Secrets (`.env.example`), with owner/admin diagnostic verification buttons in `AdminConsoleDialog` & `SettingsDialog`.
- **Exact Relogin Wallet Persistence (`WalletReconciliationPolicy`, `CloudSyncManager`, `UserRepository`)**: Replaced `maxOf` wallet merges on consumable balances (`coins`, `diamonds`, `piggyBankCoins`, all 6 boosters, `freeLuckySpinsCount`, `lives`) with strict same-account Last-Write-Wins reconciliation; synced spent boosters immediately to Firestore; stamped local wallet mutation timestamps; prevented post-logout Guest starter balances from bleeding into returning accounts while keeping `highestUnlockedLevel` monotonic.
- **Reliable Test Ads Initialization & Recovery (`ConsentManager`, `AdManager`, `BannerAdView`, `MainActivity`, `SettingsDialog`)**: Configured `RequestConfiguration` test device IDs (`AdRequest.DEVICE_ID_EMULATOR` + custom IDs), synchronized `MobileAds.initialize()` completion before preloading banners/interstitials/rewarded ads, added exponential retry backoff (3s–24s), fixed `_isRewardedReady` fallback tracking, added 12s watchdog timeout on on-demand interstitials, and added live Ad Readiness + Reload controls in Admin Settings.
- **Smart Match-3 Engine V2.5 (`SmartMatch3Algorithms.kt`, `BoardQualityValidator`, `GameEngine`, `GameViewModel`, `SmartGameIntelligenceEngine`)**: Added 5 tactical Match-3 algorithms (`SmartMoveHintAnalyzer`, `DynamicColorDistributionBalancer`, `SmartShuffleOptimizer`, `CascadeComboMomentumEngine`, `StuckPlayerDetector`), upgraded pre-display candidate pool to 14 with bounded relief sculpting, deferred booster recommendation evaluation until cascades settle into `GameState.Idle`, and wired live active board validation + V2.5 telemetry into `SmartDebugPanelDialog`.
- **Verification**: 90/90 pure-JVM unit & integration tests passing across 8 suites (`SentryCrashReporterTest` 3/3 + `WalletTestAdsAndSmartMatch3V25Test` 12/12 + 6 existing suites 75/75), verified signed Release APK (10.48 MB) & AAB (17.41 MB) with embedded `proguard.map` and 16 native debug symbol tables.

---

## [12.11.34] (Version Code: 121134) - 2026-11-28

### Smart Match-3 Engine V2.0 Upgrade (Non-Destructive Additive Architecture)
- **SmartGameIntelligenceEngine (`com.example.intelligence.*`)**: Independent local intelligence layer integrated with the existing `GameEngine`, `GameViewModel`, `GameScreen`, `HomeViewModel`, `HomeScreen`, and `MainActivity` while preserving all 1,000 levels, Room v10 saves, Firebase OAuth/Firestore, live AdMob IDs, Play Billing 8, and signing configs.
- **Deterministic Local Player Value & Churn Prediction (`PlayerValuePredictor`)**: Explainable 0–100 `valueScore` and `churnRisk` across 6 player segments (`NEW_PLAYER`, `CASUAL_PLAYER`, `ENGAGED_PLAYER`, `HIGH_VALUE_PLAYER`, `AT_RISK_PLAYER`, `RETURNING_PLAYER`), strictly country/device neutral, zero ad-refusal penalty, safe against missing/NaN/negative inputs, zero external AI API dependencies.
- **Fair Adaptive Difficulty (`FairDifficultyManager`, `AdaptiveMoveEngine`, `DifficultyMemoryEngine`)**: 2+ consecutive failures grant bounded +15% easy-match target and +1 extra move (reset on win); 3+ consecutive wins gently reduce easy-match target by -10% (onboarding protected & consecutive-hard-board damped); short sessions (<3 min) ease the first eligible level while preserving original level objectives.
- **Pre-Display Board Quality Validation (`BoardQualityValidator`, `PredictiveBoardEngine`, `BoardPatternDiversity`, `LevelRecoveryEngine`)**: Seeded candidate validation verifying grid integrity, legal moves, objective feasibility, zero accidental starting matches, deadlock prevention with bounded retries + guaranteed safe fallback, pattern diversity hashing, and genuine legal match-4 recovery preparation without altering displayed boards.
- **Smart Ad Timing & 5-Condition Revive Gate (`SmartAdController`, `AdFatigueProtection`)**: Enforced win-only interstitials (removed post-fail interstitial trigger in `GameScreen.kt`), blocked interruptions during animations/reward collection, gated Out-of-Moves Revive behind all 5 strict criteria (1 move away, `churnRisk > 70`, valid rewarded ad ready, legitimate extra-move revive supported, within limits), and persisted 3-level cooldown after 2 consecutive revive declines.
- **Session Intelligence, Comeback Rewards, Booster Hints & Anti-Frustration (`SessionIntelligence`, `ComebackIntelligence`, `BoosterRecommendationEngine`, `MidLevelQuitDetector`, `AntiFrustrationEngine`, `RewardBalancer`, `RewardIntegrityEngine`)**: 24h free booster, 3d comeback opportunity, and 7d optional welcome-back reward with atomic one-time claims and forward-clock rollback protection; optional non-intrusive booster hints ONLY when failure probability > 80% for owned boosters only (never auto-consumes or auto-purchases); 3 mid-level quits arm genuine match-4 recovery; daily free booster cap and production debug-reward block.
- **Developer-Only Debug Panel (`SmartIntelligenceOverlays.kt`)**: Triple-D keyboard activation (3× `D` within 2s) plus developer-only touch access inside `AdminConsoleDialog` / `BuildConfig.DEBUG` Settings; strictly blocked for regular Play Store production users.
- **Verification**: 76/76 offline unit & integration tests passing (`SmartGameIntelligenceV2Test` 20/20 + 5 existing regression suites 56/56), 0 Kotlin compiler warnings, verified signed Release APK (7.52 MB) & AAB (14.76 MB) with embedded `proguard.map` and 8 native debug symbol tables.

---

## [12.11.33] (Version Code: 121133) - 2026-11-23

### Google Play Production Launch Readiness
- **Live Production AdMob in Release Builds**: Restored default production AdMob App ID (`ca-app-pub-9950623744691218~4994758991`) and production Banner/Interstitial/Rewarded ad unit IDs in release builds (matching `app-ads.txt`), while keeping debug builds safely on Google sample test IDs. Fixed `AdManager` live-unit fallback and hid the test-ad toggle in production builds.
- **Google Play Store Sign-In Permanently Fixed**: Registered Google Play App Signing SHA-1 (`F5:27:20:F3:DF:27:A4:65:63:D9:DC:EF:78:41:E6:E4:07:64:EF:4D`) alongside Upload Key and Debug Key SHA-1s in Firebase; removed release reCAPTCHA App Check blocker; added Android 11+ `<queries>` for Chrome Custom Tabs, `onResume` OAuth recovery, and automatic error/loading dismissal in both Player Account and Top Players dialogs.
- **Android 15/16 Edge-to-Edge Compliance**: Invoked `enableEdgeToEdge` with transparent dark `SystemBarStyle` before `super.onCreate()`, added `windowSoftInputMode="adjustResize"`, removed focus-stealing immersive chrome hiding, updated full-width dialogs with `decorFitsSystemWindows = false` + `safeDrawingPadding()`, added `displayCutoutPadding()` on World Map HUD, and preserved `EdgeToEdge` & `SystemBarStyle` through R8.
- **Core Gameplay, Lives, Database & Security Polish**: Atomic 1-heart deduction & 30-minute recharge timer, simplified candy-icon color targets with green checkmarks, animated 3D Candy Kingdom Roadmap, Room v10 non-destructive migrations with durable `login_history`, HMAC-SHA256 tamper protection, hardened `firestore.rules`, and zero-warning Kotlin compilation.

---

## [12.11.16] (Version Code: 121116) - 2026-11-03

### Critical AdMob Remediation & Google UMP Compliance
- **Consent Initialization Lifecycle**: Removed premature `MobileAds.initialize()` from `GameApplication.onCreate()`. Initialization now strictly occurs after Google UMP consent evaluation in `MainActivity.kt`.
- **UMP Evaluation Hardening**: Default consent state in `ConsentManager.kt` is strictly `canRequestAds = false` until consent status has been evaluated by the UMP SDK. Added `AtomicBoolean` guards preventing duplicate initialization across Android activity recreation cycles.
- **Privacy Options in Settings**: Added `ConsentManager.showPrivacyOptionsForm(activity)` trigger within `SettingsDialog.kt` to allow users in the EEA, UK, and Switzerland to review or revoke their ad consent preferences at any time.
- **Elimination of Interstitial Policy Bypasses**: Permanently removed all `force = true` parameters from `AdManager.kt`, `GameScreen.kt`, and `SettingsDialog.kt`. Interstitial ads now obey a strict, centralized display policy:
  - Tutorial levels (Levels 1–10) are permanently exempt from interstitial ads.
  - Interstitial cooldown enforced at a minimum of 120 seconds, persisted in `SharedPreferences` (`bonbon_ad_prefs`).
  - Minimum of 3 successfully completed levels required between interstitial presentations, persisted in `bonbon_ad_prefs`.
  - Immediate suppression during board cascades and candy match animations (`isBoardAnimating == true`).
  - Debounce window: interstitial ads will not trigger within 2.0 seconds of player UI touch events.
  - Concurrency lock (`isFullScreenAdShowing`) prevents overlapping full-screen ad requests.
  - Active `remove_ads` or `vip_monthly` entitlements immediately suppress all banner and interstitial ads.
- **Rewarded Ad Security & SSV**:
  - Implemented AdMob Server-Side Verification (SSV) options (`ServerSideVerificationOptions`) passing authenticated Firebase user UID and unique cryptographically secure transaction IDs (`UUID.randomUUID()`).
  - Added atomic one-time reward processing with `AtomicBoolean` in `AdManager.kt` and persistent transaction deduplication set (`KEY_PROCESSED_REWARDS`) preventing replay or double-claim attacks.
  - Overload resolution for `showRewarded` hardened to avoid ambiguity between single-argument and zero-argument callback signatures.
- **Configuration & Separation of Environments**:
  - Configured `app/build.gradle.kts` with strict build flavor separation:
    - `debug`: Uses official Google AdMob test IDs (`ca-app-pub-3940256099942544/...`).
    - `release`: Validates real AdMob format via regex (`ca-app-pub-\d{16}~\d{10}`) and fails the build if production IDs are missing or configured as sample test IDs (with opt-in `ALLOW_TEST_ADS_IN_RELEASE=true` for CI validation).
  - Cleaned `app-ads.txt` and `public/app-ads.txt` by removing placeholder publisher IDs and specifying the standardized direct seller authorization format: `google.com, pub-################, DIRECT, f08c47fec0942fa0`.

---

### Zero-Trust Cloud Architecture & Firestore Security
- **Immutable Player Balances on Client**: Updated `firestore.rules` to prevent client-side modifications to privileged fields (`coins`, `diamonds`, `isVipSubscribed`, `vipExpiryTimestamp`, `hasRemovedAds`, `isAdmin`).
- **Monotonic Progression Enforcement**: Level progress updates from clients can only advance monotonically (`highestUnlockedLevel <= 1000 && request.resource.data.highestUnlockedLevel >= resource.data.highestUnlockedLevel`).
- **Append-Only Auditing Subcollections**: Added `/purchases/{purchaseId}` and `/reward_requests/{requestId}` subcollections restricted to append-only mode for verified transaction history. Added `/ledger/{entry}` subcollection readable only by user and writable only by Firebase Admin/Cloud Functions backend.
- **Firebase Cloud Functions Backend (`functions/`)**:
  - Implemented `verifyGooglePlayPurchase`: Validates Google Play Billing purchase tokens, checks for duplicate orders in `/ledger`, and safely credits currency and entitlements.
  - Implemented `verifyAdMobSSV`: Validates AdMob SSV callbacks with public key cryptographic signature verification and idempotent reward delivery.
  - Implemented `processAccountDeletion` and `onWebDeletionRequestCreated`: Automates complete cascade deletion of user records, ledger entries, purchase records, and authentication identities.

---

### Google Play Billing Robustness & Replay Prevention
- **Persistent Token Deduplication**: Replaced in-memory purchase token caching in `PlayBillingManager.kt` with persistent `SharedPreferences` storage (`KEY_PROCESSED_TOKENS`), preventing replay attacks across app restarts.
- **Two-Phase Crash-Resilient Consumption**: Added pending purchase staging (`KEY_PENDING_PURCHASES`). In-app currency items are committed to local profile balances before calling `consumeAsync`, with pending recoveries triggered on app launch.
- **Subscription Entitlement Revocation**: Added explicit check in `queryAndRestorePurchases()`. When active subscription queries return without an active `vip_monthly` token, local VIP status is immediately revoked.

---

### Account Deletion & Privacy Compliance
- **Atomic Two-Phase Local/Cloud Deletion**: Updated `UserRepository.deleteAccount()` to execute remote Firestore profile deletion before wiping local Room database records. If cloud deletion fails, local state is preserved and the player is notified.
- **Compliant Public Web Deletion Portal**: Updated `public/delete-account.html` and `docs/delete-account.html` to dispatch verified deletion requests to Firestore (`/account_deletion_requests`) with tracking IDs (`DEL-...`), accompanied by verified email fallback.
- **Data Backup & Extraction Rules**: Updated `data_extraction_rules.xml` and `backup_rules.xml` to exclude transient ad state (`bonbon_ad_prefs.xml`) while protecting player database records (`crush_candy_db`).

---

### Multi-Store Publishing & Build Automation
- **Unified Release Packaging**:
  - Generated and validated signed production Google Play App Bundle: `app/build/outputs/bundle/release/BonbonBloom-release.aab` (20 MB).
  - Generated and validated signed universal APK: `BonbonBloom.apk` / `public/BonbonBloom.apk` (21 MB).
- **Security Untracking**: Keystore files (`*.jks`, `*.keystore`) permanently excluded from Git index and configured for CI/CD via GitHub Secrets (`KEYSTORE_BASE64`).
- **Official Domain Alignment**: Standardized official developer domain `https://www.earnvero.app`, verified live endpoints (`/privacy`, `/terms`, `/delete-account`, `/ads.txt`), and updated BuildConfig URLs.
- **Backend Purchase Trigger**: Added `onPurchaseCreated` background Firestore trigger in `functions/src/index.ts` to automatically validate purchase tokens and credit server-authoritative balances.
- **100% Game Preservation**: All 1,000 levels, matching physics, special candy combos, animations, audio, and player profiles verified 100% intact.
