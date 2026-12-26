# LIME IME (Lightweight Input Method Editor)

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)

Lime-Sam 是以 [上游專案 LIME IME](https://github.com/lime-ime/limeime) 為基礎的 Android 繁體中文輸入法，支援多種碼表、自訂字根、語音輸入與 Emoji 搜尋。

[更新紀錄](CHANGELOG.md) · [歷次發行](https://github.com/SamLaio/limeime/releases) · [問題回報](https://github.com/SamLaio/limeime/issues)

## 下載與安裝

最低支援 Android 5.0（API 21），目標 SDK 為 36。

| 版本 | 下載 | 套件名稱 |
| --- | --- | --- |
| Lime-Sam（含 KeePass） | [release.apk](https://github.com/SamLaio/limeime/releases/download/v0.11/release.apk) | `tw.idv.sam.lime` |
| Lime-sam-unkeepass（無 KeePass） | [release_remove-keepass.apk](https://github.com/SamLaio/limeime/releases/download/v0.11/release_remove-keepass.apk) | `tw.idv.sam.lime.unkeepass` |

兩版可以並存，資料和設定各自獨立。更新時請下載與已安裝版本相同套件名稱的 APK。

1. 安裝 APK 並開啟 Lime-Sam，依畫面提示到系統設定啟用鍵盤。
2. 回到 App，將 Lime-Sam 選為目前的輸入法。
3. 開啟「新增輸入法」，選擇要使用的碼表，點選「安裝」。

## 碼表與字根

可選用行列 10、行列 30、三碼、倉頡、哈哈倉頡、大易、注音、拼音、筆順五碼等碼表，也可以從檔案匯入自訂字根。

- **更換碼表**　更新 App 會保留已安裝的碼表。若要換用新版字根，請先備份，再重新安裝該碼表並選擇是否還原學習記錄。
- **查看來源與授權**　App 從 [Lime-Sam 字庫](https://github.com/SamLaio/limeime-database) 下載碼表，核對 SHA-256 後才匯入。從「新增輸入法」右上角選單開啟「字庫來源與授權」可查看原始檔與授權條款。三碼僅限免費非商業使用。

## 鍵盤操作

| 需求 | 操作 |
| --- | --- |
| 單手輸入或分離鍵盤 | 在「單手與分離鍵盤」選擇直向靠左、靠右或分離模式。單手模式下，點鍵盤旁的箭頭可恢復全寬。 |
| 調整數字鍵盤 | 在「數字鍵盤位置」選擇靠左、置中或靠右。 |
| 使用實體鍵盤 | 開啟「自動隱藏軟鍵盤」後，用實體鍵盤打字會收起軟鍵盤。點候選列的鍵盤按鈕可恢復。 |
| 鎖定大寫 | 在英文、網址或電子郵件鍵盤連按兩下 Shift，按一下即可解除。 |
| 搜尋 Emoji | 點候選列的 Emoji 按鈕。結束搜尋後會回到原本的鍵盤模式與符號頁。 |
| 語音輸入 | 首次使用內建語音輸入時，請在設定頁允許麥克風權限。未授權時仍可使用系統已安裝的語音輸入服務。 |

### 長按字母鍵編輯文字

在「喜好設定」→「輸入法行為」開啟「長按字母鍵編輯文字」。預設關閉，開啟後短按仍輸入字母，長按不分大小寫。

| 長按 | 動作 |
| --- | --- |
| A | 全選目前欄位的文字（Ctrl+A） |
| C | 複製選取的文字（Ctrl+C） |
| V | 在游標位置貼上，或取代選取的文字（Ctrl+V） |

部分 App 或密碼欄位會限制複製或貼上。

### 按鍵震動

在「喜好設定」→「鍵盤回饋」開啟「打字震動」。Android 12 以上請同時開啟系統觸覺回饋，並在系統設定調整震動強度。

| 手機 | 系統設定路徑 |
| --- | --- |
| Pixel | 設定 → 聲音與震動 → 震動與觸覺回饋 |
| Samsung | 設定 → 聲音和震動 → 震動強度 → 觸覺回饋 |
| 小米 | 設定 → 聲音與震動 → 震動強度 → 觸控操作 |
| OPPO | 設定 → 聲音與震動 → 震動強度 → 觸控回饋 |

## 備份與還原

在 App 設定中透過系統檔案選擇器存取本機資料夾或 Google Drive 等雲端服務。

- **備份**　點選「備份」，選擇儲存位置後確認儲存。
- **還原**　點選「還原」，選擇備份的 `.zip` 檔案後確認還原。

## KeePass（主版）

在設定頁開啟 KeePass，選擇本機、WebDAV 或 FTP 的 `.kdbx` 資料庫，並設定密碼、金鑰檔或兩者。解鎖後可瀏覽、新增、刪除記錄或同步遠端資料庫。

### 用鍵盤填入帳密

1. 在要填寫的 App 點選目標欄位。英數或符號鍵盤請長按空白鍵，從輸入法選單選擇 KeePass。數字或電話鍵盤請點底列 0 左側的鎖頭。
2. 解鎖後搜尋並選取記錄。使用指紋時，驗證失敗可重試，取消則返回原畫面。
3. 確認游標位置，點選「使用者名稱」或「密碼」等欄位按鈕才會填入內容。持卡人、號碼、過期與 CVV 可供填入，不參與搜尋。
4. 填入成功且輸入連線未變時，鍵盤會送出 Tab。若未自動換欄，請手動點選下一欄，再點要填入的內容。

在同一個 App 連續換欄可沿用選取的記錄。切換 App、收起鍵盤、點「返回原鍵盤」、鎖定 KeePass，或輸入連線結束後超過一秒才換欄，都需要重新選取。

短按退格鍵（⌫）刪除一字，按住約 0.4 秒可連續刪除。放開、滑出按鍵或離開面板就會停止。

## 隱私與權限

密碼欄位會停用文字預測與自動完成。開啟遠端 KeePass 資料庫時，App 會連線至指定的伺服器並在本機暫存資料庫。快取中的密碼和指定卡片欄位會加密保存，解鎖並選取記錄後才會顯示。

| 權限 | 用途 |
| --- | --- |
| `POST_NOTIFICATIONS` | 在 Android 13 以上顯示下載進度和備份還原通知 |
| `VIBRATE` | 提供按鍵震動回饋 |
| `INTERNET` | 下載所選的輸入法碼表及存取 KeePass 遠端資料庫 |
| `ACCESS_NETWORK_STATE` | 下載或遠端同步前檢查網路連線 |
| `RECORD_AUDIO` | 使用內建語音輸入時存取麥克風 |
| `USE_BIOMETRIC`、`USE_FINGERPRINT` | 以系統指紋驗證解鎖 KeePass |

## 問題回報

請在 [GitHub Issues](https://github.com/SamLaio/limeime/issues) 提供裝置品牌與型號、Android 版本與 API 等級、App 版本及安裝來源，並附上重現步驟、預期結果、實際結果和錯誤訊息。
