# Star Red Debris（星红残骸）— Minecraft 26.3 / NeoForge

| 项 | 值 |
|---|---|
| Minecraft | 26.3 |
| NeoForge | 26.3.0.115 |
| ModDevGradle | 2.0.147 |
| Gradle wrapper | 9.2.1 |
| JDK | 25 |
| mod 版本 | **1.3.0** |

## 1.3.0：铸造台 GUI 重做（按手绘草图）

### 界面

- 尺寸 **200×176**，**原版风格**：默认菜单底色 + 原版灰底面板 + 原版槽位凹槽，全部用
  `GuiGraphicsExtractor.fill` 画，**不依赖任何自定义贴图**。
  - 面板：黑框 + `#C6C6C6` 底 + 上/左 `#FFFFFF`、下/右 `#555555` 高光/阴影。
  - 槽位凹槽：从原版 `container/slot.png` 采样的 18×18 图案（1px `#373737` 上/左、
    16×16 `#8B8B8B` 内芯、1px `#FFFFFF` 下/右）。26.3 的 `Slot` 不再自动画凹槽。
- 布局：左侧「槽位」面板（上 4 下 3，共 7 格，未解锁格子带小锁）→
  `[装备] + [材料 A] + [材料 B] → [产出]`；上方横向进度条（经验绿），下方「消耗：1 级经验」。
- 渲染走 26.3 的 extract 管线：面板与凹槽在 `extractBackground` 里（早于物品），
  进度条/槽位指示/文字在 `extractContents` 里 `super` 之后画。
- 坑：26.3 的 `blit(Identifier, ...)` 里 Identifier 是**完整资源路径**
  （原版即 `textures/gui/menu_background.png`），写成 `gui/xxx` 会拿到 Missing Texture。
  第一版自定义贴图就是栽在这上面，所以现在干脆不用贴图。

### 机制

- 方块实体扩到 **4 个槽位**：装备 / 材料 A / 材料 B / 产出（产出槽只能取不能放）。
- 一轮锻造消耗两个材料槽**各 1 个**材料（只有一个就只锻一个），进度条走完才结算：
  材料锻进装备的副本 → 装备挪进产出槽 → 玩家取走产物。
- 起手扣 1 级经验；进度 = 100 tick + 40 tick × 已用槽位；锻造中三个输入槽锁死（不能抽材料）。
- 产出槽有东西时不会自动开新一轮；取出产物 = 本轮真正结束。
- 方块被玩家挖掉时 4 个槽位里的东西全部掉落（修掉旧版丢物品的 bug）。

## 下一步：铸造台 GUI（需求已确认部分）

你的回答已记录：

| 项 | 结论 |
|---|---|
| 经验消耗 | **1 级经验 / 次** |
| 槽位 | **共 7 个，初始解锁 4 个**（剩下 3 个本轮只展示锁定，解锁方式待定） |
| 材料 | 先只做**原石**一种 |
| 原石效果 | 每次锻造 **+2 攻击伤害 / 暴击 +1 / 补 10 点耐久** |
| 耗时 | **5 秒 + 2 秒 × 已用槽位数** |
| 范围 | 完整 GUI：界面 + 槽位显示 + 锁图标 + 锻造结算 |

### 锻造数值换算（实现口径）

- 基础：攻击 8（= 玩家 1.0 + 7.0），暴击 16（倍率 2.0），耐久 639。
- 每块原石（占 1 个槽位）：攻击 +2，耐久立刻 +10 修复。
- 暴击 +1：因为暴击是「倍率 × 未暴击伤害」，要让暴击只涨 1 点，
  倍率必须按已用槽位数动态算：
  `倍率 = (16 + n) / (8 + 2n)`（n = 已用槽位数）。
  n=0 → 2.0（16）；n=1 → 1.7（17）；n=4 → 1.25（20）。

26.3 的容器界面 API 与旧版差异很大，实现前必须按真实类来写（已核对）：

- `AbstractContainerScreen` 换成了 **extract 渲染管线**：入口是
  `extractRenderState(GuiGraphicsExtractor, int, int, float)`；基类的 `extractContents(...)`
  依次做 `Screen.extractRenderState`（含 `extractBackground` / `extractMenuBackground` 默认底板）
  → `extractLabels` → 槽位与高亮。**没有 `renderBg`**，额外绘制要覆写 `extractContents`
  并在 `super` 之后自己画（或覆写 `extractBackground` 画自定义底板）。
- 绘制工具是 `GuiGraphicsExtractor`：`fill(x1,y1,x2,y2,argb)`、`fillGradient(...)`、
  `blit(Identifier, ...)`、`blitSprite(...)`（背景板走 `Screen.extractMenuBackgroundTexture(...)`）。
- `MenuScreens.register(...)` 是 **private**，注册屏幕要走 NeoForge 的
  `RegisterMenuScreensEvent.register(MenuType, ScreenConstructor)`（mod bus 事件）。
- 菜单侧：`MenuType(MenuSupplier, FeatureFlagSet)` + `AbstractContainerMenu(MenuType, int)` +
  `addSlot(Slot)` + `addDataSlots(ContainerData)`；扣级用 `Player.giveExperienceLevels(-1)`。

还缺三项才能写锻造规则（已向你确认）：原石给什么属性/多少、是否可重复叠、「强度」的判定口径、
以及 7→4 之外那 3 个槽位的解锁条件。

## 1.2.0：铸造台 + 血脉去附魔

### 星红血脉的附魔链已摘掉

上一版把血脉放进 `#minecraft:swords` 以拿到横扫，副作用是连上了原版剑的整条附魔链。
现在改成：

- **移出 `#minecraft:swords`** → 锋利 / 火焰附加 / 耐久 / 横扫之刃等原版附魔都上不去；
- **横扫单独放行**：`BloodlineItem` 覆写 `canPerformAction(...)`，对
  `ItemAbilities.SWORD_SWEEP` 直接返回 true。NeoForge 的横扫判定
  （`Player.isSweepAttack` → `canPerformAction(SWORD_SWEEP)`）因此照旧成立。

后续强化只走铸造台与专用附魔书。

### 铸造台（Casting Table，`starreddebris:casting_table`）

方块已可合成、可放置、有独立贴图；界面与锻造逻辑待接入。

合成表（`pattern[0]` = 最上面一行；你的行号是自下往上数的，已按图核对）：

```
[ 原石 ] [ 铁锭 ] [ 原石 ]
[ 原木 ] [ 锻造台 ] [ 原木 ]     ← 原木 = #minecraft:logs（任意材质）
[ 木棍 ] [ 木板 ] [ 木棍 ]       ← 木板 = #minecraft:planks
```

```json
"pattern": ["XIX", "#H#", "SPS"]
```

硬度 3.0 / 抗爆 6.0，`#mineable/pickaxe`，掉落自身。

### 这一轮踩到的两个坑（都已修）

1. **`enchantable(0)` 会崩**：组件要求附魔值必须为正，设 0 时注册期直接抛
   `Enchantment value must be positive, but was 0`，整个模组回滚到 VANILLA 状态。
   所以「不可附魔」只能靠**不在任何可附魔标签里**来实现。
2. **校验脚本之前对的是未打补丁的原版 jar**：`Item` 上的 NeoForge 补丁方法
   （`IItemExtension.canPerformAction` 等）在原版类里不存在，导致覆写报
   「方法不会覆盖或实现超类型的方法」。`tools/Verify-Compile.ps1` 的默认 `-VanillaJar`
   已改成 `minecraft-client-patched-26.3.0.115.jar`，现在对的是真实的 NeoForge 类。
   另注：Java 里 `super.` 不会调到接口的 default 方法，覆写时不能写 `super.canPerformAction(...)`。

## 1.1.2：内容改动

### 掉落与烧制改成远古残骸的逻辑

- **挖掘星红残骸矿石现在掉落残骸本体**（可以捡起来、再放回去），不再直接掉碎片。
  战利品表照 `ancient_debris` 写成 `survives_explosion` + 掉自身。
- **烧制残骸本体才得到星红碎片**：熔炉与高炉两条配方都有（各 200 tick、1.0 经验、产出 1 个），
  与远古残骸 1:1 的节奏一致。

### 星红血脉（Star Red Bloodline）

一把新武器，英文名 **Star Red Bloodline**（`starreddebris:star_red_bloodline`）。

| 属性 | 值 | 怎么算出来的 |
|---|---|---|
| 耐久 | 639 | `Properties.durability(639)` |
| 普通攻击 | 8 | 玩家基础 1.0 + 修饰符 7.0 |
| 暴击伤害 | 16 | 暴击倍率改成 2.0（原版 1.5），8 × 2.0 |
| 攻击速度 | 1.7 次/秒 | 玩家基础攻速 4.0 + 修饰符 −2.3 |
| 攻击距离 | 5 | `entity_interaction_range` 基础 3.0 + 2.0 |
| 横扫 | 有（同剑） | 物品进入 `#minecraft:swords` 标签 |

横扫的判定在 NeoForge 里是 `ItemStack.canPerformAction(ItemAbilities.SWORD_SWEEP)`，
而 `IItemExtension.canPerformAction` 的实现就是 `ItemInstance.is(ItemTags.SWORDS)` ——
所以**只要把武器加进 `#minecraft:swords` 标签**，横扫就成立，不需要额外代码。
副作用是好事：这条标签同时把武器接进原版剑的整条附魔链
（`enchantable/melee_weapon` → `sharp_weapon` / `durability` / `fire_aspect` / `sweeping`）。

横扫伤害沿用原版剑的公式：`1 + 横扫比例 × 攻击力`，比例默认 0 → 每次横扫 1 点。
想让它更痛，给 `Attributes.SWEEPING_DAMAGE_RATIO` 加个修饰符即可。

暴击用的是 NeoForge 的 `CriticalHitEvent.setDamageMultiplier(2.0F)`。
已核对 26.3 的 `Player.attack` 字节码：它先 `CommonHooks.fireCriticalHit(...)`，
再对伤害做 `damage *= event.getDamageMultiplier()`，所以这个钩子是生效的。
倍率作用在「未暴击伤害」上，因此锋利等加成会一起翻倍（不是固定 16）。

合成表（key: S=木棍, L=皮革, R=星红锭；`pattern[0]` 是最上面一行）：

```
[ L ] [ R ] [ R ]
[ L ] [   ] [   ]
[ S ] [   ] [   ]
```

`pattern` 必须**每行 3 个字符、后两格是纯空格**：

```json
"pattern": ["LRR", "L  ", "S  "]
```

> 为什么不是 `["S ", "L ", "LRR"]`：26.3 要求各行等宽，参差的 pattern 会被直接判为
> 解析失败，并把整个 `minecraft:recipe` registry 变成 unbound。实测日志：
> `Failed to parse starreddebris:star_red_bloodline from pack mod/starreddebris`
> → `Unbound values in registry ... [starreddebris:star_red_bloodline]`。
> 用 3 字符等宽后同一格子布局下配方正常注册。

### 星红锭配方

配方一直在（`SSS / SDS / SSS`：中心钻石，其余 8 格星红碎片），
1.0.x 里就有。你「测试好像没有」的原因很可能是**配方书里没解锁**——
这版给所有配方补了原版同款的解锁进度
（`data/starreddebris/advancement/recipes/misc/*.json`），配方书里现在会正常出现；
即使不解锁，手动摆格子也能合成。

```
星红碎片 星红碎片 星红碎片
星红碎片  钻石   星红碎片
星红碎片 星红碎片 星红碎片
```

## 验证状态（1.1.2）

- ✅ **真机运行通过**：装进 PCL 的 `26.3-NeoForge_26.3.0.115` 实例启动客户端，
  日志 `Star Red Debris 1.1.2` 加载、`星红残骸模组已加载`、资源包 `mod/starreddebris` 加载、
  `Loaded 1869 advancements`（含新增 3 个解锁进度），
  **没有配方/战利品表/进度/标签的解析错误，没有模型或贴图告警，没有新 crash-report**。
- ✅ **编译通过**：按实例 version json 组 classpath（101 个库）+ javac。
- ❌ **`gradlew build` 本机仍跑不完**：`maven.neoforged.net` 不可达
  （`neoform-runtime` / `neoform` 在任何可达镜像上都 404）。产物由 `javac + jar` 生成，
  26.x 不混淆故无需 remap。
- ⚠️ **未做手操验证**：合成能否成功摆放、暴击打出 16 —— 需要真人进游戏按键，
  我没法在客户端里代打。数值是按上面表格的换算 + 官方 API 字节码核对的。

### 复现命令

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\Verify-Compile.ps1 `
  -VersionJson 'G:\mc\pcl\.minecraft\versions\26.3-NeoForge_26.3.0.115\26.3-NeoForge_26.3.0.115.json'
powershell -NoProfile -ExecutionPolicy Bypass -File tools\Package-Jar.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File tools\Launch-Test.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File tools\Make-Textures.ps1   # 重新生成武器贴图
```

## 历史修复

### 1.0.4 → 1.0.5：启动崩溃

`NullPointerException: Block id not set`。26.3 的 `BlockBehaviour.Properties` 在构造 `Block` 前
必须带 block id（`effectiveDrops()` 会 `requireNonNull`）。NeoForge 的
`registerBlock / registerSimpleBlock` 内部会 `properties.setId(...)`，而直接
`register(name, () -> new Block(Properties.of()...))` 绕过了这一步。
改用 `registerSimpleBlock` 后修复；第二行的 `unbound value` 是它的连锁反应。

### 1.0.3 → 1.0.4：26.3 移植

- 标签 `data/minecraft/tags/blocks/` → `tags/block/`（否则挖掘等级/铁镐要求失效）
- 补 `assets/…/items/*.json`（1.21.4+ 的物品模型定义）
- `worldgen/configured_feature/` → `worldgen/feature/`（26.3 改名，否则矿石不生成）
- ore 特征去掉 `config` 包装层、`state` 改字符串 id
- 配方 `ingredient` / `key` 改字符串 id
- 战利品表改 26.3 结构
- Java：`ResourceLocation` → `Identifier`；`CreativeModeTab.builder(Row, int)`；
  `withTabsBefore` 移除；`CreativeModeTabs` 常量 private 化
- 依赖区间 `[26.1]` → `[26.3,)`；版本号单一来源 `gradle.properties`
- 锭贴图 1024×1024 → 16×16

## 目录

```
src/main/java/com/starreddebris/StarRedDebris.java
src/main/resources/
  META-INF/neoforge.mods.toml
  assets/starreddebris/{blockstates,models,items,lang,textures}
  data/minecraft/tags/block/{mineable/pickaxe,needs_iron_tool}.json
  data/starreddebris/
    advancement/recipes/misc/{star_red_fragment,star_red_ingot,star_red_bloodline}.json
    loot_table/blocks/star_red_debris.json
    recipe/{star_red_fragment,star_red_fragment_from_blasting,star_red_ingot,star_red_bloodline}.json
    tags/item/star_red_repair_materials.json
    worldgen/{feature,placed_feature}/star_red_debris_ore.json
    neoforge/biome_modifier/add_star_red_debris_ore.json
tools/{Verify-Compile,Package-Jar,Launch-Test,Make-Textures}.ps1, tools/at-patch.js
art-src/                     原始 1024×1024 贴图留档
build/libs/starreddebris-1.1.2.jar
```

## 备注

- 星红血脉可用**星红锭**在铁砧上修复（`star_red_repair_materials` 标签）。
- 武器贴图由 `tools/Make-Textures.ps1` 的字符画生成，想换外观直接改那个数组重跑即可。

