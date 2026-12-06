# WiFi Pulse — Google Play 商店上架完整規劃（2026 版）

這份指南針對本專案（`com.wifipulse.analyzer`）整理從技術準備、權限合規、封閉測試到正式上架 Google Play 的完整步驟與檢查清單。

---

## 階段一：技術與專案上架前改造（必須完成）

| 項目 | 目前狀態 | 上架必改事項 |
|---|---|---|
| **Target API Level** | `compileSdk = 35` / `targetSdk = 35` | **2026 年 8 月 31 日起，Google Play 新 App 強制要求 `targetSdk = 36`（Android 16）以上**。需更新 [app/build.gradle.kts](app/build.gradle.kts) 為 `compileSdk = 36`、`targetSdk = 36`。 |
| **Application ID** | `com.wifipulse.analyzer` | 建議改為您專屬網域反寫（例如 `com.yourname.wifipulse`），一旦上架後 **永遠無法更改**。 |
| **App 圖示（Adaptive Icon）** | 尚未建立 | 需提供 `ic_launcher` 與 `ic_launcher_round`（Android Adaptive Icon 前景 + 背景圖層），以及 Play 商店用 **512 × 512 px PNG**（32-bit，無透明度）。 |
| **Release 混淆與瘦身** | `isMinifyEnabled = false` | 上架建議開啟 `isMinifyEnabled = true` 與 `isShrinkResources = true`，並補齊 [proguard-rules.pro](app/proguard-rules.pro) 以縮小 AAB 體積並保護程式碼。 |
| **簽章與打包格式（AAB）** | 尚未設定 Keystore | Google Play 強制上傳 **Android App Bundle（`.aab`）**，不可上傳 `.apk`。需建立 Upload Keystore（`.jks`）並啟用 **Play App Signing**。 |
| **權限合規檢查** | 已宣告 `ACCESS_FINE_LOCATION` 與 `NEARBY_WIFI_DEVICES` | 本專案**沒有**宣告 `ACCESS_BACKGROUND_LOCATION`（背景定位），這點非常好，可避免最嚴格的背景定位審查。請維持僅在前景掃描。 |

---

## 階段二：隱私權政策與 Wi-Fi 權限審查重點（高退件風險區）

Wi-Fi 掃描類 App 因為使用到 `ACCESS_FINE_LOCATION`，是 Google Play 審查的重點對象，務必提前準備好以下三項：

1. **公開的隱私權政策網址（Privacy Policy URL）**
   - 可免費託管在 GitHub Pages / Notion / 個人網站。
   - 內容須明確說明：
     - 為何需要精確位置權限（Android 系統讀取 `WifiManager.getScanResults()` 的必要條件）。
     - 所有 Wi-Fi SSID/BSSID/訊號強度資料**僅於使用者裝置本機即時運算，不會收集、儲存或上傳至任何伺服器**。
     - 聯絡信箱（與 Play Console 開發者信箱一致）。
2. **資料安全性表單（Data Safety Form）**
   - 若 App 完全無廣告、無分析 SDK（如 Firebase Analytics / AdMob）、無後端上傳：
     - 可填寫「**本應用程式不會收集或分享任何使用者資料**」。
   - 若未來加入 AdMob 或 Crashlytics，則必須據實申報裝置 ID / 診斷資料。
3. **App 內顯著揭露（Prominent Disclosure）**
   - 本專案已在 [ExpressiveComponents.kt](app/src/main/java/com/wifipulse/analyzer/ui/components/ExpressiveComponents.kt) 的 `PermissionPromptCard` 實作權限說明卡，清楚告知「為何需要位置權限且僅於本機分析」，符合 Google Play 的揭露規範。

---

## 階段三：商店資訊與視覺素材準備

在 Play Console 填寫商店頁面（Store Listing）需準備：

- **應用程式名稱**：最多 30 字元（例：`WiFi Pulse - Wi-Fi 訊號與頻道分析`）
- **簡短說明**：最多 80 字元（強調 2.4 / 5 / 6 GHz、頻道壅塞圖、最佳頻道推薦）
- **完整說明**：最多 4000 字元（條列功能、FCC 頻道支援、M3E 設計、說明不收集位置資料）
- **應用程式圖示**：512 × 512 px PNG（≤ 1 MB）
- **置頂圖片（Feature Graphic）**：1024 × 500 px PNG/JPG（≤ 15 MB）
- **手機截圖**：至少 2 張（建議 4–6 張，16:9 或 9:16），分別展示：
  1. 頻道壅塞度拋物線圖（2.4 / 5 / 6 GHz）
  2. 最佳頻道智慧推薦 Hero 卡片
  3. 60 秒即時訊號趨勢圖
  4. 目前連線詳情與基地台列表
- **內容分級（IARC 問卷）**：填寫問卷（工具類通常為「全年齡 / 3+」）
- **目標對象**：勾選 13 歲以上或 18 歲以上（避免誤勾兒童專區導致額外家庭政策審查）

---

## 階段四：Google Play Console 帳號與 14 天封閉測試流程

### 1. 註冊開發者帳號
- 前往 [Google Play Console](https://play.google.com/console) 註冊，一次性費用 **US$25**。
- **個人帳號** vs **組織（公司）帳號**：
  - **個人帳號（2023/11 後註冊）**：上架正式版前**強制**完成封閉測試。
  - **組織帳號**（需有 D-U-N-S 編號）：可免除 12 人封閉測試門檻。

### 2. 封閉測試（Closed Testing）— 個人帳號必經關卡
- 在 Play Console 建立「封閉測試（Closed Testing）」軌道並上傳簽署好的 `.aab`。
- **條件**：需有 **至少 12 位測試人員** 透過測試連結點選「加入測試（Opt-in）」，並**連續維持 14 天不中斷**。
- **建議**：找 **15–18 位** 親友或測試社群夥伴，避免中途有人退出導致人數掉到 12 人以下而重算 14 天；期間至少推送 1 次小更新並請測試者回饋意見。

### 3. 申請正式版（Production Access）與上架審查
- 滿 14 天後，在 Play Console 填寫「正式版存取申請表」（說明測試來源、收到的回饋、修正了什麼問題）。
- 申請通過後，將 `.aab` 發布至 **正式版（Production）**，等待 Google 審查（通常 1–7 天）通過即正式上架！

---

## 建議時程總覽（約 3–4 週）

```text
第 1 週：升級 targetSdk 36 + 設計 App Icon + 開啟 R8 混淆 + 打包簽署 AAB + 架設隱私權頁面
第 2–3 週：註冊 Play Console → 上傳封閉測試 AAB → 招募 15+ 測試者連續測試 14 天
第 4 週：填寫正式版申請 → 準備商店截圖與文案 → 送出正式版審查 → 上架！
```
