# WiFi Pulse — Android Wi-Fi 頻道與訊號分析 App（Material 3 Expressive）

原生 Android（Kotlin + Jetpack Compose）Wi-Fi 訊號分析與最佳頻道推薦工具，採用 **Material 3 Expressive (M3E)** 設計語言打造，支援 **2.4 GHz / 5 GHz / 6 GHz** 分頻段即時偵測（FCC 規範）。

## 核心功能

1. **分頻段管理（2.4 GHz / 5 GHz / 6 GHz）**
   - 頂部 M3E 彈簧形變分段切換列（Connected Band Switcher），即時顯示各頻段偵測到的基地台數量。
   - 完整支援 FCC 頻道表：
     - **2.4 GHz**：Ch 1–11（優先標準不重疊頻道 1 / 6 / 11）
     - **5 GHz**：UNII-1 (36–48)、UNII-2A DFS (52–64)、UNII-2C DFS (100–144)、UNII-3 (149–165)
     - **6 GHz**：FCC PSC 優先掃描頻道（Ch 5–229）

2. **頻道壅塞度拋物線圖表（Channel Graph）**
   - 自繪 Compose `Canvas` 曲線圖，依各基地台實際頻寬（20 / 40 / 80 / 160 / 320 MHz）與訊號強度（dBm）繪製重疊分佈。
   - 綠色光帶標註當前頻段 #1 最佳推薦頻道，點選下方基地台標籤即可聚焦單一曲線。

3. **最佳頻道智慧推薦（Channel Recommendations）**
   - 透過 `ChannelAnalyzer` 計算同頻（Co-channel）與頻寬重疊／鄰頻干擾（ACI），並將 dBm 轉換為指數干擾權重進行 0–100 評分。
   - 支援「排除目前連線路由器」開關，避免將自己的基地台誤計為干擾源，並自動比對目前連線頻道與推薦頻道。

4. **即時訊號強度趨勢圖（Signal Trend）**
   - 滾動 60 秒平滑曲線圖（-100 至 -20 dBm），可自由勾選追蹤特定 Wi-Fi 基地台，方便走動量測家中收訊死角。

5. **目前連線詳情與基地台列表（Connection & AP List）**
   - 顯示目前連線 Wi-Fi 的 SSID、IPv4 位址、Tx/Rx 連線速率（Mbps）、Wi-Fi 世代標準（Wi-Fi 4 / 5 / 6 / 6E / 7）、頻段、頻道與頻寬。
   - 支援 SSID / BSSID / 頻道搜尋、排序（訊號強度 / 頻道 / 名稱）、加密方式與估算距離（FSPL）。

6. **內建模擬模式（Demo Mode）**
   - 點選右上角燒瓶圖示即可切換至模擬模式，產生 2.4 / 5 / 6 GHz 動態浮動 dBm 資料，方便在 Android Emulator 或未支援 6 GHz 的裝置上體驗所有圖表與推薦功能。

## Material 3 Expressive (M3E) 設計特色

- 使用 `androidx.compose.material3:material3:1.5.0` 的 `MaterialExpressiveTheme` 與 `MotionScheme.expressive()`。
- 大圓角有機形狀系統（`ExpressiveShapes`）、強調粗體數據字階（`ExpressiveTypography`）。
- 彈簧形變頻段切換按鈕（`ExpressiveBandSwitcher`）與懸浮膠囊導覽列（`ExpressiveFloatingNavBar`）。

## 專案結構

```text
app/src/main/java/com/wifipulse/analyzer/
├── MainActivity.kt                      # Edge-to-edge 入口與執行期權限請求
├── model/
│   ├── WifiBand.kt                      # 2.4 / 5 / 6 GHz FCC 頻道與頻率轉換
│   └── WifiModels.kt                    # AP、連線詳情、頻道評分、訊號取樣模型
├── domain/
│   └── ChannelAnalyzer.kt               # 重疊干擾與 dBm 權重評分演算法
├── data/
│   └── WifiScannerRepository.kt         # WifiManager / ConnectivityManager 掃描與模擬資料
└── ui/
    ├── WifiAnalyzerViewModel.kt         # StateFlow 狀態管理與定時輪詢
    ├── WifiPulseApp.kt                  # 主畫面骨架與 M3E Header / Floating Dock
    ├── theme/Theme.kt                   # MaterialExpressiveTheme 與訊號色票
    ├── components/
    │   ├── ExpressiveComponents.kt      # M3E 頻段切換器、懸浮導覽列、權限引導卡
    │   ├── ChannelGraphCanvas.kt        # 頻道拋物線重疊圖 Canvas
    │   └── SignalTrendCanvas.kt         # 即時 dBm 趨勢圖 Canvas
    └── screens/
        ├── ChannelGraphScreen.kt
        ├── RecommendationsScreen.kt
        ├── SignalTrendScreen.kt
        └── ApListScreen.kt
```

## 開啟與建置方式

1. 使用 **Android Studio（Ladybug / Meerkat 或更新版本，搭配 JDK 17 與 Android SDK 35）** 開啟此資料夾：`/Users/timmy0618/Code/wifi-app`
2. 等待 Gradle Sync 完成（會自動下載 Compose BOM `2026.11.00` 與 Material 3 `1.5.0`）。
3. 連接 Android 實機（Android 8.0 / API 26 以上）或模擬器，點擊 **Run** 即可啟動。
4. 執行單元測試：`./gradlew testDebugUnitTest`（或於 Android Studio 右鍵執行 `ChannelAnalyzerTest`）。

> **關於 Android Wi-Fi 掃描節流提示**：Android 9 以上預設限制前景 App 每 2 分鐘最多主動掃描 4 次。若需更頻繁的即時掃描，可至手機「設定 → 開發人員選項」關閉「Wi-Fi 掃描節流」。
