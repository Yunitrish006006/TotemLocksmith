# Totem Locksmith

Totem Locksmith is the server-authoritative fixed-container protection module for the Totem platform.

The 26.4 candidate is **0.1.14** and requires TotemCore **>=0.7.25 <0.8.0**.

## Features

- One physical Padlock protects a Chest, Trapped Chest, Barrel, double chest, or an entire fixed-Hopper-connected storage network.
- The first container you lock is the network root. If a middle Hopper is broken, only the component containing that root remains locked.
- Other players may still break protected containers under normal Minecraft rules; every successful non-owner break publishes one audit event for optional DiscordBridge delivery.
- Owner, Manager, User, Blocked, physical keys, four access modes, and three automation modes are evaluated only by the server.
- Persistent records contain ownership and topology, never container contents.

## Quick Start

1. Craft a Padlock.
2. Use it on a Chest, Trapped Chest, or Barrel. Connected fixed Hoppers and supported containers share the same lock.
3. Hold a Book or the Totem manual and use it on a Chest to record the Locksmith chapter.
4. Owners and managers can sneak-use a locked container or its Hopper with an empty hand to open management.

## Key materials

Use a different metal for each building or storage network. The metal sets the default use count. All keys follow the same access rules. Existing blanks and bound keys keep their IDs and display as iron.

| Blank | Ingredients | Output | Default uses |
| --- | --- | --- | --- |
| Iron | 5 Iron Nuggets | 2 | 128 |
| Copper | 5 Copper Ingots | 2 | 16 |
| Gold | 5 Gold Nuggets | 2 | 512 |
| Netherite | 1 Netherite Ingot above 1 Iron Key Blank | 1 | Unlimited |

For the first three recipes, use the key shape shown in the manual. Hold a blank and choose **Issue Key** in the Keys tab. The main hand takes priority. A purple gem marks a bound key. Craft a bound key by itself to recover a blank of the same metal. Revoke its grant separately in the Keys tab. All four metals can share one Key Ring.

Dropped Netherite keys and blanks resist fire. A Key Ring keeps its own item properties regardless of the keys inside.

### Limited keys

Owners and managers can leave **Uses** empty for the default or enter a positive number up to the metal’s limit. Netherite accepts an optional limit of 1–999. The command equivalent is `/locksmith key bind [uses]`. Previously issued keys stay unlimited.

Each successful opening that requires a key costs one use, even for a double chest. Owners, managers and players already entitled to open without a key spend nothing. The server chooses the matching grant with the fewest uses left across both hands and the key slot, using unlimited grants last. All copies share that grant. Repair, Mending and Unbreaking cannot change it.

The item bar and tooltip show the last recorded count. Reopen **Keys** to read the latest server count if someone used a copy while the menu was open. If a grant changed, the first click refreshes the menu to prevent revoking the wrong key. The last use lets you finish the visit and frees a grant slot immediately. A hand-held key turns into a blank of the same metal. For a ring or the key slot, the blank goes to your inventory or drops at your feet if full.

### 鑰匙使用次數

手持空白鑰匙，在「鑰匙」頁輸入次數，再按「發行鑰匙」。留白時，銅為 16 次、鐵 128 次、金 512 次、獄髓無限次。可指定較小的正整數，獄髓可指定 1 至 999 次。舊鑰匙維持無限次。

只有需要鑰匙且成功開啟容器才會扣一次，雙箱也只扣一次。伺服器優先使用剩餘次數最少的有效鑰匙，複製品共用額度。管理頁顯示開啟當下的次數，重新開啟可查最新數字。若其他玩家在此期間使用鑰匙，首次操作只會刷新畫面，避免誤撤其他鑰匙。最後一次仍可操作容器，用完退回同材質空白鑰匙。從鑰匙圈或專用格退回時會放進背包，背包滿了就掉在腳邊。

## Key slot and Key Ring

Shift-click a Bound Key or a Key Ring to equip it above the offhand slot. The creative inventory tab has its own key slot too. With Remnant installed, the backpack and elytra stay in their respective slots above it.

Craft a Key Ring in a 2×2 grid with string in the upper left and Iron Nuggets in the other three squares. Pick up a Bound Key with the cursor and right-click the ring to add it. Right-click the ring with an empty cursor to take back the most recently added key. The ring holds eight keys.

Either hand and the key slot are checked automatically. Keys in ordinary inventory slots grant no access. The server still checks each grant, key rotation and blocked status. Keys never grant management rights. Equipped keys follow the keepInventory rule. The dedicated slot stays private during observation.

## Lock outlines

Aim at a supported container or fixed Hopper while sneaking or holding a Padlock, bound key or loaded Key Ring in either hand. Only the Padlock previews a new lock. Aim at the container where you would apply it. Move the crosshair away or stop inspecting to hide the outline.

| Color | What you see |
| --- | --- |
| Green | The container and connected blocks that would share a new lock. |
| Gold | The loaded network you own. |
| Blue | The loaded network you manage. |
| Red | Just the target. You cannot apply a new lock here, the network is incomplete, or you lack management rights. |

![Gold outline around a double chest, fixed Hopper and barrel under one lock](docs/images/lock-outline-owner.png)

A red outline does not decide whether you can open a container. Keys and ordinary access never grant a map of a protected network. The server checks each viewer's aim, equipment and role every five ticks, up to normal block reach capped at six blocks. A preview does not consume a padlock or load chunks. Applying the lock runs the checks again. Outlines follow the exterior of adjacent block volumes and respect walls.

### 中文操作說明

手持掛鎖、已綁定鑰匙或蹲下，瞄準箱子、陷阱箱、木桶或固定漏斗。只有手持掛鎖瞄準容器時會預覽新鎖。綠框是可上鎖範圍，金框是自己擁有的網路，藍框是自己管理的網路。紅框只標示目前這一格，表示無法加鎖、網路不完整或沒有管理權。持有鑰匙能否開箱仍由存取規則決定。

移開準星或結束查看動作就會隱藏框線。擁有者與管理者可空手蹲下對上鎖容器或相連漏斗按右鍵，開啟管理介面。

## World Rule

Locksmith contributes `totem:locksmith_require_physical_keys` to the shared
Totem category in Minecraft's native Game Rules screens. With Traditional
Chinese selected, the rule appears as `需要實體鎖匠鑰匙` with a localized
description. The identifier, default value, and server-authoritative behavior
remain compatible with existing worlds.

## Requirements

- Minecraft 26.4
- Fabric Loader 0.20.1+
- Fabric API
- Totem Core >=0.7.25 and <0.8.0
- Java 25+

## Performance

- There is no global per-tick container scan.
- Lock UUID, position, and owner-count lookups use derived constant-time indexes.
- Topology is recomputed only for bounded lock, placement, break, and relevant transfer operations; unloaded chunks are never force-loaded.
- The unit suite includes a 10,000-record create and lookup baseline with a five-second CI ceiling.

The canonical implementation specification lives at
`openspec/changes/add-totem-locksmith-chest-locking/` in this repository.
