# LIME IME (Lightweight Input Method Editor)

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)

LIME 是一套以繁體中文輸入為核心的 Android 輸入法專案，採用 GPL 授權並持續開源維護。

Lime-Sam 版本以 Android API 21 至 36 相容性、輸入法核心穩定性、內建語音輸入、Emoji 候選、KeePass 與資料庫管理流程為主要維護重點。

## 下載

### 最新版本

- 版本：v0.11
- 主版：[release.apk](https://github.com/SamLaio/limeime/releases/download/v0.11/release.apk)
- 無 KeePass 版：[release_remove-keepass.apk](https://github.com/SamLaio/limeime/releases/download/v0.11/release_remove-keepass.apk)

## 版本與相容性

- App 名稱：Lime-Sam
- 最新套件名稱：tw.idv.sam.lime
- 目標 SDK：36
- 最低支援 SDK：21
- 同套件名稱可直接更新。主版與無 KeePass 版可以並存，兩版的資料與設定各自獨立。

## 目前功能狀態

- 支援行列、三碼、倉頡、大易、注音、拼音、筆順五碼等 LIME 既有輸入法資料庫與自訂字根匯入。
- 更新行列10資料庫，並改用哈哈倉頡 `.limedb` 取代舊倉頡四資料庫。
- 匯入 `.limedb` 時會對齊來源與目標欄位，避免不同資料庫 schema 造成匯入失敗。
- 支援候選列 Emoji 按鈕、Emoji 搜尋與內建 Emoji 資料表。結束搜尋後會回到原本的鍵盤模式與符號頁。
- 支援 Lime-Sam 鍵盤內建語音輸入；若未授權麥克風，仍可改用系統或 Google 語音輸入。
- 設定頁已改為新版導覽、資料庫管理流程與深色模式設計系統，並集中管理主要界面文字資源。
- KeePass 已接入設定頁、鍵盤流程、Autofill 與 Android Credential Provider；支援本機檔案、WebDAV、FTP、KDBX 開啟/瀏覽/新增/刪除、差分同步、本機 KDBX 暫存與加密 entry cache。
- 使用實體鍵盤輸入時，可依設定自動隱藏軟鍵盤，點選候選列的鍵盤按鈕即可恢復。
- 密碼欄位會停用文字預測與自動完成。
- 英文鍵盤支援雙擊 Shift 鎖定大寫，再次單擊 Shift 可解除鎖定。

## 隱私與安全性

以下是各功能使用的 Android 權限。開啟遠端資料庫時，LIME 會連線至你指定的伺服器。

| 權限 | 用途 |
|------|------|
| `POST_NOTIFICATIONS` | 顯示下載進度、備份還原狀態等通知（Android 13+ 必須明確宣告） |
| `VIBRATE` | 按鍵時提供觸覺震動回饋 |
| `INTERNET` | 從伺服器下載使用者選擇的輸入法碼表，並支援 KeePass WebDAV/FTP 遠端資料庫 |
| `ACCESS_NETWORK_STATE` | 下載或遠端同步前檢查網路是否可用，避免無效連線嘗試 |
| `RECORD_AUDIO` | 使用 Lime-Sam 鍵盤內建語音輸入時存取麥克風；若不使用可不授權 |
| `USE_BIOMETRIC`、`USE_FINGERPRINT` | 使用系統指紋驗證解鎖 KeePass |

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

Lime-Sam 鍵盤可直接使用內建語音輸入。第一次使用時請在設定頁允許麥克風權限；若略過或拒絕授權，仍可改用系統已安裝的語音輸入服務。

### KeePass（主版）

1. 在 KeePass 頁面啟用功能並設定資料庫。回到要輸入的 App，將游標放在目標欄位。
2. 在英數或符號鍵盤長按空白鍵，從輸入法選單選擇 KeePass。數字與電話鍵盤請點底列 0 左側的鎖頭。
3. 若已啟用指紋解鎖，驗證成功後會直接開啟項目清單。指紋不符時可重試，取消則返回原畫面。
4. 選取一筆記錄，確認游標位置，再點選「使用者名稱」、「密碼」等有內容的欄位按鈕。即使 App 沒有提供欄位名稱，也不必再按「確認目前欄位」。選取記錄本身不會填入文字。
5. 填入成功且連線未變時，鍵盤會送出 Tab。若 App 沒有自動換欄，可手動點選下一欄。在同一個 App 連續換欄可沿用這筆記錄，仍須逐欄點選要填入的內容。

切換 App、收起鍵盤、點「返回原鍵盤」或鎖定 KeePass 都會清除選取。若前一個輸入連線結束超過一秒才換欄，請重新選取記錄。

短按退格鍵（⌫）刪除一字，按住約 0.4 秒後開始連續刪除。放開、滑出按鍵或離開面板就會停止。持卡人、號碼、過期與 CVV 等卡片欄位可供填入，不參與搜尋。

#### 資料庫與同步

設定頁的 KeePass 區塊可設定資料庫、金鑰與密碼。資料庫支援本機檔案、WebDAV 與 FTP，遠端資料庫會先建立本機 KDBX 暫存檔；app 內瀏覽與鍵盤搜尋使用本機 entry cache，加速開啟。

entry cache 內的密碼與指定卡片欄位會以資料庫密碼、金鑰或密碼加金鑰衍生出的金鑰加密。只有在已解鎖並選取項目後，才會解密該項目的密碼、CVV 等敏感欄位並顯示於 KeePass 鍵盤按鈕。同步時以本機暫存 KDBX 做 base/local/remote 差分合併，不會把 entry cache 的加密 payload 寫回 KDBX。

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
