# Star-Scarlet-Darkwhip（星红黑暗鞭）

Minecraft **26.3** / **NeoForge 26.3.0.115** 的内容模组：星红残骸矿石与材料链、可锻造的鞭子武器「星红血脉」、星红护甲四件套、铸造台、冰刺平原结构「星红之城」，以及结构守卫「护符者」与寒冰状态体系。

| 项 | 值 |
|---|---|
| 显示名 | **Star-Scarlet-Darkwhip (星红黑暗鞭)** |
| 作者 | **miao1zm(ZHULINMAO)** |
| modId | `starreddebris`（注册命名空间，**不随显示名改动**） |
| 打包名 | `star-scarlet-darkwhip-<version>.jar`（由 `gradle.properties` 的 `mod_file_name` 控制） |
| mod 版本 | **1.4.0** |
| Minecraft | 26.3（依赖区间 `[26.3,26.4)`） |
| NeoForge | 26.3.0.115（区间 `[26.3,26.4)`） |
| ModDevGradle | 2.0.147 |
| Gradle wrapper | 9.2.1 |
| JDK | 25 |
| 许可证 | MIT |

---

## 快速开始

### ⚠️ 本机构建限制（必读）

`maven.neoforged.net` 在当前环境不可达，`neoform-runtime` / `neoform` 在任何可达镜像上都 404，因此：

- **`gradlew build` 与 `gradlew runData` 都跑不完**（卡在 `:createMinecraftArtifacts`）。
- 本项目**不使用 NeoForm 管线**，也不使用 Datagen：所有数据包 JSON 手写在 `src/main/resources`。
- 采用「javac 直编 + jar 打包」替代；26.x 的 Minecraft 已不混淆，产物**无需 remap**，可直接进 `mods/`。
- 在网络能访问官方 maven 的机器上，`gradlew build` 可正常工作。

### 构建与验证

```powershell
# 1) 编译校验：按 NeoForge 安装实例的 version json 组 classpath，并应用 NeoForge 的 access transformer
powershell -NoProfile -ExecutionPolicy Bypass -File tools\Verify-Compile.ps1 `
  -VersionJson 'G:\mc\pcl\.minecraft\versions\26.3-NeoForge_26.3.0.115\26.3-NeoForge_26.3.0.115.json'

# 2) 打包：展开 neoforge.mods.toml 的 ${...} 占位符
powershell -NoProfile -ExecutionPolicy Bypass -File tools\Package-Jar.ps1

# 3) 装进实例并启动客户端做冒烟测试（可选 --quickPlaySingleplayer 直接进存档）
powershell -NoProfile -ExecutionPolicy Bypass -File tools\Launch-Test.ps1

# 4) 重新生成贴图（血刃字符画 + 方块程序化贴图）
powershell -NoProfile -ExecutionPolicy Bypass -File tools\Make-Textures.ps1

# 5) 重新生成星红护甲贴图（从客户端 jar 取原版铁甲 → 红底 + 白/黄星点）
powershell -NoProfile -ExecutionPolicy Bypass -File tools\Make-StarArmor-Textures.ps1
```

产物：`build/libs/star-scarlet-darkwhip-<version>.jar`，放入 `…\versions\26.3-NeoForge_26.3.0.115\mods\`。

> **默认验证流程（固定，每次改完都走）**：`Verify-Compile.ps1` → `Package-Jar.ps1` → `tools\Launch-Test.ps1`。
> 最后一步会自动**先删掉实例 `mods\` 里的旧版本 jar**，再把新 jar 覆盖进去，然后绕过启动器直连启动客户端
> （dev 账号 `Dev`、离线模式，鉴权 401/Realms 报错是预期噪音）。看启动结果直接读
> `…\26.3-NeoForge_26.3.0.115\logs\launch-stdout.log`：出现 `Star Red Debris <version>` 与
> `星红残骸模组已加载` 即为起服成功。
> 注意 `mods\` 在 `G:\mc\模组` 工作区之外，写入需要放宽沙箱文件权限。

> `Verify-Compile.ps1` 的 `-VanillaJar` **默认必须指向 `minecraft-client-patched-26.3.0.115.jar`**。指向未打补丁的原版 jar 会因缺少 NeoForge 补丁方法（如 `IItemExtension.canPerformAction`）而误报「方法不会覆盖或实现超类型的方法」。

---

## 内容一览

### 1. 星红残骸矿石与材料链

| 环节 | 说明 |
|---|---|
| 生成 | 主世界 y −64 ~ 7，`#minecraft:stone_ore_replaceables` 与 `#minecraft:deepslate_ore_replaceables` 两种目标，每区块 8 次，矿脉 size 6 |
| 挖掘 | 铁镐及以上（`#minecraft:needs_iron_tool`），掉落**残骸本体**（远古残骸逻辑） |
| 烧制 | 熔炉 / 高炉：200 tick、1.0 经验 → **星红碎片** ×1 |
| 压锭 | 8 星红碎片 + 中心钻石 → **星红锭** |
| 方块属性 | 硬度 3.0、抗爆 6.0、亮度 9、`MapColor.COLOR_RED`、`SoundType.STONE` |

### 2. 星红血脉（Star Red Bloodline，鞭子）

| 属性 | 基础值 | 实现口径 |
|---|---|---|
| 耐久 | 639 | `durability(639)` |
| 普通攻击 | 8 | 玩家基础 1.0 + 修饰符 7.0 |
| 暴击伤害 | 16 | 倍率 2.0（原版 1.5）；实际倍率按材料表动态计算 |
| 攻击速度 | 1.7 次/秒 | 玩家基础攻速 4.0 + 修饰符 −2.3 |
| 攻击距离 | 5 | `entity_interaction_range` 3.0 + 2.0 |
| 横扫 | 有 | 覆写 `canPerformAction` 放行 `ItemAbilities.SWORD_SWEEP` |
| 原版附魔 | **不可用** | 不在 `#minecraft:swords` 等任何可附魔标签里 |
| 铁砧附魔书 | **被拦截** | `AnvilUpdateEvent` 中右手带附魔/附魔书即取消 |
| 修复材料 | 星红锭 | `#starreddebris:star_red_repair_materials` |

强化只能来自**铸造台**（见下节），词条以 `LORE` 呈现，附魔光由 `ENCHANTMENT_GLINT_OVERRIDE` 提供。

### 3. 星红护甲四件套（Star Red Armor）

| 部件 | 护甲值 | 耐久 | 韧性 | 击退抗性 |
|---|---|---|---|---|
| 星红头盔 | 3 | 1600 | +4 | +10% |
| 星红胸甲 | 8 | 2400 | +4 | +10% |
| 星红护腿 | 6 | 2200 | +4 | +10% |
| 星红靴子 | 3 | 1900 | +4 | +10% |
| **合计** | **20**（原版减伤封顶） | 8100 | **16**（下界合金 12） | **40%**（= 下界合金） |

- 材质：`ArmorMaterial` record（护甲值表 / 韧性 4.0 / 击退抗性 0.1 / 附魔能力 15 / 修复材料星红锭）。
  每件耐久在 `humanoidArmor()` 之后用 `durability(n)` **覆盖**成指定整数——材质基数是「基数 × 11/16/15/13」，
  凑不出 1600 / 2400 / 2200 / 1900 这四个数。
- 附魔：**原版附魔全开**（保护 / 耐久 / 经验修补 / 荆棘…）。物品进 `#minecraft:{head,chest,leg,foot}_armor`，
  由它连带进 `#minecraft:enchantable/*` 附魔链；`#trimmable_armor` 也包含这四个基础标签，所以锻造模板同样可用。
- 修复：星红锭（`#starreddebris:star_red_repair_materials`，与星红血脉共用）。
- 贴图：原版铁甲三层人形贴图重绘成**红色底 + 白/黄星点**，
  `assets/starreddebris/equipment/star_red.json` 指向 `textures/entity/equipment/{humanoid,humanoid_baby,humanoid_leggings}/star_red.png`；
  四件物品图标同步重绘（16×16）。

**锻造限制（护甲口径）**

护甲可以在铸造台上锻造，但**只吃三种材料**；其余材料一律按「攻击向锻造」拒收——材料留在槽里不消耗、不扣经验、不开工：

| 允许材料 | 效果 |
|---|---|
| 不死图腾 / 下界之星 | 终誓追随：死亡不掉落 |
| 图腾 + 下界之星（同时） | 终誓合一：经验修补 |
| 金锭 | 耐久上限 +20 |

护甲的重算是独立分支（`Forging.rebuildArmor`）：只改耐久上限、词条与附魔，**不重建属性修饰符**。
武器的 `rebuild()` 会把属性覆盖成「主手攻击 / 攻速 / 攻击距离」，套到护甲上会把护甲值、韧性、击退抗性一起抹掉。

### 4. 铸造台与锻造系统

**方块**：`starreddebris:casting_table`，硬度 3.0 / 抗爆 6.0，`#mineable/pickaxe`，掉落自身；破坏时**掉落内部 4 个槽位的所有物品**。

**界面**：200×176，原版灰底风格，全部用 `GuiGraphicsExtractor.fill` 绘制，不依赖自定义贴图。

```
┌ 槽位面板 ┬────────────────────────────────┐
│ 4 格解锁 │  [装备] + [材料A] + [材料B] → [产出] │
│ 3 格上锁 │  ▓▓▓▓▓▓░░░░  进度条              │
└──────────┴── 消耗：1 级经验 ────────────────┘
```

**机制**

| 项 | 规则 |
|---|---|
| 槽位 | 共 7 个，初始解锁 4 个；每消耗 1 个生物头颅 +1 槽（上限 7），未解锁格显示锁图标 |
| 经验 | 起手扣 **1 级**（`giveExperienceLevels(-1)`） |
| 耗时 | **100 tick（5s）+ 40 tick（2s）× 已用槽位数** |
| 材料 | 材料 A / B 各消耗 1 个，只有一个槽有料就只锻一个 |
| 重复 | 同一种材料**每把武器只能锻一次**（`Forging.hasMaterial` 拦截） |
| 流程 | 进度条走完 → 材料锻进装备副本 → 产物进产出槽（只取不放）→ 玩家取走 |
| 暴击 | `(16 + Σ材料暴击) / (8 + Σ材料攻击)`，下限 1.0 |

**材料表（21 种，`Forging.MATERIALS`）**

| 材料 | 攻击 | 暴击 | 耐久上限 | 修复 | 攻速 | 附魔 / 特殊 |
|---|---|---|---|---|---|---|
| 原石 cobblestone | +2 | +1 | — | 10 | — | — |
| 星红锭 star_red_ingot | +2 | +1 | +150 | — | −0.25 | — |
| 钻石 diamond | +2 | +1 | +673 | — | −0.25 | 横扫之刃 III |
| 绿宝石 emerald | — | — | +200 | — | ×4/3 | 抢夺 III |
| 铁锭 iron_ingot | +4 | +3 | — | — | — | — |
| 金锭 gold_ingot | — | — | +20 | — | −0.6 | — |
| 红石 redstone | — | — | — | — | — | 首级回收：头颅掉落 +10% |
| 烈焰粉 blaze_powder | — | — | +150 | — | — | 火焰附加 II |
| 火焰弹 fire_charge | — | — | — | — | — | 爆破攻击（命中爆炸带火） |
| 恶魂之泪 ghast_tear | — | — | — | — | — | 爆破攻击（火少、炸方块多） |
| 下界合金锭 netherite_ingot | +6 | +4 | — | 1360 | — | — |
| 黑曜石 obsidian | +7 | +6 | — | 300 | — | — |
| 哭泣的黑曜石 crying_obsidian | +7 | +6 | +300 | — | — | 命中造成反胃 + 虚弱 5s |
| 沉重核心 heavy_core | — | — | — | — | — | 落差伤害（原版重锤公式 ×0.9） |
| 风棒 breeze_rod | — | — | +50 | — | — | 击退 I；与沉重核心共存时获得风爆 |
| 石英块 quartz_block | +3 | — | — | — | — | 锋利 II |
| 不死图腾 totem_of_undying | — | — | — | — | — | 终誓追随：死亡不掉落 |
| 下界之星 nether_star | — | — | — | — | — | 终誓追随：死亡不掉落 |
| 图腾 + 星核（同时） | — | — | — | — | — | **经验修补** |
| 核心 + 风棒（同时） | — | — | — | — | — | **风爆 III** |
| 粘液球 slime_ball | — | — | — | — | — | ⏸ 设计待定，尚未接入 |
| 冰球 ice_ball | — | — | — | — | — | 命中对脚下铺 3×3×3 细雪 + 寒冰状态（护符者 10% 掉落） |

> 上表是**武器**口径。星红护甲只吃 **不死图腾 / 下界之星 / 金锭** 三种，其余材料对护甲一律拒收（见「星红护甲四件套 · 锻造限制」）。

### 5. 星红之城（冰刺平原结构）

- 结构类型 `starreddebris:star_red_city`，只生成于 `minecraft:ice_spikes`，`step = surface_structures`，`terrain_adaptation = beard_thin`。
- 模板 `data/starreddebris/structure/star_red_city.nbt`（26.3 模板目录是**单数** `structure/`）。
- 生成节奏：`random_spread`，`spacing 256` / `separation 40` / `salt 66015127`。
- `Structure.afterPlace(...)` 把结构内 `barrel` / `chest` 的容器换上**末地城战利品表**（实测结构内有 2 个木桶、0 个箱子；代码两种都覆盖）。
- `handleDataMarker(...)` 留空，供后续按结构方块 data 标记刷怪。

> **踩坑（重要）**：`frequency < 1` 配默认 reducer 会生成「竖条纹」——默认 reducer 的哈希里 `chunkZ` 没有乘数，同一条 x 列内 `nextFloat()` 几乎不变，整列要么全过要么全不过。需要显式改用 `legacy_type_2`（两轴都有乘数）。原版从不使用 `frequency < 1`，所以这个缺陷平时不会暴露。

### 6. 护符者与寒冰体系

| 内容 | 说明 |
|---|---|
| 护符者 `talisman_keeper` | 结构守卫，模型借用原版旋风人（`ModelLayers.BREEZE`），可自然刷新在细雪附近 |
| 技能 | 尖牙阵（`FANGS`）与冰球弹幕（`BALLS`），由 `TalismanKeeper.SkillMode` 控制 |
| 冰球 `ice_ball` | 投掷实体；命中后施加寒冰状态，落地生成冰刺 |
| 冰刺 `ice_spike` | 方块（木镐及以上可挖，掉落冰晶）+ 实体（渲染借用原版唤魔者尖牙模型） |
| 寒冰状态 `ice_freeze` | 纯自定义 `MobEffect`（减速 + 细雪式掉血）。**不做任何屏幕覆盖/GUI 层特效**：曾试过贴原版细雪遮罩，在部分显卡上出现满屏绿色条纹花屏，已整段删除 |
| 冰晶 `ice_crystal` | 冰刺掉落物 |
| 护符者掉落 | 冰块 ×3~5（必掉）、蓝冰 ×1~2（必掉）、冰球 ×1（**10% 概率**），见 `loot_table/entities/talisman_keeper.json` |
| 寒冰模式药水 `ice_mode_potion` | 创造模式测试道具，右键给自己一次完整寒冰状态 |
| 火属性弱点 | `KeeperFireWeakness`：火焰/附魔武器对护符者有额外效果 |

### 7. 合成配方

**星红锭**（8 碎片 + 中心钻石）

```json
"pattern": ["SSS", "SDS", "SSS"]
"key": { "S": "starreddebris:star_red_fragment", "D": "minecraft:diamond" }
```

**星红血脉**（`pattern[0]` 是最上面一行）

```
[ 皮革 ] [ 星红锭 ] [ 星红锭 ]
[ 皮革 ] [  空   ] [  空   ]
[ 木棍 ] [  空   ] [  空   ]
```
```json
"pattern": ["LRR", "L  ", "S  "]
"key": { "S": "minecraft:stick", "L": "minecraft:leather", "R": "starreddebris:star_red_ingot" }
```

**星红护甲四件套**（全部用星红锭，排布与原版护甲一致，全套共 24 锭）

| 部件 | 排布（`pattern`） | 锭数 |
|---|---|---|
| 头盔 | `XXX` / `X X` | 5 |
| 胸甲 | `X X` / `XXX` / `XXX` | 8 |
| 护腿 | `XXX` / `X X` / `X X` | 7 |
| 靴子 | `X X` / `X X` | 4 |

X = `starreddebris:star_red_ingot`，`category = "equipment"`，每条配方都配了原版同款解锁进度。

**铸造台**

```
[ 原石 ] [ 铁锭 ] [ 原石 ]
[ 原木 ] [ 锻造台 ] [ 原木 ]
[ 木棍 ] [ 木板 ] [ 木棍 ]
```
```json
"pattern": ["XIX", "#H#", "SPS"]
"key": { "X": "minecraft:cobblestone", "I": "minecraft:iron_ingot",
         "#": "#minecraft:logs", "H": "minecraft:smithing_table",
         "S": "minecraft:stick", "P": "#minecraft:planks" }
```

> 所有配方都配了原版同款解锁进度（`advancement/recipes/misc/*.json`），配方书里会正常出现。

---

## 命令

| 命令 | 作用 |
|---|---|
| `/starreddebris assert` | 全量断言（锻造 / 数值 / 物品 / 槽位等），输出 PASS/FAIL 明细 |
| `/starreddebris selftest` | 仅跑旧版核心断言 |
| `/starreddebris testfangs` | 原地放一个持续使用尖牙阵的护符者 |
| `/starreddebris testballs` | 原地放一个持续使用冰球弹幕的护符者 |

---

## 项目结构

```
src/main/java/com/starreddebris/
├─ StarRedDebris.java          主类：注册、事件、创造标签、暴击、铁砧拦截
├─ BloodlineItem.java          星红血脉（横扫放行）
├─ StarRedArmor.java           星红护甲四件套（ArmorMaterial / 属性 / 装备资源键）
├─ Forging.java                锻造数据模型 + 21 种材料表 + 组件全量重算（武器 / 护甲两条重算分支）
├─ CastingTableBlock.java      铸造台方块（EntityBlock + useWithoutItem）
├─ CastingTableBlockEntity.java容器 / 计时 / 结算 / ValueIO 存档
├─ CastingTableMenu.java       菜单（IMenuTypeExtension.create）
├─ CastingTableScreen.java     界面（extract 渲染管线，fill 绘制）
├─ ClientScreens.java          客户端屏幕注册
├─ ClientRenderers.java        客户端渲染器 / GUI 层注册
├─ FrostOverlay.java           寒冰状态屏幕冰霜
├─ IceModePotion.java          寒冰模式药水
├─ IceSpikeBlock.java          冰刺方块
├─ IceSpikeRenderer.java       冰刺实体渲染器
├─ KeeperSpawnEgg.java         护符者刷怪蛋
├─ KeeperSpawnPlacements.java  护符者自然刷新条件
├─ KeeperAssertCommand.java    全量断言命令
├─ KeeperTestCommand.java      技能测试命令
├─ SelfTestCommand.java        核心逻辑断言
├─ TalismanKeeperRenderer.java 护符者渲染器
├─ monster/                    实体、效果、刷怪与服务器任务
│  ├─ TalismanKeeper.java / IceBallEntity.java / IceSpikeEntity.java
│  ├─ IceFreezeEffect.java / KeeperFireWeakness.java
│  ├─ CityKeeperSpawner.java / PowderSnowSpawner.java / ServerTasks.java
└─ worldgen/                   结构类型与片段
   ├─ StarRedCityStructure.java / StarRedCityPiece.java
```

资源：`assets/starreddebris/{blockstates,models,items,lang,textures}`、`data/starreddebris/{loot_table,recipe,advancement,tags,worldgen,structure,structure_set,neoforge}`。

工具链：`tools/{Verify-Compile,Package-Jar,Launch-Test,Make-Textures,Make-Gui-Texture,Make-StarArmor-Textures}.ps1`、`tools/at-patch.js`。

---

## 技术要点（Minecraft 26.3）

### 注册与方块
- `ResourceLocation` → **`Identifier`**。
- 方块必须走 `DeferredRegister.Blocks.registerBlock / registerSimpleBlock`（内部会 `Properties.setId`），否则构造时抛 `Block id not set`。
- 方块交互钩子是 **`useWithoutItem(...)` / `useItemOn(...)`**，旧版 `use` 已移除。
- 属性基础值：玩家攻击 1.0、攻速 4.0（`Attributes.DEFAULT_ATTACK_SPEED`）、实体交互距离 3.0。
- 26.3 **没有 `SwordItem`**：剑 = `Item` + `Properties.sword(ToolMaterial, float, float)`。
- `CreativeModeTabs` 的常量已 private，`CreativeModeTab.builder()` 需要 `(Row, int)`，`withTabsBefore` 已移除。

### 护甲（26.3）

- 没有 `ArmorItem` 子类：护甲 = `Item` + `Properties.humanoidArmor(ArmorMaterial, ArmorType)`。
  `humanoidArmor` 一次写好 `MAX_DAMAGE`（材质基数 × 部位倍率 11/16/15/13）、`ATTRIBUTE_MODIFIERS`、
  `ENCHANTABLE`、`EQUIPPABLE`、`REPAIRABLE`；要自定义耐久就在它之后再调 `durability(n)` 覆盖（两处都写 `MAX_DAMAGE`，后写的生效）。
- `ArmorMaterial` 是 record：`(durability, Map<ArmorType,Integer> defense, enchantmentValue, equipSound, toughness, knockbackResistance, repairIngredient, assetId)`。
  `createAttributes(type)` 生成 `ARMOR` / `ARMOR_TOUGHNESS` / `KNOCKBACK_RESISTANCE` 三条 `ADD_VALUE` 修饰符（击退抗性只在 > 0 时生成）。
- 装备贴图是**装备资源**（不是老的 `layer_1/layer_2`）：`assets/<ns>/equipment/<name>.json` 的 `layers` → `textures/entity/equipment/{humanoid,humanoid_baby,humanoid_leggings}/<name>.png`（64×32 / 64×64）。
  资源键用 `ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(ns, name))`——`EquipmentAssets.createId` 写死 `minecraft` 命名空间，模组用不了。
- 原版附魔靠**物品标签**：`#minecraft:{head,chest,leg,foot}_armor` → `#minecraft:enchantable/*`。漏了这层标签，附魔台/铁砧一个附魔都上不去。
- 韧性**只管高伤害对护甲值的穿透衰减**，跟击退/硬直（受控）无关；受控时间归 `knockback_resistance` 管。

### 显示名 / 打包名 / modId 三者解耦

- `displayName`（模组列表里显示的名字，可含中文与括号）来自 `gradle.properties` 的 `mod_name`；
- jar 文件名来自 `mod_file_name`，由 `tools/Package-Jar.ps1` 与 `tools/Launch-Test.ps1` 共同读取；
- `modId=starreddebris` 是**注册命名空间**：物品 / 方块 / 实体 / 菜单的注册名、`assets/starreddebris/` 与 `data/starreddebris/`、存档里的方块实体 id 全绑在它上面，**不能跟着显示名改**（一改存档与所有资源路径全废）。
- 三者改一个不影响另外两个，这是刻意设计的。

### 界面与容器
- `AbstractContainerScreen` 改为 **extract 渲染管线**：入口 `extractRenderState(GuiGraphicsExtractor, …)`；基类 `extractContents(...)` 内部先 `Screen.extractRenderState`（含默认底板）→ 标签 → 槽位。**没有 `renderBg`**。
- 绘制工具 `GuiGraphicsExtractor`：`fill` / `fillGradient` / `blit` / `blitSprite` / `text`。`blit` 的 `Identifier` 是**完整资源路径**（如 `textures/gui/…`）。
- `MenuScreens.register(...)` 是 **private** → 必须用 `RegisterMenuScreensEvent.register(...)`（mod bus）；端判断用 `FMLEnvironment.getDist()`。
- `EventBusSubscriber` 在 26.3 **只有 `value()` 与 `modid()`**，没有 `bus` 属性。
- 客户端菜单用占位容器，内容由原版容器同步包填充，**不需要自己写网络包**。

### 方块实体与数据
- 持久化是 **`ValueInput` / `ValueOutput`**（不再用 `CompoundTag`）：`ContainerHelper.saveAllItems(ValueOutput, NonNullList)`。
- 自定义组件：`DeferredRegister.createDataComponents(...)` + `DataComponentType.builder().persistent(Codec).networkSynchronized(StreamCodec)`。
  锻造记录刻意放在原版 `CUSTOM_DATA` 里（免注册、自动同步）。
- `Properties.enchantable(int)` 必须 **> 0**，设 0 会抛 `Enchantment value must be positive` 并让模组回滚。
- 战斗钩子：`CriticalHitEvent.setDamageMultiplier(...)`（`Player.attack` 里 `damage *= event.getDamageMultiplier()`）；横扫走 `ItemAbilities.SWORD_SWEEP`。
- Java 里 `super.` 调不到接口 default 方法，覆写 `canPerformAction` 时不能写 `super.canPerformAction(...)`。

### 数据包路径
- 标签 `tags/block/`（单数）、`tags/item/`；战利品表 `loot_table/blocks/`；配方 `recipe/`；进度 `advancement/recipes/`。
- 世界生成 `worldgen/feature/`（旧名 `configured_feature` 已废）、`worldgen/placed_feature/`。
- 结构模板 `structure/`（**单数**），模板 palette 键名是 `id`，`DataVersion = 5023`。
- NeoForge 生物群系修改器 `neoforge/biome_modifier/`。
- 不需要 `pack.mcmeta`；26.3 包格式 resource 97.1 / data 121.0。
- 配方 `pattern` 各行必须**等宽**，参差行会导致解析失败并把整个 recipe registry 变成 unbound。

---

## 已知限制 / 待办

1. `gradlew build` 与 `gradlew runData` 在当前离线环境不可用（见「快速开始」）。
2. **粘液球材料**尚未实现，设计待定。
3. 界面全部由 `fill` 绘制，未使用自定义 GUI 贴图；如需美化可加 `assets/…/textures/gui/`。
4. 结构内特殊刷怪（`handleDataMarker`）仍为空实现。
5. 部分玩法（合成摆放、战斗手感、结构实际生成）需要真人进游戏验证；自动化只能覆盖到编译与数据包解析。
6. 星红护甲的**穿模效果 / 星点观感**同样要进游戏看：贴图是程序化重绘的，色阶与星点位置由种子固定（改 `tools/Make-StarArmor-Textures.ps1` 里的 `Seed` / `White` / `Yellow` 即可重排）。

---

## 变更历史（摘要）

| 版本 | 主要内容 |
|---|---|
| 1.4.0 | 护符者、寒冰状态体系、冰球/冰刺、寒冰模式药水；**星红护甲四件套**（护甲 3/8/6/3、韧性 4、击退抗性 10%、耐久 1600/2400/2200/1900）；护甲专用锻造白名单（图腾 / 下界之星 / 金锭）与独立重算分支；贴图从原版铁甲重绘为红底星点；修暴击只按「已用槽位」计算、忽略材料 `crit` 的问题，补数值汇总词条与自检断言 |
| 1.3.1 | 星红之城结构落地，容器套末地城战利品表；修 `frequency` 竖条纹 |
| 1.3.0 | 铸造台 GUI 重做（200×176 原版风格）、材料 A/B/产出三槽、方块破坏掉落内容物 |
| 1.2.0 | 铸造台方块与配方；星红血脉移出 `#minecraft:swords`（保留横扫、去除附魔链）；铁砧拦截附魔书 |
| 1.1.x | 掉落改远古残骸逻辑；星红血脉首次实现（639 耐久 / 攻击 8 / 暴击 16 / 攻速 1.7 / 距离 5）；配方解锁进度 |
| 1.0.x | 26.3 移植：`Identifier`、`worldgen/feature`、单数标签目录、`items/*.json`、`registerBlock` 修 `Block id not set` |
