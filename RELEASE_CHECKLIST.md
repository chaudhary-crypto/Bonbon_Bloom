# Bonbon Bloom — Google Play Production Release Checklist

**Application Title:** Bonbon Bloom  
**Package Identifier:** `com.aistudio.bonbonbloom.qyjzvw`  
**Release Version:** `12.11.33` (Version Code: `121133`)  
**Target SDK:** API 36 (Android 16) | **Min SDK:** API 24 (Android 7.0)

---

## Phase 1: Automated Codebase, Security & Compliance Checks (Completed)
- [x] **SDK & Play Policy Compliance:** `compileSdk 36`, `targetSdk 36`, `minSdk 24`, minimal permissions only (`INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, `VIBRATE`, `AD_ID`), no broad storage permissions, no dynamic code loading.
- [x] **Android 15/16 Edge-to-Edge:** `enableEdgeToEdge(dark(TRANSPARENT), dark(TRANSPARENT))` invoked before `super.onCreate()`, `windowSoftInputMode="adjustResize"`, `decorFitsSystemWindows = false` on full-width dialogs, `safeDrawingPadding()` & `displayCutoutPadding()`, and R8 preservation of `EdgeToEdge` & `SystemBarStyle` verified in DEX.
- [x] **Google Play Sign-In:** Play App Signing SHA-1 (`F5:27:20:F3:DF:27:A4:65:63:D9:DC:EF:78:41:E6:E4:07:64:EF:4D`), Upload Key SHA-1, and Debug SHA-1 all registered in Firebase; `<queries>` for Custom Tabs declared; Activity `onResume` OAuth recovery active; release reCAPTCHA App Check blocker removed.
- [x] **Production AdMob & UMP Consent:** Release builds ship live production AdMob App ID (`ca-app-pub-9950623744691218~4994758991`) and production unit IDs matching `app-ads.txt`; debug builds stay on safe Google test IDs; UMP consent runs before ad requests; interstitials capped ($\ge 120$s cooldown, exempt on levels 1–10, suppressed during animations).
- [x] **Google Play Billing 8.x:** Subscription (`vip_weekly`, `vip_monthly`), `remove_ads`, and consumables configured with persistent token deduplication and startup entitlement restore.
- [x] **Zero-Trust Firestore & Anti-Cheat:** Hardened `firestore.rules` deployed and verified; Room v10 non-destructive migrations with durable `login_history`; HMAC-SHA256 local tamper protection and strict owner-only admin gate.
- [x] **Account Deletion & Privacy:** In-app **Settings > Delete My Data** and web portal (`https://chaudhary-crypto.github.io/Bonbon_Bloom/delete-account.html`) active.
- [x] **Release Packaging:** Signed APK & Play Console AAB built with R8 minification, embedded `proguard.map`, and 8 embedded native debug symbol tables.

---

## Phase 2: Google Play Console Actions (Your Final Publish Steps)
- [ ] Log in to [Google Play Console](https://play.google.com/console) for `com.aistudio.bonbonbloom.qyjzvw`.
- [ ] Upload `BonbonBloom-release.aab` (Version `12.11.33`, Build `121133`) to **Production** (or **Closed Testing** first for a final smoke check).
- [ ] Confirm **Store Listing** URLs point to:
  - Privacy Policy: `https://chaudhary-crypto.github.io/Bonbon_Bloom/privacy.html`
  - Account Deletion: `https://chaudhary-crypto.github.io/Bonbon_Bloom/delete-account.html`
- [ ] Confirm all In-App Products & Subscriptions (`vip_weekly`, `vip_monthly`, `remove_ads`, coin/gem packs) are marked **Active** in Play Console > Monetize.
- [ ] In **Google AdMob Console**, link **Bonbon Bloom** to the live Play Store listing and verify `app-ads.txt` (`pub-9950623744691218`).
- [ ] Submit release for Google Play review.
