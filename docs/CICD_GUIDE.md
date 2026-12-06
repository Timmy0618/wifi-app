# CI/CD 與分支發布流程說明

本專案使用 **GitHub Actions** 搭配雙分支策略（`main` 開發、`release` 上線），自動完成單元測試、APK/AAB 編譯與 Google Play 發布。

---

## 分支策略

| 分支 | 用途 | 觸發的 Workflow | 產出 |
|---|---|---|---|
| `main` | 日常開發與整合分支（預設） | [ci.yml](../.github/workflows/ci.yml)（Push / PR） | 執行單元測試 + 產出 `wifi-pulse-debug-apk` Artifact |
| `release` | 正式上線分支 | [release.yml](../.github/workflows/release.yml)（Push / 手動觸發） | 執行單元測試 + 產出簽署版 `.aab` / `.apk` + 自動上傳 Google Play（可選） |

### 上線標準流程
1. 平時在 `main`（或從 `main` 開出的 feature branch 發 PR 回 `main`）開發，確認 **Android CI** 全綠燈。
2. 要準備上線時，更新 `app/build.gradle.kts` 中的 `versionCode`（每次上傳 Play 商店必須遞增）與 `versionName`。
3. 發一個 Pull Request 將 `main` 合併至 `release` 分支並 Merge（或本地合併後推至 `origin release`）。
4. `release` 分支收到變更後會自動觸發 **Android Release CD** 建置正式版 `.aab` 與 `.apk`。

---

## GitHub Secrets 設定（正式簽章與自動上架用）

前往 GitHub 倉庫的 **Settings → Secrets and variables → Actions → New repository secret** 新增以下 Secrets：

| Secret 名稱 | 說明 | 產生／取得方式 |
|---|---|---|
| `KEYSTORE_BASE64` | Upload Keystore（`.jks`）的 Base64 字串 | 在 Mac 執行 `base64 -i upload-keystore.jks \| pbcopy` 貼上 |
| `KEYSTORE_PASSWORD` | Keystore 密碼 | 建立 `.jks` 時設定的密碼 |
| `KEY_ALIAS` | Key 別名（例如 `upload`） | 建立 `.jks` 時的 `-alias` |
| `KEY_PASSWORD` | Key 密碼 | 建立 `.jks` 時設定的 Key 密碼 |
| `PLAY_STORE_SERVICE_ACCOUNT_JSON` | （選填）Google Play Developer API 服務帳戶 JSON 全文 | 於 Google Play Console → API 存取權建立 Service Account 並下載 JSON |

> **尚未設定 Secrets 前也會正常運作**：若尚未填入簽章或 Play Store Secrets，`release.yml` 仍會通過單元測試並產出未簽署的 Release `.aab` / `.apk` Artifact，方便先驗證流程。

---

## 快速建立 Upload Keystore 指令（本機執行一次即可）

```bash
keytool -genkey -v \
  -keystore app/upload-keystore.jks \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -alias upload
```

> 請妥善備份 `upload-keystore.jks` 與密碼（切勿提交至 Git，已加入 `.gitignore`）。
