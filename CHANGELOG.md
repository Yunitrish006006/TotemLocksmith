# Changelog

## 0.1.14

### Changes

- Updated to Minecraft 26.4. Install Fabric Loader 0.20.1+, Fabric API for 26.4, Java 25+ and TotemLibrary (TotemCore) `>=0.7.25 <0.8.0` on both client and server.
- Preview a new lock's coverage in green. Gold outlines show networks you own, blue outlines show networks you manage, and red highlights only the target.
- Equip a Bound Key or a Key Ring above the offhand. A ring holds up to eight keys. Both hands and the key slot are checked automatically.
- Set a use limit when issuing a key. Copper defaults to 16 uses, iron to 128, gold to 512 and netherite to unlimited. Existing keys appear as iron and retain unlimited uses.
- Copies share a use count. The server spends the matching key with the fewest uses left first. The last use returns a blank of the same metal.
- Fixed a permissions issue so only the lock owner can change an existing manager's role.

### 更新內容

- 支援 Minecraft 26.4。用戶端與伺服器都需要 Fabric Loader 0.20.1 以上、對應 26.4 的 Fabric API、Java 25 以上及 TotemLibrary（TotemCore）0.7.25 以上且低於 0.8.0。
- 手持掛鎖可用綠框預覽上鎖範圍。金框代表自己擁有的網路，藍框代表自己管理的網路，紅框只標示目標方塊。
- 副手上方新增鑰匙格，可裝備已綁定鑰匙或最多收納 8 把鑰匙的鑰匙圈。伺服器會自動檢查雙手與鑰匙格。
- 發行鑰匙時可指定使用次數。銅預設 16 次、鐵 128 次、金 512 次、獄髓無限次。舊鑰匙顯示為鐵製，維持無限次。
- 複製的鑰匙共用次數。多把鑰匙都有效時，優先使用剩餘次數最少的鑰匙。用完會退回同材質的空白鑰匙。
- 修正管理權限，只有鎖具擁有者能更改現任管理者的角色。

## 0.1.13

- Maintenance update for Minecraft 26.3.

## 0.1.12

- Updated Minecraft API and recipe advancements for Minecraft 26.3 and TotemCore 0.7.22.

## 0.1.11

- Standardized Traditional Chinese module names in the manual and updated the minimum TotemCore version to 0.7.21.

## 0.1.10

- Migrated manual and advancement identifiers to the Totem namespace.

## 0.1.9

- Added Japanese and Spanish translations.

## 0.1.8

- Added recipe book discovery for padlocks, keys and key recycling.

## 0.1.7

- Moved the physical key rule into the shared Totem category in Game Rules.

## 0.1.6

- Added read-only Observer support for the lock management screen.

## 0.1.5

- Added server-side access checks for other mods that insert or extract items on a player's behalf.

## 0.1.4

- Switched friendship checks to the TotemCore API.

## 0.1.3

- Added the lock management screen, a physical key requirement world rule and a copper key blank recipe.

## 0.1.2

- Added server-synced crafting recipes and expanded the in-game tutorial.

## 0.1.1

- Updated the module version without changing gameplay.

## 0.1.0

- Initial server-authoritative container locking release.
- Added fixed-Hopper network single-lock topology and root-side split behavior.
- Added non-owner break audit events for DiscordBridge.
- Added physical Padlock, Key Blank, Bound Key, manual chapter, advancements, commands, persistence, and automated verification.
