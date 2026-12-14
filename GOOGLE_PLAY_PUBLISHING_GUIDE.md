# Bonbon Bloom — Google Play Console Publishing Guide

**Application Title:** Bonbon Bloom  
**Package Identifier:** `com.aistudio.bonbonbloom.qyjzvw`  
**Version:** `12.11.35` (Version Code: `121135`)  
**Compile SDK:** 36 | **Target SDK:** 36 | **Min SDK:** 24  
**Artifact Format:** Signed Android App Bundle (`.aab`) with embedded R8 deobfuscation map & 16 native debug symbol files  
**Public Download Portal:** `public/index.html` (`BonbonBloom-release.aab` & `BonbonBloom.apk`)  
**Legal & Policy Hub:** `https://chaudhary-crypto.github.io/Bonbon_Bloom/`  
**Public Support Contact:** `support@earnvero.app`

---

## 1. Release Track Upload (Production / Closed Testing)

1. Open [Google Play Console](https://play.google.com/console) and select **Bonbon Bloom** (`com.aistudio.bonbonbloom.qyjzvw`).
2. Go to **Test and release > Production** (or **Testing > Closed testing**).
3. Click **Create new release**.
4. Upload the signed App Bundle: `BonbonBloom-release.aab` (Version `12.11.35`, Build `121135`).
   - R8 deobfuscation mapping (`proguard.map`) and 16 native debug symbols are embedded automatically inside the AAB.
5. Paste the Release Notes:
   ```text
   Version 12.11.35 (Smart Match-3 Engine V2.5 & Stability Upgrade):
   - Added real-time Sentry crash, ANR freeze, and native device diagnostics for faster cross-device stability fixes.
   - Fixed relogin wallet sync so your exact remaining coins, diamonds, and boosters are always preserved accurately across sign-outs and devices.
   - Upgraded Smart Match-3 Engine V2.5 with smarter move hints, anti-starvation refill balancing, optimized shuffles, and cascade momentum tracking.
   - Improved AdMob ad loading reliability with automatic recovery and smoother performance across all Android devices.
   ```

---

## 2. Store Listing Metadata (Google Play Policy Compliant)

- **App Title:** `Bonbon Bloom` *(12 / 30 characters — no emojis, no ALL CAPS, no buzzwords)*
- **Short Description:** `Match delicious bonbons, blast juicy bloom combos & explore 1,000 sweet worlds!` *(79 / 80 characters)*
- **Category:** Games > Puzzle
- **Content Rating:** PEGI 3 / ESRB Everyone / IARC Everyone (General Audience 13+)
- **Developer Contact Email:** `support@earnvero.app`
- **Privacy Policy URL:** `https://chaudhary-crypto.github.io/Bonbon_Bloom/privacy.html`
- **Terms of Service URL:** `https://chaudhary-crypto.github.io/Bonbon_Bloom/terms.html`
- **Account Deletion URL:** `https://chaudhary-crypto.github.io/Bonbon_Bloom/delete-account.html`

---

## 3. Data Safety & App Access Declarations

- **Does your app collect or share user data?** Yes.
- **Data Types:**
  - *Email Address & User ID:* Optional (Google Sign-In / Firebase Authentication for cloud saves & leaderboards). Encrypted in transit (TLS). Users can delete all data in-app (**Settings > Delete My Data**) or online via the Account Deletion URL.
  - *Purchase History:* Google Play Billing 8.x for coins, diamonds, Remove Ads, and VIP subscriptions.
  - *Device or Other IDs (Advertising ID):* Used by Google Mobile Ads SDK (AdMob) with Google UMP GDPR/EEA consent management.
- **App Access:** All gameplay features are accessible without special login credentials (fully playable in Guest Mode).

---

## 4. In-App Products & AdMob Verification

- **AdMob App ID (Release Build):** `ca-app-pub-9950623744691218~4994758991`
- **Authorized Seller (`app-ads.txt`):** `google.com, pub-9950623744691218, DIRECT, f08c47fec0942fa0`
- **Firebase Android OAuth Certificates Registered (All 3 Active):**
  - Google Play App Signing SHA-1: `F5:27:20:F3:DF:27:A4:65:63:D9:DC:EF:78:41:E6:E4:07:64:EF:4D`
  - Upload Keystore / Direct APK SHA-1: `0E:C8:79:CD:DA:4D:99:C7:64:C5:86:8C:86:8C:F9:7B:2A:25:D6:1B`
  - Debug Keystore SHA-1: `9F:21:47:46:FA:B6:6F:50:CC:AC:1B:F0:BF:D3:59:5B:8F:63:00:EB`
- **Active Play Billing SKUs:** `vip_weekly`, `vip_monthly`, `remove_ads`, `coins_500`, `coins_1500`, `coins_5000`, `gems_50`, `gems_150`, `gems_200`, `gems_500`, `gems_600`, `gems_1500`, `booster_starter_pack`.
