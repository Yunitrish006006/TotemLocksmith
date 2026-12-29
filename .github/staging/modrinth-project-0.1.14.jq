# Only replace the old requirements and hand-only instructions. Preserve other edits.
def replace_text($old; $new):
  if contains($new) then .
  elif (split($old) | length) == 2 then split($old) | join($new)
  else error("Locksmith description changed. Check the release text before updating.") end;

.body
| replace_text(
    "Current release 0.1.10 requires Minecraft 26.2, Fabric Loader 0.19.3+, Java 25+, Fabric API, and [TotemLibrary / TotemCore](https://modrinth.com/mod/totemlibrary) >=0.7.18 and <0.8.0 on both client and server.";
    "For 0.1.14, install Minecraft 26.4, Fabric Loader 0.20.1+, Java 25+, Fabric API and [TotemLibrary (TotemCore)](https://modrinth.com/mod/totemlibrary/version/NizdNQwH) >=0.7.25 and <0.8.0 on both client and server.")
| replace_text(
    "目前 0.1.10 需要 Minecraft 26.2、Fabric Loader 0.19.3+、Java 25+、Fabric API，以及 TotemLibrary／TotemCore >=0.7.18、<0.8.0，雙端皆需安裝。";
    "0.1.14 需要 Minecraft 26.4、Fabric Loader 0.20.1+、Java 25+、Fabric API 與 [TotemLibrary（TotemCore）](https://modrinth.com/mod/totemlibrary/version/NizdNQwH) 0.7.25 以上且低於 0.8.0。用戶端與伺服器都要安裝。")
| replace_text(
    "A physical key must be held in the main hand or offhand to grant its access.";
    "Hold a key or a Key Ring in either hand, or equip it in the key slot above the offhand. A ring holds eight keys. Copper keys start with 16 uses, iron with 128 and gold with 512. Netherite and previously issued keys default to unlimited uses. You can set a lower limit when issuing a key.")
| replace_text(
    "鑰匙須拿在主手或副手；被封鎖的玩家即使有鑰匙也不會取得權限。";
    "主手、副手或副手上方的鑰匙格都能使用鑰匙或鑰匙圈。每個鑰匙圈可收納 8 把鑰匙。銅鑰匙預設 16 次、鐵 128 次、金 512 次，獄髓和舊鑰匙預設無限次。發行時可指定較少次數。被封鎖的玩家即使有鑰匙也無法開啟容器。")
| {body: .}
