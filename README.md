# LIME IME (Lightweight Input Method Editor)

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)

LIME 是一套以繁體中文輸入為核心的 Android 輸入法專案，採用 GPL 授權並持續開源維護。

Lime-sam-unkeepass 版本以 Android API 21 至 36 相容性、輸入法核心穩定性、內建語音輸入、Emoji 候選與資料庫管理流程為主要維護重點。

## 下載

### 最新版本

- 版本：v0.11
- APK：[release_remove-keepass.apk](https://github.com/SamLaio/limeime/releases/download/v0.11/release_remove-keepass.apk)

## 版本與相容性

- App 名稱：Lime-sam-unkeepass
- 最新套件名稱：tw.idv.sam.lime.unkeepass
- 目標 SDK：36
- 最低支援 SDK：21
- 與舊版 `net.toload.main.hd2026` 可並存安裝；會取代同套件名稱的 `tw.idv.sam.lime.unkeepass` 安裝

## 目前功能狀態

- 支援行列、三碼、倉頡、大易、注音、拼音、筆順五碼等 LIME 既有輸入法資料庫與自訂字根匯入。
- 更新行列10資料庫，並改用哈哈倉頡 `.limedb` 取代舊倉頡四資料庫。
- 匯入 `.limedb` 時會對齊來源與目標欄位，避免不同資料庫 schema 造成匯入失敗。
- 支援候選列 Emoji 按鈕、Emoji 搜尋與內建 Emoji 資料表。結束搜尋後會回到原本的鍵盤模式與符號頁。
- 使用實體鍵盤輸入時，可依設定自動隱藏軟鍵盤，點選候選列的鍵盤按鈕即可恢復。
- 密碼欄位會停用文字預測與自動完成。
- 支援 Lime-sam-unkeepass 鍵盤內建語音輸入；若未授權麥克風，仍可改用系統或 Google 語音輸入。
- 英文、URL 與電子郵件鍵盤支援連按兩下 Shift 鎖定大寫；按一下 Shift 可解除鎖定。
- 設定頁已改為新版導覽、資料庫管理流程與深色模式設計系統，並集中管理主要界面文字資源。

## 隱私與安全性

LIME 僅請求以下必要權限，不要求帳號存取或個人資料，不收集、不分享任何使用者資訊。

| 權限 | 用途 |
|------|------|
| `POST_NOTIFICATIONS` | 顯示下載進度、備份還原狀態等通知（Android 13+ 必須明確宣告） |
| `VIBRATE` | 按鍵時提供觸覺震動回饋 |
| `INTERNET` | 從伺服器下載使用者選擇的輸入法碼表 |
| `ACCESS_NETWORK_STATE` | 下載前檢查網路是否可用，避免無效連線嘗試 |
| `RECORD_AUDIO` | 使用 Lime-sam-unkeepass 鍵盤內建語音輸入時存取麥克風；若不使用可不授權 |

## 重要使用說明

### 新增輸入法與鍵盤位置（0.11）

- 在「新增輸入法」選擇要安裝的字根，包含行列 30、三碼、倉頡與注音。從 [Lime-Sam 字庫](https://github.com/SamLaio/limeime-database)下載後，App 會先核對 SHA-256 再匯入。可從右上角選單開啟「字庫來源與授權」。三碼僅限免費非商業使用。
- 更新 App 會保留已安裝的碼表。如要更換版本，請先備份，再重新安裝該字根並選擇是否還原學習記錄。
- 在「單手與分離鍵盤」選擇直向靠左或靠右。點鍵盤旁的箭頭可恢復全寬。「數字鍵盤位置」可另外設定靠左、置中或靠右。

### 長按字母鍵編輯文字

在「喜好設定」→「輸入法行為」開啟「長按字母鍵編輯文字」。此功能預設關閉，開啟後短按仍會輸入字母，長按則執行下列動作，大小寫皆可。

| 長按 | 動作 |
| --- | --- |
| A | 全選目前欄位的文字（Ctrl+A） |
| C | 複製選取的文字（Ctrl+C） |
| V | 在游標位置貼上，或取代選取的文字（Ctrl+V） |

若要恢復原本的長按操作，請關閉此開關。部分 App 或密碼欄位會限制複製或貼上。

### 按鍵震動（Android 12 及以上）

Android 12 起，震動強度由系統統一控制，LIME 已於 Android 12 及以上版本移除震動強度設定。

按鍵震動無效時，請同時確認：
- **步驟一**：至手機系統設定開啟觸覺回饋開關，並調高震動強度
  - Pixel：設定 → 聲音與震動 → 震動與觸覺回饋
  - Samsung：設定 → 聲音和震動 → 震動強度 → 觸覺回饋
  - 小米：設定 → 聲音與震動 → 震動強度 → 觸控操作
  - OPPO：設定 → 聲音與震動 → 震動強度 → 觸控回饋
- **步驟二**：至 「喜好設定」的「鍵盤回饋」開啟「打字震動」

### 雲端備份與還原

最新版已移除內建的 Google Drive 及 Dropbox 備份還原功能，改由系統檔案選擇器處理儲存位置。

**備份：**
在 LIME 設定點擊「備份」→ 系統檔案選擇器開啟後，選擇儲存位置（本機資料夾或 Google Drive 等雲端服務）→ 確認儲存

**還原：**
在 LIME 設定點擊「還原」→ 系統檔案選擇器開啟後，找到並選取備份 `.zip` 檔案（本機或雲端皆可）→ 確認還原

### 內建語音輸入

Lime-sam-unkeepass 鍵盤可直接使用內建語音輸入。第一次使用時請在設定頁允許麥克風權限；若略過或拒絕授權，仍可改用系統已安裝的語音輸入服務。

## 問題回報

若你遇到使用問題，請優先透過 GitHub Issue 回報，並盡量提供以下資訊：

- 裝置品牌與型號（例如：Samsung Galaxy S23）
- Android 版本與 API 等級（例如：Android 14 / API 34）
- App 版本（例如：v0.11）
- 安裝來源（GitHub Release 或歷史版本 APK）
- 問題發生步驟與預期結果
- 實際結果與錯誤訊息（若有）

資訊越完整，越能加速問題重現與修正。

## Core Development Team

- Jeremy Wu (jrywjwu@gmail.com)
- Julian Chen (netkidz@gmail.com)
- Art Hung (hosoyu@gmail.com)


