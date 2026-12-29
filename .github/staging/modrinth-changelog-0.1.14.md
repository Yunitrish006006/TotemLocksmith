## 0.1.14

### Added
- Set a use limit when issuing a key. Copper defaults to 16 opens, iron to 128, gold to 512, and netherite to unlimited. Existing grants stay unlimited. Rings spend the shortest matching grant first. The final use returns a blank of the same metal.
- 發行鑰匙時可指定次數。銅預設 16 次、鐵 128 次、金 512 次、獄髓無限次。舊鑰匙維持無限次。不同鑰匙都能開啟時，優先使用剩餘次數最少的鑰匙，用完退回同材質空白鑰匙。
- Choose iron, copper, gold or netherite keys. Binding and recycling preserve the metal. Existing keys appear as iron and keep their grants.
- 新增鐵、銅、金、獄髓鑰匙，綁定與回收皆保留材質。舊鑰匙顯示為鐵製，原授權仍有效。
- Equip one Bound Key or a Key Ring above the offhand. Craft the ring with three Iron Nuggets and string. Right-click to add a key or take the last one out. Held and equipped rings check up to eight keys automatically.
- 副手上方新增鑰匙格，可裝備單把已綁定鑰匙或鑰匙圈。用 3 個鐵粒和 1 條線合成鑰匙圈，右鍵收取鑰匙。手持或裝備時會自動比對最多 8 把鑰匙。
- Aim with a Padlock to preview the connected storage network in green. Sneak or hold a Padlock or bound key to inspect an existing lock. Gold marks your own network and blue marks one you manage. Conflicts and non-manager views show only the target in red.
- 手持掛鎖預覽綠色上鎖範圍。蹲下、手持掛鎖或已綁定鑰匙可查看鎖具。金框代表自己擁有的網路，藍框代表管理的網路。發生衝突或沒有管理權時只顯示目標單格紅框。

### Changed
- Update Totem Locksmith for Minecraft 26.4.

### Fixed
- Restrict changes to existing manager roles to the lock owner.
