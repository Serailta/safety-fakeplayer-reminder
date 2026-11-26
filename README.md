# STAHelp（safety-fakeplayer-reminder）

Minecraft **26.3 / Fabric** 的**纯客户端**小模组，面向 Carpet 生电服务器。

![STAHelp 全功能一图流](docs/STAHelp-全功能一图流.png)

全部功能一览（一张图）：[STAHelp-全功能一图流.png](docs/STAHelp-全功能一图流.png)

- 登录后显示服务器世界时间与现实时间；
- 玩家用 `/player <名字> spawn` 召唤假人时提示：
  **请规范使用假人，注意加载范围，保护机器，安全生产！**
- 玩家用 `/player <名字> kill` 击杀假人时提示：
  **感谢您为生产安全做出的贡献**；
- **同一个假人**的召唤提示与退出致谢分别计时：各自默认 5 分钟冷却，不同假人各自重新计时；
- 连续召唤多个不同假人时，检测到脚本行为并询问：
  **您似乎在执行脚本任务，是否将该系列假人名称加入提示屏蔽组。**
  可点击加入屏蔽组；加入后该前缀系列不再提示；
- 周日提示“今天是周日，有服务器重启任务：服务器重启在周一 06:05”，在线期间默认每 60 分钟重复一次；
- 召唤假人时读取 Carpet 的 TPS/MSPT，低于 **19.5 TPS** 或高于 **50 MSPT** 时给出性能告警；
- `/staFakeplayer worldtest` 通过 Servux + Carpet 获取 TPS、MSPT、实体数、怪物数和 mobcap 占用，并分析伪和平是否失效；
- 召唤 `bot_` 假人时同步弹出“本次上线已召唤 N 个假人”和可点击的 `[管理假人]`；管理页面是独立卡片式图形界面，采用贴近原版的按钮与弹窗贴图，支持搜索、全部/我召唤的/收藏三个视图、收藏排序、逐卡上线/停止/下线/召唤/动作/收藏动作；卡片高度会随收藏动作数量自动增加，右上角齿轮可直达 MaLiLib 配置页；
- 收藏卡片即使假人离线也固定显示；可在配置 `favoriteBots` 中预置默认收藏的假人并附带备注，随时可取消；
- 假人管理菜单默认组合键 **X+Z**（通过 MaLiLib 组合键实现）；也可以在“选项 → 控制 → 按键设置 → 杂项”中绑定一个单键作为备用；
- 本地玩家只发一个/多个问号时，自动在聊天中接一句 `、、？？？`、`、、qycwyq` 或 `、、发生什么事了？`；
- 提供从**左上角**开始布局的图形化设置界面，可开关各项提醒、调整冷却/间隔/重启时间、清空屏蔽组；
- 可选接入 **Cloth Config**：安装了 Cloth Config 时，Mod Menu / `/staFakeplayer gui` 使用统一的 Cloth 配置页；没有安装时回退到自带的轻量界面；
- 可选接入 **MaLiLib**：安装 MaLiLib 后，会在 MaLiLib 的配置切换器中注册 **STAHelp** 配置页，可与 MiniHUD、Tweakeroo、Litematica 的配置页互相切换；
- 自带彩色方块图标；可选接入 **Mod Menu**；管理面板默认组合键 **X+Z**，配置页保持默认未绑定（不占用 F8）。

---

## 重要说明：Servux 与“服务器时间”

原需求希望“从 Servux 获得服务器时间信息”。实际检查 **Servux 26.3 / 0.12.2** 的 HUD 数据包后确认：

> Servux 的 `HudDataProvider` / `ServuxHudPacket` 只提供出生点、种子、天气、TPS、mobcaps、数据记录器等字段，**没有服务器系统时间、世界时间或 wall-clock 字段**。

因此本模组无法从 Servux 读取时间，改用客户端本来就能收到的**原版服务器时间包**：

- 世界日/时间：`ClientLevel#getOverworldClockTime()`（服务端同步的 world clock，1 天 = 24000 ticks，0 tick = 06:00）；
- 现实时间/星期：客户端本地系统时钟；
- 模组不会伪造“来自 Servux”的时间。若以后 Servux 增加时间字段，可在 `SafetyFakeplayerReminder#sendLoginInfo` 中接入。

### TPS/MSPT 与服务器状况的数据来源

本模组同时使用两条数据链：

1. **Carpet / Tab 页脚**：召唤假人时的即时 TPS/MSPT 检查。Carpet 的 `/log tps` HUD 会把
   `TPS: 20.0 MSPT: 12.3` 写进玩家列表页脚，模组通过
   `PlayerTabOverlay#setFooter` 捕获。若缓存不足 30 秒，会尝试执行 `/log tps` 刷新。
2. **Servux `servux:hud_metadata`**：`/staFakeplayer worldtest` 使用 Servux 的
   `tps` 与 `mob_caps` 数据记录器，读取服务器 TPS/MSPT、各维度 mobcap、实体数量与
   敌对怪物数量。Servux 自身的指令是 `/servux`，并没有 `/log tps` 指令；
   `/log tps` 属于 Carpet。

`worldtest` 的协议流程是：客户端发送协议版本 3 的 metadata 请求，收到响应后订阅
`tps`、`mob_caps`，收到一次 logger tick 后结束本次统计。数据经过 gzip + 具名 NBT 根标签
传输，因此不需要把 Servux 作为编译/运行依赖。

如果客户端安装了 **MiniHUD**，它会先占用 `servux:hud_metadata` 的负载类型与接收器；
本模组不会重复注册同通道，而是复用 MiniHUD 已建立的 Servux 会话：通过
`HudDataManager` / `ServuxHudHandler` 发送 logger 请求，并轮询 MiniHUD 缓存的
TPS/mobcap 数据，从而避免 `ClassCastException / EncoderException` 和“注册被静默忽略”。
此时 worldtest 不会发送 unregister，以免把 MiniHUD 自己的 HUD logger 订阅一起清掉。
没有 MiniHUD 时，才使用本模组内置的最小协议实现。

要求：

- `worldtest` 需要服务端安装 **Servux 26.3 / 0.12.2 或兼容版本**，并允许当前账号读取 HUD 数据；
- 即时 TPS 检查需要服务端安装 **Carpet**，当前账号有 `/log` 权限，且 Tab 页脚没有被其他插件覆盖；
- 两者都没有时，召唤假人仍会正常提示，只是性能信息会显示“暂未获取”。

---

## 环境

| 项目 | 版本 |
| --- | --- |
| Minecraft | 26.3 |
| 加载器 | Fabric Loader ≥ 0.19.5 |
| Fabric API | 0.161.0+26.3 或更新（构建时使用 0.161.0+26.3） |
| Java | 25+ |
| 可选 | Mod Menu 21.x / Cloth Config 26.3.159 / MaLiLib 0.30.2+ |
| 服务端 | Carpet（`/player` 指令由 Carpet 提供） |

本模组是**客户端模组**，只需装在自己的客户端；服务端不需要安装。

## 安装

1. 构建或取得 `build/libs/safety-fakeplayer-reminder-0.1.0.jar`；
2. 放入客户端 `mods/`；
3. 同时放入 Fabric API；想从 Mod Menu 打开设置的话再放入 Mod Menu；
4. 启动 26.3 客户端。

控制台出现以下日志即加载成功：

```text
safety-fakeplayer-reminder loaded; config=06:05
```

## 使用

### 聊天提示与同一假人冷却

```text
/player Steve spawn
→ [假人安全提醒] 已召唤假人 Steve。请规范使用假人，注意加载范围，保护机器，安全生产！

/player Steve kill
→ [假人安全提醒] 已移除假人 Steve。感谢您为生产安全做出的贡献
```

同一个假人的召唤提示与退出致谢**分别计时**：各自默认 5 分钟冷却。
例如 `Steve spawn` 后 2 分钟再 `Steve kill`，召唤提示仍在冷却中不会重复，但**退出致谢会正常出现**；反之先 kill 再 spawn 也一样。
不同假人（如 `Alex`）不受 `Steve` 的计时影响，会重新提醒。阈值可在设置界面或 JSON 中调整。

### 连续召唤与屏蔽组

在默认 90 秒窗口内召唤 **3 个不同名字**的假人时，聊天栏会询问是否加入屏蔽组，并显示：

```text
[加入屏蔽组]    [忽略]
```

- 点击“加入屏蔽组”会执行 `/staFakeplayer mute <自动识别的前缀>`，把该系列加入配置；
- 加入后，所有以该前缀开头的假人都不再产生召唤/击杀/脚本提示；
- 点击“忽略”只忽略本次会话的该系列，不写入配置；
- 前缀由这组名字的最长公共前缀推导，并去掉末尾数字。例如 `bot_01`、`bot_02`、`bot_03` → `bot_`。

### 登录时间

进入服务器约 1.5 秒后，聊天栏显示：

```text
===== 假人安全提醒 =====
服务器时间：第 123 天 08:30（服务器时间包）
现实时间：2026-11-04 20:30:00（Asia/Shanghai）
提示：/staFakeplayer help 查看指令；设置快捷键默认未绑定。
```

周日的登录信息会追加：

```text
今天是周日，有服务器重启任务：服务器重启在周一 06:05。
```

周日在线期间，默认每 60 分钟再提醒一次。所有时间均使用客户端本地时区。

### 召唤假人时的 TPS/MSPT 检查

开启“召唤时检查 TPS/MSPT”后，每次召唤假人（未被屏蔽组屏蔽）会检查一次服务器性能：

- 若 30 秒内已经抓到 Carpet 的 Tab 页脚数据，直接使用缓存；
- 否则自动执行一次 `/log tps`，等待 Carpet 写出新的 Tab 页脚；
- 4 秒内没有拿到数据，提示检查 Carpet、`/log` 权限或 Tab 页脚是否被覆盖；
- 拿到数据后，若 **TPS < 19.5** 或 **MSPT > 50**，聊天栏提示：

```text
[假人安全提醒] 服务器性能告警：TPS 18.4（低于 19.5），MSPT 63.1（高于 50）。请谨慎召唤假人。
```

阈值可在 JSON 中调整：`tpsThreshold`（1–20）、`msptThreshold`（1–1000）。该检查是**提示**，不会阻止召唤。

### worldtest：服务器状况与伪和平

执行 `/staFakeplayer worldtest`（本地聊天只发一个/多个问号时也会自动触发）会输出一个精简面板：

```text
===== worldtest =====
TPS 20.00   MSPT 2.30
实体 1234   敌对 34/70   每玩家 1.7
实体增速 12.3/s
分析：性能正常 | 伪和平正常
```

- 只显示**实际拿到的数据**：没有 TPS、mobcap 或 EID 数据时，对应行直接省略，不再逐条打印“暂未获取”的来源说明；
- TPS 优先取 Servux；Servux 没有时自动使用 Carpet Tab 页脚数据；
- 实体数量为各维度 mobcap 当前值之和；敌对怪物为 `MONSTER` 分类当前值/上限；
- 每玩家敌对怪物数 = 敌对怪物数量 ÷ 全部在线玩家数（含 Carpet 假人）；
- `实体增速` 来自 Carpet TIS Addition 的 `/log entityIdCounter`，没有该数据时不显示；
- 分析行同时给出性能与伪和平结论：`敌对怪物 ÷ 在线玩家数 > 70` 为“伪和平正常”，`≤ 70` 为“失效中”。

数据订阅只取一次快照，收到后立即退订，避免服务端持续推送。worldtest 会等待 TPS 与
mob_caps **都到齐**（最长 5 秒）再输出，避免先拿到 TPS 就误报“没有 mob_caps”。
若 5 秒内没有响应，会提示检查 Servux、权限和 `servux:hud_metadata` 通道是否被其他模组占用。

### 问号聊天自动回复

开启“问号聊天自动回复”后，本地玩家在聊天中只输入 `?` 或连续多个 `?`/`？` 时，会自动随机回复：

```text
、、？？？
、、qycwyq
、、发生什么事了？
```

- 只监听**本地玩家发出的聊天**，不会替其他玩家回复，避免公共服刷屏；
- 默认 10 秒冷却，`questionReplyCooldownSeconds` 可调（1–300）；
- 自动回复本身不会再触发自动回复；
- “、、”前缀是**实际发送内容**，不是转义符；每次问号聊天还会同时自动执行一次
  `worldtest`（即使关闭自动回复开关，也仍会查询服务器状况）。

### 假人管理菜单

召唤任意 `bot_` 开头的假人时，除了安全提示，还会额外显示一行：

```text
[假人管理] 本次上线已召唤 2 个假人。  [管理假人]
```

点击 `[管理假人]`、按已绑定的“打开假人管理菜单”按键，或执行 `/staFakeplayer manage` 后，会打开独立的管理页面：

- 顶部统计：在线 `bot_` 总数、收藏数量、当前视图卡片数；
- **卡片布局**：每页固定 5 张，每张卡片两行：
  - 第一行：真正的 `★/☆` 收藏按钮、假人真实名字、`备注` 按钮和备注文字；
  - 第二行：`上线`、`停止`、`下线`、`召唤`、`动作`、`收藏动作`，都是可点击的按钮；
- **上线**：离线时发送 `/player <真实名字> spawn`，在玩家当前位置上线；
- **停止**：在线时发送 `/player <真实名字> stop`，停止当前动作；
- **下线**：在线时发送 `/player <真实名字> kill`，让假人下线；
- **召唤**：在线时先发送 `/player <真实名字> kill`，等待 1 秒让服务端清理，再发送 `/player <真实名字> spawn`；离线时直接 spawn。Carpet 的 spawn 默认使用指令来源位置，因此会出现在玩家身边；
- **收藏**：点击第一行的星标按钮固定/取消固定卡片；收藏卡片无论在线离线都保留；预置的默认收藏也可以取消；收藏视图右上角的 `↑`/`↓` 也是真实按钮，调整顺序后立即保存；
- **备注**：点击第一行的 `备注` 按钮打开标注窗口，备注仅保存在本机配置，不会发送到服务器；
- **搜索**：按名字、备注或原始召唤名过滤，输入即生效；
- **全部假人 / 我召唤的 / 收藏假人**：同一行的三个视图按钮；`全部假人`只显示当前在线的假人，不再混入离线收藏；既是“我召唤的”又是“收藏”的假人会同时出现在两个视图；`收藏假人`只按收藏列表显示，离线也保留；
- **分页**：`‹`/`›` 翻页，显示当前页/总页数；
- **名字对齐**：服务端会把 `/player 假人1 spawn` 自动更正为 `bot_1`。页面管理的是 Tab 列表里的真实 `bot_1`，并会在识别到改名时提示 `假人1 → bot_1`，避免继续对不存在的名字发指令；
- **动作**：打开该假人的二级动作面板，列出客户端可发送的全部 Carpet `/player` 子指令（上线、击杀、停止、使用、攻击、跳跃、丢弃、换手、快捷栏、骑乘、潜行、疾跑、视角、移动等）。固定参数直接做成按钮并排一行（如 `一次/持续`、`全部/主手/副手`、快捷栏 `1-9`、方向等），点击按钮立即执行；只有需要玩家自设的值才保留输入框：`interval` 类只填间隔数字（如 `20`，`interval` 关键字自动补上）。上线动作点击“参数...”打开分层编辑器：只能按 `坐标 → 朝向 → 维度 → 模式` 逐级叠加，可以从任意一层截断，不能跳级；也保留 `spawn in <模式>` 的仅模式写法。填好后点“确定”，发送 `player <名字> <动作> [参数]`；
- **卡片管理 / 分享**：底部 `管理` 打开卡片多选页；选中一张或多张卡片后点 `分享`，把假人的真实名字、备注和收藏动作压缩后发送到公共频道；内容短时一条发完，较长时自动拆成最多 8 片，公共文本形如 `玩家A 假人1/2 ab12cd:<压缩片段>`，发送前提示分片数，接收端首片提示“正在接收（共 N 片）”。装了 STAHelp 的接收端收齐后会看到可点击的 `[召唤]` / `[接收]`：召唤会先 kill 再在接收者身边 spawn；`[接收]` 在本机没有同名收藏时直接添加收藏、备注和收藏动作；已有同名收藏时才打开对比页，逐项展示本地/接收的备注与收藏动作，可选择保留本地、保留接收、同时保留（合并动作与备注）或取消接收。分享不会再自动弹出对比页；点击指令只带短 id，不重复假人名和 `player`，动作里也省略 `player <名字>`，由接收端还原；
- **收藏动作**：打开同一动作面板的收藏模式，所有参数按钮和“收藏”按钮只记录 `player <名字> …` 指令，不发送；返回管理页后，收藏动作会在对应卡片下方逐行显示，行首的 `x` 可删除该收藏，行尾“执行”按钮用于发送；
- **刷新 / 管理 / 服务器性能检查 / 全部下线 / 关闭**：底部按钮分别重新读取列表、打开卡片多选管理页、执行一次 worldtest 服务器体检（点击后自动关闭管理页，结果显示在聊天栏）、确认后下线所有在线 bot_、关闭页面；全部下线会先弹出“请确认机器状态再执行”的二次确认；
- 卡片名字为白色（在线）/灰色（离线）；右侧用小字标出“我召唤/服务器”和在线状态；卡片左侧色条按金 / 浅蓝交替排列，便于快速区分相邻卡片，备注文字和收藏动作行也跟随卡片主色（金 / 浅蓝）显示。

页面默认只显示名字以 `bot_` 开头的玩家。`假人名称前缀` 可在 MaLiLib / Cloth 配置中修改；把它清空后，页面会识别并显示服务器上的所有玩家，适合使用其他假人前缀或需要管理普通玩家的服务器。`/staFakeplayer killall` 是不经过页面、直接执行全部下线的等价指令。

### 管理面板快捷键

假人管理面板默认组合键为 **X+Z**，由 MaLiLib 的组合键系统提供；打开后不会暂停游戏。若 MaLiLib 未安装，可在“选项 → 控制 → 按键设置 → 杂项”中给 **“打开假人管理菜单”** 绑定一个单键作为备用。

> 管理页/动作页发送的是真正的指令包（`sendCommand`），不会把 `/player …` 当成普通聊天发出去。
> 需要 **Ctrl/Shift/Alt 组合键** 时，请到 MaLiLib 的 STAHelp 配置页顶部设置“组合键：打开设置 / 打开假人管理”；原版按键设置仍负责单键绑定。

### 假人任务

管理页右上角齿轮旁有 **假人任务** 按钮，打开任务列表。任务保存在本机配置中，不会上传服务器。

- **单假人任务**：假人名称可手动输入，也可点“从收藏选取”打开收藏列表选择；点“开始”时若该假人在线，会先弹出确认，确认后执行；离线则直接开始，通常由任务里的 `spawn` 动作负责上线。
- **多假人任务**：填写系列前缀和数量，例如 `bot_a` + `2` 得到 `bot_a1`、`bot_a2`。任务**不会自动上线假人**；请在动作列表里自行加入 `spawn` 动作，任务只按动作顺序发送指令。
- **动作配置**：点 `+ 添加动作` 打开“选择任务动作”面板（收藏动作界面），选一个动作后自动补一行；行内可修改指令片段（例如 `use`、`attack`、`spawn`）和延迟，执行时自动补成 `player <目标> <片段>`。不再需要独立动作库。
- **动作顺序**：每条动作行可用 `↑`/`↓` 调整顺序，`x` 删除。每个动作执行后等待该行填写的 tick 数，再执行下一条；最后一条动作的延迟也作为切换/循环前的间隔。
- **多假人模式**：配置页可在 `有序` / `并行` 间切换。有序 = 假人1 跑完整套动作后假人2 再开始；并行 = 先让所有假人各执行动作1，再一起执行动作2，依此类推。
- **延迟模式**：`延迟：独立` 使用每行动作的延迟；`延迟：统一` 忽略行内延迟，所有指令统一使用填写的 tick 间隔。
- **任务 HUD**：任务启动后左上角显示 `假人任务启用中`，包含任务名称、剩余指令数量、预估时间、循环数；任务发出的上下线/动作指令不会触发假人安全提示。
- **重复**：每个任务可设置重复次数，`0` 表示无限循环；正常结束后假人保持在线。
- **停止 / 下线**：运行中可点行内“停止”，会取消剩余动作并发送 `player <目标> stop`；行内“下线”会发送 `kill`，并终止这个任务的运行。
- **退出与续跑**：带着正在运行的任务退出服务器时，任务不会被删除，也不会向假人发送停止或击杀；下次登录会从下一条未执行的动作自动续跑。聊天栏会提示“您在有假人任务的情况下退出了服务器，默认继续任务”，点击消息里的 `[停止]` 可只取消剩余动作并让假人停止（不下线）。
- **分享任务**：在任务列表顶部 `管理` 中选中任务后点 `分享`，把任务名称、单/多假人配置、动作、延迟和并行/统一延迟设置压缩成公共消息。短任务一条发完；长任务会自动拆成最多 16 条，公共文本形如 `玩家A 任务1/3 ab12cd:<压缩片段>`，发送前提示“将拆分为 N 条”，接收端首片提示“正在接收（共 N 片）”。全部分片到达后，发送者和接收者都能看到 `[接收任务]`，点击复制到本机任务列表（保留原任务名、不自动启动）；若已有同名任务，会打开对比页选择保留版本，选择“同时保留”时接收任务自动加 `+1` 后缀。分片文本不重复任务名，以尽量缩短长度；动作过多或指令过长超过 16 片时红字提示先精简。
- **编辑**：任务名称默认 `任务N`，可改；支持复制、删除。任务列表每行的 `↑`/`↓` 直接调整任务顺序。运行中的任务不能编辑，需先停止。
- 任务列表支持分页；动作较多的任务在配置页内分页，每页最多 5 条并随窗口高度自动调整，延迟只填数字（tick）。

### 任务组与任务管理

- 任务列表顶部 `+ 任务组` 创建空组；任务组相当于文件夹，可同时收纳单/多假人任务和组合执行。根列表先显示所有任务组，再显示未分组组合/任务。点击组行 `进入` 只查看组内条目。
- 任务管理点击列表顶部 `管理`：可多选任务或任务组，执行 `加入任务组`、`移出任务组`、`分享`、`删除`。
- 组间移动会弹出 `复制 / 移动 / 取消`；运行中的任务不能移动或删除。
- 删除任务组只解散容器，组内任务与组合执行回到根列表，不会删除内容。
- 任务组分享会把组名、组内任务和组内组合执行一起压缩成公共消息；接收端显示 `[接收任务组]`，点击复制到本机。若本机已有同名任务组，会打开对比页：`同时保留` 使用唯一组名复制、`合并归一` 合并到本地组、`取消接收` 放弃；合并时遇到同名任务会逐个打开任务对比，遇到同名组合执行会对比两者成员任务名称后选择保留版本。组内组合的成员任务会重新映射到新任务 ID。
- 任务卡片/任务组支持多选管理；卡片“删除”只清除收藏和备注，不会下线假人，也不会删除服务器上的假人。

### 任务组合执行

任务列表顶部 **+组合执行** 打开 `任务组合` 编辑器。组合会作为一条任务显示在统一任务列表中，排在任务组之后、普通多假人/单假人任务之前。

- 顶部 `+已有` 选择已有任务；`+单假人任务` / `+多假人任务` 直接新建任务并加入组合，新任务会保存在普通任务目录。
- 每行可单独设置延迟，点 `↑` / `↓` 调整顺序，`x` 移出组合，`配置` 编辑成员任务。
- `统一延迟：开` 时所有成员使用同一个延迟；关闭后每行独立。组合循环 0 表示无限循环。
- 每个成员先按自身循环数完整执行，再等待该成员延迟，然后进入下一个成员；最后一个成员之后同样等待，再进入下一轮组合。
- 删除组合只删除组合本身，成员任务保留；运行中的组合不能编辑或删除。
- 组合支持分享；接收端会把成员任务一并复制，接收命令为 `/staFakeplayer rc <id>`。
- 组合 HUD 显示 `任务组合启用中`、组合名称、当前任务 X/Y、剩余指令数量、预估时间和组合循环数；断线恢复从当前成员继续。

### 客户端性能卡

- 管理页底部 `客户端检查` 打开横向性能卡；采集 CPU/GPU 具体型号、核心数、系统内存、游戏分配/已用内存、FPS、渲染/模拟距离、画质、窗口、实体/区块、维度/坐标、延迟、Java 版本、平均收包/发包数量等数据，不需要打开 F3。
- 卡片底部增加 F3+3 风格网络图表：`BANDWIDTH` 带宽图带 64B/s、1KiB/s、16KiB/s、1MiB/s 参考线与下行最小/平均/最大速率；品红柱为下行 B/s，青色折线为上行包速率 pkt/s（独立刻度）。`PING` 延迟图带 500ms 参考线与最小/平均/最大延迟，柱色从绿到黄再到红。延迟读取自原版 Ping 采样，不再只依赖 Tab 列表的单次延迟。
- 卡片采用赛博朋克霓虹风格：硬件/义体、NETRUNNER 游戏数据、FPS 与内存霓虹进度条、2077 风格自动评语。
- 左上角显示当前玩家头像；优先读取游戏已注册的实时皮肤纹理（兼容 CustomSkinLoader），失败时回退本机 `assets/skins`，不向第三方头像站发送 UUID。
- 卡片评语分两层：上层为 `JOHNNY // RELIC` 强尼评语（角色名英文、台词中文），下层为 `现代文 // V` 的正常文风配置评价；强尼台词按 CPU/GPU 型号与帧率分档，性能吃紧与旗舰配置各有对应台词。
- `保存卡片` 只渲染横向卡片本身，保存到客户端实例的 `screenshots/stahelp-performance-*.png`，不包含游戏背景。
- 分享仅指玩家自行对外发布截图；模组不再做客户端到客户端的性能卡分享。打码默认关闭，点击 `打码` 打开选项页，可分别勾选玩家名、服务器名、玩家头像、CPU 型号、GPU 型号、系统、内存、Java、FPS 与帧率曲线、Ping、网络速率与图表、游戏数据、评语；支持 `全选` 与 `全不选`。所有被勾选的数据统一用乱码/黑块替换；头像打码显示红色 `UNKNOWN / CYBERPSYCHO`。保存卡片时使用当前勾选项。

### 指令

所有指令都以 Fabric 客户端指令注册，**只在本地执行、不会发送到服务器**，因此服务器不需要安装本模组，且支持 Tab 补全。`/staFakeplayer help` 列出的每条指令都可以点击，只会填入聊天框，不会直接执行，方便确认后再发送。

| 指令 | 作用 |
| --- | --- |
| `/staFakeplayer help` | 显示全部指令与自动提醒说明 |
| `/staFakeplayer test` | 开启/关闭“周日模拟”；开启时立即显示一次周日提醒 |
| `/staFakeplayer worldtest` | 从 Servux + Carpet 获取 TPS、MSPT、实体/怪物/mobcap 数据并分析伪和平（含 Carpet TIS 实体增加速度） |
| `/staFakeplayer manage` | 打开在线 `bot_` 假人管理菜单 |
| `/staFakeplayer taskstop` | 停止当前假人任务：取消剩余动作并让假人停止，不下线 |
| `/staFakeplayer rtg <id>` | 接收聊天栏里的任务组分享（点击消息自动填入） |
| `/staFakeplayer killall` | 代理下线所有在线 `bot_` 假人 |
| `/staFakeplayer gui` | 打开图形设置界面（默认快捷键为空时的主要入口） |
| `/staFakeplayer mute <前缀>` | 把前缀加入屏蔽组 |
| `/staFakeplayer unmute <前缀>` | 从屏蔽组移除 |
| `/staFakeplayer ignore <前缀>` | 本次会话忽略该系列的脚本询问 |
| `/staFakeplayer list` | 查看所有屏蔽组 |
| `/staFakeplayer status` | 查看周日模拟、冷却和屏蔽组状态 |
| `/staFakeplayer reload` | 重新读取配置文件 |

`/staFakeplayer test` 是**逻辑上的周日模拟**：它不会修改服务器世界时间，只让模组按周日逻辑立即提示并开始按间隔重复；再次执行即关闭。

### 设置界面

打开方式：

- 执行 `/staFakeplayer gui`；
- 或安装 Mod Menu 后，在 Mod Menu 的模组列表里点本模组的设置按钮；
- 安装了 **Cloth Config** 时打开统一的 Cloth 配置页（含快捷键录制）；没有安装时打开自带界面；
- 安装 **MaLiLib** 后，还可以从 MaLiLib 的配置切换器（MiniHUD/Tweakeroo/Litematica 配置页左上角的下拉列表）选择 **STAHelp**，使用 MaLiLib 原生配置页；该页标题、分类和选项均为中文，并与 Cloth/JSON 共用同一份配置，保存后立即生效；
- 单键快捷键可直接在设置界面底部的“快捷键”区域点击按钮后按键录入，或到原版“按键设置 → 杂项”中自行绑定；**默认未绑定，不会占用 F8**；
- **组合快捷键**（例如 `Ctrl+Shift+K`）使用 MaLiLib 的 `KeybindMulti`：安装 MaLiLib 后打开 MaLiLib 的 STAHelp 配置页，顶部“组合键：打开设置 / 打开假人管理”可录制多键组合；组合键和单键互不冲突。

界面从屏幕左上角开始，分为“提醒 / 冷却与脚本 / 周日重启 / 性能与聊天 / 提示屏蔽组”五块，可调整：

| 设置 | 默认 | 说明 |
| --- | --- | --- |
| 登录时显示服务器时间 | 开 | 登录后显示世界日/时间、现实时间 |
| 召唤假人时提示 | 开 | `/player <名字> spawn` |
| 击杀假人时致谢 | 开 | `/player <名字> kill` |
| 检测连续召唤脚本 | 开 | 连续多个不同假人时询问是否屏蔽 |
| 同一假人冷却（分钟） | 5 | 1–1440，召唤提示与退出致谢分别计时 |
| 周日重启提醒 | 开 | 周日登录提示 + 在线周期提醒 |
| 周日提醒间隔（分钟） | 60 | 5–1440 |
| 重启时间（周一） | 06:05 | HH:mm，仅用于提示文字 |
| 召唤时检查 TPS/MSPT | 开 | 读取 Carpet Tab 页脚，异常时告警 |
| 问号聊天自动回复 | 开 | 本地玩家只发问号时随机接话 |
| 清空屏蔽组 | — | 立即清空当前草稿，保存后生效 |

配置保存于：

```text
config/safety-fakeplayer-reminder.json
```

示例：

```json
{
  "configVersion": 2,
  "loginTimeInfo": true,
  "spawnTip": true,
  "killThanks": true,
  "fakePlayerCooldownMinutes": 5,
  "sundayReminder": true,
  "sundayReminderIntervalMinutes": 60,
  "restartTime": "06:05",
  "scriptDetection": true,
  "scriptBurstCount": 3,
  "scriptBurstWindowSeconds": 90,
  "scriptPromptCooldownMinutes": 10,
  "mutedGroups": [],
  "tpsCheck": true,
  "tpsThreshold": 19.5,
  "msptThreshold": 50.0,
  "questionReply": true,
  "questionReplyCooldownSeconds": 10
}
```

> 旧版配置里的 `killThanksCooldownMinutes` 会被忽略；新版统一使用
> `fakePlayerCooldownMinutes`，但召唤提示与退出致谢各自维护独立计时器。

## 检测原理与边界

本模组只注入一个很小的客户端 Mixin，其余全部走 Fabric 客户端 API，不依赖服务端事件：

- 通过 Fabric `ClientSendMessageEvents.ALLOW_COMMAND` 在发送前捕获**本客户端**发出的 `/player <名字> spawn|kill`（返回 `true`，不拦截指令）；
- 通过 Fabric 客户端 Brigadier（`ClientCommandRegistrationCallback`）注册 `/staFakeplayer`，因此这些指令只在本地执行、支持补全，也不会发到服务器；
- 通过 `@Mixin(PlayerTabOverlay.class)` 捕获 Tab 列表页脚，解析 Carpet 写入的 TPS/MSPT；
- 通过 `servux:hud_metadata` 自定义负载订阅 Servux 的 `tps` / `mob_caps` 日志数据；
- 通过 `ClientSendMessageEvents.CHAT` 只监听本地玩家自己发出的聊天；
- 不做“所有玩家”的假人统计，也不会直接读取服务端 Carpet 的内部数据；
- 如果服务端拒绝 `/player` 指令（例如没有 `commandPlayer` 权限），提示仍可能出现，因为客户端只能看到自己发出了指令；
- 其他玩家召唤/击杀假人不会触发本客户端的提示；
- 屏蔽组按“名字前缀”匹配，可能误伤同前缀的普通玩家名；加入前请确认前缀；
- 周日/现实时间来自本机时钟，服务器时区不同或本机时间不准时会不一致；
- 重启时间只影响提示文字，不会自动执行重启或倒计时；
- 即时 TPS/MSPT 依赖 Carpet 的 Tab 页脚；页脚被其他插件覆盖、没有 `/log` 权限时会提示获取失败；
- `worldtest` 的实体/怪物统计依赖服务端 Servux；没有 Servux、没有 HUD 权限或通道被占用时会超时提示；
- `worldtest` 的“伪和平”按“敌对怪物数 ÷ 在线玩家数（含假人）> 70”判断；在线玩家数取自客户端 Tab 列表，若服务器插件隐藏了假人条目，比例会偏高，请结合 `/list` 复核。

## 构建

需要 JDK 25+。本仓库当前用 JDK 26 编译并输出 Java 25 字节码。

```bash
# 仓库自带 Gradle Wrapper（9.5.1），无需本机安装 Gradle
./gradlew build            # Windows: gradlew.bat build
```

> **编译期依赖 MaLiLib**：`build.gradle` 通过 `compileOnly files("libs/malilib-fabric-26.3-0.30.2.jar")`
> 引用 MaLiLib 的 API。该 jar 属于第三方作品，**不随本仓库分发**，请自行下载后放入 `libs/`：
> 从 [masa 的 MaLiLib 发布页](https://masa.dy.fi/t/mc+mf/malilib/) 或 Modrinth 取得对应
> `26.3-0.30.2` 版本并重命名为 `malilib-fabric-26.3-0.30.2.jar`。
> 只需要编译 STAHelp 时也可以临时移除该 `compileOnly` 行与 `MaLiLib*.java` 源文件。

产物：

```text
build/libs/safety-fakeplayer-reminder-0.1.0.jar
```

> 构建脚本使用 Loom 1.17.21、Fabric Loader 0.19.5、Fabric API 0.161.0+26.3。若使用系统 Gradle，建议 Gradle 9.5.1；1.17+ Loom 需要 Gradle JVM 25。

## 目录

```text
mcMOD/
├─ build.gradle
├─ gradle.properties
└─ src/main/
   ├─ java/com/wong/safety/
   │  ├─ SafetyFakeplayerReminder.java   事件、提示、冷却、周日、脚本检测
   │  ├─ ClientCommandHandler.java       /staFakeplayer 客户端指令
   │  ├─ SafetyConfig.java               JSON 配置
   │  ├─ SafetyConfigScreen.java         26.3 左上角配置界面
   │  ├─ TpsMonitor.java                 Carpet Tab 页脚 TPS/MSPT、EID、mobcaps 解析
   │  ├─ ServuxWorldtest.java             Servux hud_metadata / worldtest 报告
   │  ├─ QuestionResponder.java          本地问号聊天与 worldtest 自动触发
   │  ├─ FakePlayerMenu.java             在线 bot_ 假人数据、收藏与管理指令队列
   │  ├─ FakePlayerManagementScreen.java 原版风格卡片式假人管理页面
   │  ├─ FakePlayerActionScreen.java     单假人 Carpet 动作面板
   │  ├─ FakePlayerTagScreen.java        假人备注编辑页
   │  ├─ ClothConfigScreen.java          Cloth Config 可选配置页
   │  ├─ MaLiLibConfigScreen.java        MaLiLib 原生配置页
   │  ├─ MaLiLibIntegration.java         MaLiLib 配置切换器注册
   │  ├─ ModMenuIntegration.java         Mod Menu 可选入口
   │  ├─ FakePlayerTask.java             假人任务数据
   │  ├─ FakePlayerTaskCombo.java        任务组合数据
   │  ├─ FakePlayerTaskStore.java        任务/目标/保存
   │  ├─ FakePlayerTaskManager.java      任务运行器与 HUD 状态
   │  ├─ FakePlayerTaskHud.java          左上角任务进度 HUD
   │  ├─ FakePlayerTaskListScreen.java   任务列表
   │  ├─ FakePlayerTaskTypeScreen.java   单/多假人选择
   │  ├─ FakePlayerTaskConfigScreen.java 任务配置
   │  ├─ FakePlayerTaskComboEditScreen.java 任务组合配置
   │  ├─ FakePlayerFavoriteScreen.java   收藏假人选择/管理
   │  └─ mixin/
   │     └─ PlayerTabOverlayMixin.java    捕获 Tab 页脚
   └─ resources/
      ├─ fabric.mod.json
      ├─ safety-fakeplayer-reminder.mixins.json
      ├─ assets/safety-fakeplayer-reminder/icon.png
      └─ assets/safety-fakeplayer-reminder/lang/{zh_cn,en_us}.json
```
