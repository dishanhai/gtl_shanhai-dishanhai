# 星光致谢 · GTSH 5.0

星光致谢展示 GTSH 赞助记录。无需绑定 Minecraft 账号，赞助不影响玩法、进度、权限或服务器数据。游戏客户端仅下载公开快照，查询爱发电和管理展示范围由创作者在受限环境中完成。

**合入代码不会自动启用 Pages。** 使用 [GTSH 工作流](../.github/workflows/afdian.yml)前，先核对公开授权和项目范围。GitHub 环境、站点、单次发布和定时更新分别配置。发布会替换整站，只有站点专用于此名单时才能采用该流程。

## 查看致谢

在支持此功能的客户端，从全域知识中枢的集团档案打开「星光致谢」。在「星海」和「赞助墙」按署名浏览，在「感谢记录」逐笔查看，在「关于赞助」查看展示说明和联系方法。搜索只匹配公开名称。同名账号各自保留，不能据此认领记录。

进入世界时，流星优先显示有效的在线名单。首次联网失败或未开启联网时，若此客户端从未接收过有效名单，流星可直接使用随包提供的历史资料，无需逐人确认。图案旁依次显示历史赞助者昵称、档位与累计实付、赞助日期。赞助墙和感谢记录只使用在线数据。

在线名单未提供的字段保持隐藏。关闭分档特效时使用通用星芒。只有同时显示累计金额和分档特效时，金额才参与尾迹强度计算。在没有可展示记录时，[加载页](../src/main/java/com/dishanhai/gt_shanhai/client/loading/SponsorMeteor.java)只绘制无文字的手绘星芒。宽屏上下错开，窄屏只使用顶部，空间不足时优先显示进度。减少动效会固定位置、亮度与印版。关闭「进入世界时显示赞助流星」会一并关闭环境流星，仍可联网查看赞助墙。

## 展示偏好与隐藏

默认展示模式覆盖本项目符合条件的历史与后续赞助。按爱发电下单账号核对私信，人工登记匿名、改名、逐项隐藏或恢复要求。不得直接导入原有内置名单，也不要以昵称匹配私信和订单。自动回复仅做说明，无法自动处理私信。旧邀请曾说明未回复默认匿名，更新自动回复不会更改已发送的消息。发布前须核对先前承诺、平台可公开范围和排除项，不能把未回复记作已同意。

感谢记录按账号在本项目统计范围内的有效订单重建。同一天的多笔记录分别保留。记录页按已知日期倒序列出，未标日期的记录列在后面。没有具体赞助日期时使用「未提供日期」。重新打开页面不会创建新事件，也不会写入工程贡献或游戏成就。

### 固定方案自动回复

> 谢谢你为山海发电！GTSH 星光致谢上线后，流星、赞助墙和感谢记录将默认展示你的爱发电昵称、赞助档位、累计金额、日期和次数，并使用分档特效。范围含本项目历史及后续有效赞助，名单可公开下载。想隐藏全部信息，请随时私信回复「匿名」。也可私信指定署名、要隐藏的项目或关闭特效。已下载的副本可能保留。

## 私有配置

以下六项对应 [Actions 工作流](../.github/workflows/afdian.yml) 的 `afdian-sync` 环境 Secrets。按[爱发电开发者说明](https://guide.afdian.com/creator/developer)在创作者后台获取凭据。创作者 ID 用于签名，授权键取自下单人，方案 ID 用于划定 GTSH 范围。三者不可互换。不要把真实配置写入仓库、客户端、公开目录、工单、工作流输入或日志。按 [GitHub Secrets 限制](https://docs.github.com/en/actions/reference/security/secrets)，每项最多 48 KB。超限先暂停导入，不能截断名单。

| 名称 | 填写规则 |
| --- | --- |
| `AFDIAN_USER_ID`、`AFDIAN_TOKEN` | 爱发电创作者的 API 凭据。查询时必需。仅同步进程使用。 |
| `AFDIAN_CONSENTS` | 默认展示使用 `{"overrides":{}}`，只在 `overrides` 内按下单账号 `user_id` 登记例外。空白、非法类型、重复键和未知字段会中止同步。明确填写 `{}` 表示撤回全部署名。 |
| `AFDIAN_EXCLUDE_IDS` | 以英文逗号分隔账号 ID。命中即不公开，优先于确认。无排除项填小写 `none`。 |
| `AFDIAN_EXCLUDE_ORDERS` | 以英文逗号分隔已核实需排除的订单号 `out_trade_no`，按完整字符串匹配。无排除项填小写 `none`。 |
| `AFDIAN_PLAN_IDS` | 以英文逗号分隔本项目允许的方案 ID，例如 `plan_a,plan_b`。保留需要统计的历史方案。仅当全部自选赞助均属于本项目时，才加入 `custom` 匹配空方案 ID。不能仅凭金额判断归属。 |

以下示例使用虚构账号。第一位固定署名并隐藏金额和档位，第二位匿名，其他符合条件的账号跟随爱发电昵称。

```json
{
  "overrides": {
    "example_user_a": {"displayName": "山海旅人", "showAmount": false, "showTier": false},
    "example_user_b": {"anonymous": true}
  }
}
```

默认跟随爱发电昵称，`displayName` 可替换为固定署名。`showAmount`、`showDates`、`showTier`、`showEffects` 默认开启，只接受 JSON 布尔值。隐藏档位同时关闭分档特效，单独关闭特效仍可显示档位。隐藏日期后仍能看出次数，如需隐藏次数请隐藏整行。`anonymous: true`、`confirmed: false`、禁用昵称且没有指定署名、账号排除均隐藏整行。只有恢复默认展示时才删除对应例外。

兼容直接以账号为键的旧版白名单。旧格式仅收录已确认且未匿名的账号，未选字段保持关闭。不要直接将旧白名单嵌入 `overrides`，迁移时应逐项保留原有隐藏选择。私下维护账号、私信时间、展示范围和变更凭据，切勿将私信或订单详情写入公开文件。

## 从订单到公开文件

[查询器](../tools/afdian/api.py)通过 HTTPS 签名调用爱发电的[订单与赞助者接口](https://guide.afdian.com/creator/developer)，逐页获取完整记录。订单号去重，按下单账号 ID 关联资料。分页缺失、数量漂移或同一 ID 内容冲突会终止本轮。[同步器](../tools/afdian/sync.py)仅统计交易成功、常规赞助且实付为正的订单。售卖、失败或零元兑换均不计。多月订单按整单计一次。这里展示历史支持，不能用来判断当前会员资格。

**退款和争议按订单处理。** 创作者在平台人工核实后，只将对应订单号追加到 `AFDIAN_EXCLUDE_ORDERS`，再重新同步并核对。例如同一账号有两笔虚构订单 `example_a` 和 `example_b`，仅后者已退款，则填写 `example_b`。感谢记录、累计金额、档位和特效会按剩下的 `example_a` 重新计算。若已无有效记录，该账号不再展示。此操作只影响公开致谢，不发起退款，也不修改爱发电实际订单。

公开的 `sponsors-v2.json` 为全量快照，最多 512 KiB。顶层含 `schemaVersion`（固定为 2）、`revision`（生成时的 Unix 毫秒）、`generatedAt` 和 `expiresAt`（UTC，精确到秒，相隔 24 小时）及数组 `sponsors`。每个公开账号一行，示例如下。

```json
{"name":"山海旅人","records":["2026-01-12","","2026-02-01","2026-02-01"]}
```

- `records` 每笔一项，按平台订单创建顺序从旧到新，保留同日多笔。允许日期时优先采用该笔支付时间，其次创建时间，按 UTC+8 取日。缺少逐单时间或未授权时保留空字符串，不从订单号、首次赞助时间或到期时间推算。
- `showAmount` 允许写出以分为单位的累计实付 `totalFen`。仅累加 `total_amount`，不乘月份或采用折前金额。
- `showTier` 允许写出历史档位集合 `tiers`，按公开值排序去重。选择自选发电时为 `custom`，无法核实名称时为 `unknown`，未映射的新名称通过 `label` 展示。
- `showEffects` 允许写出最近一笔有效订单的 `effect`。奶茶、高级、超级、MAX、自选分别为 `tea`、`advanced`、`super`、`max`、`custom`，未识别的使用 `unknown`。此项与公开历史档位相互独立。
- 文件不含账号 ID、订单号、头像、留言或收货信息。公开署名和方案名称仍需人工核对，避免其中包含联系方式等隐私内容。

## 真实授权同步和 Pages 上线顺序

发布前按下列顺序核对。所有命令均从仓库根目录运行。模拟测试需要 Python 3.11 或更高版本，仅使用标准库。运行 `python -B -m unittest discover -s tools/afdian` 可离线检查签名、分页、授权筛选和发布条件。真实查询、修改远端配置、公开发布与启用定时同步均须在相应授权范围内进行。

### 1. 准备私信授权与私下对账

1. 对照私信、创作者后台和有效订单核实付款账号、方案归属、历史与后续授权范围。新方案和跨项目的自选订单默认不纳入。按上表登记，退款单先排除。不要把真实示例写进版本控制。
2. 经许可后，在受控环境注入六项变量，执行 `python -B tools/afdian/sync.py --pages --check`。默认展示模式会实际查询爱发电，在内存中生成同格式快照并检查大小。旧白名单无有效账号或明确紧急清空时跳过查询，此时凭据尚未验证。
3. 旧版白名单出现未匹配授权时预检返回 1，私下核对账号 ID、白名单、退款排除及平台分页。该检查提示需要复核的记录，不会打印人名或订单号。正式重建会按剩余有效订单移除没有合格订单的账号，允许退款后正确清空。上线前须先解释预检中的每项差异。
4. 需要逐项比对时，仅在仓库之外、本人可访问的私有目录执行 `python -B tools/afdian/sync.py --pages --once <私有目录>`，将占位符替换为实际路径。按私信逐人对照名称、笔数、实付、日期、档位和特效，核实匿名者完全缺席。该命令写出候选文件，不上传，禁止将私有目录作为站点根目录。

### 2. 准备 GitHub，开关保持关闭

1. 确认 [GTSH](https://github.com/dishanhai/gtl_shanhai-dishanhai) 默认分支为 `master`，已包含 `.github/workflows/afdian.yml`、`tools/afdian/` 下的 Python 脚本、测试和 `index.html`。审查该分支的修改权限及工作流，确认未包含历史导出，并允许工作流使用所需的 GitHub 官方动作。手动触发依赖[默认分支已有工作流](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#workflow_dispatch)。
2. 在[环境配置](https://github.com/dishanhai/gtl_shanhai-dishanhai/settings/environments)中为私有查询和公开部署分别设置受限环境 `afdian-sync` 和 `github-pages`。两个环境都选择 Selected branches and tags，各只加一条 Branch 类型的 `master`，不允许同名 Tag 或通配符。参见 [GitHub 环境规则](https://docs.github.com/en/actions/reference/workflows-and-actions/deployments-and-environments)。
3. 六项 Secrets 只写入 `afdian-sync`，不在仓库级或同名变量中重复配置。公开仓库的日志和制品可能被查看。两个发布开关 `AFDIAN_PAGES_ENABLED` 和 `AFDIAN_SCHEDULE_ENABLED` 只用[仓库 Variables](https://github.com/dishanhai/gtl_shanhai-dishanhai/settings/variables/actions)，起初均不设置或填小写 `false`。
4. 在 Actions → GTSH Afdian credits → Run workflow 新建运行，分支选 `master`，模式保持默认 `check`。此模式校验运行提交 SHA 与当前 `master` 分支顶端一致，禁止重跑旧任务。分支有新提交时请重新发起。检查通过时应看到模拟测试和内存对账成功，暂存、制品上传及 `deploy` 均跳过。此步无需启用 Pages，也不会替代逐项私下核对。
5. 另行取得站点配置授权并核实整站用途后，在 [Pages 设置](https://github.com/dishanhai/gtl_shanhai-dishanhai/settings/pages)将 Build and deployment → Source 设为 GitHub Actions，确认公开访问、强制 HTTPS、默认域名和项目路径，复查环境分支限制。无需创建 `gh-pages` 分支或额外站点工作流。参见[官方来源设置](https://docs.github.com/en/pages/getting-started-with-github-pages/configuring-a-publishing-source-for-your-github-pages-site)。
6. 在已登录且有权查看仓库配置的 GitHub CLI 环境中运行 `python -B tools/afdian/check_pages.py`。[只读检查](../tools/afdian/check_pages.py)只向固定仓库发起 GET，密钥仅查名称。预发时应全部通过，两个开关显示 `[OFF]`。退出码 1 表示有项目未通过或无法确认，需核对读取权限及具体失败项。此检查无法判断授权真伪、站点用途、凭据内容或接口是否可用。

### 3. 单次发布与线上验收

1. 取得公开授权并确认名单仍符合最新回复后，设置 `AFDIAN_PAGES_ENABLED=true`，保持 `AFDIAN_SCHEDULE_ENABLED=false`。运行 `python -B tools/afdian/check_pages.py --require manual`。该模式要求发布开关开启且定时开关关闭。通过后从 `master` 新建一次 `publish` 运行。与 `check` 一样，发布拒绝旧任务重跑和过时的提交。
2. 导出前复核 [Pages API](https://docs.github.com/en/rest/pages/pages#get-a-github-pages-site) 返回公开站点、`build_type=workflow`、强制 HTTPS、客户端默认根地址，以及运行提交仍为 `master` 最新提交。站点首页按[入口要求](https://docs.github.com/en/pages/getting-started-with-github-pages/creating-a-github-pages-site#creating-your-site)设置。发布目录仅含静态 `index.html` 和 `sponsors-v2.json`。仅 [部署任务](https://docs.github.com/en/pages/getting-started-with-github-pages/using-custom-workflows-with-github-pages)获得 `pages: write` 和 `id-token: write`。上传制品本身就可能公开，必须在启动发布前完成署名核对。
3. 确认 `snapshot`、上传和 `deploy` 均成功。从外部直接请求 `https://dishanhai.github.io/gtl_shanhai-dishanhai/sponsors-v2.json`，须返回 200，无重定向，版本号递增，未过期，内容与当次授权完全一致。确认旧 `sponsors.json` 不可访问。客户端开启联网并刷新，复核流星、赞助墙、感谢记录、同名区分、匿名和每项可选字段。部署成功与客户端收到新版本分开记录。
4. 获准开启定时任务后，另设 `AFDIAN_SCHEDULE_ENABLED=true`，运行 `python -B tools/afdian/check_pages.py --require scheduled`。两项开关同时开启才会定时发布。按 UTC 每小时第 7、22、37、52 分钟调度。核对至少一次全新定时运行和公开版本变化。若环境要求人工审批，定时任务也需等待。按 [GitHub 调度说明](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#schedule)，运行可能延迟或被丢弃，公开仓库连续 60 天无活动还可能停用定时任务。

### 4. 变更、撤回和故障恢复

- 先暂停定时同步，检查正在执行、排队和等待审批的旧任务，防止其继续发布旧许可。授权改变后重新发起任务。环境密钥在任务开始时读取，执行中的任务不会自动更新。不要恢复含有旧署名的历史制品。
- 改名时换成确认过的 `displayName` 并移除 `useNickname`。匿名或撤回时设为匿名或加入排除名单。默认展示模式下删除例外会恢复展示。退款仅排除对应订单。先预检，获准后重新发布，核对公开 JSON 与客户端均不再显示已撤回字段。
- 查询或写入失败会保留旧文件。部分撤回仍需查询其余订单。上游不可用时，如获准紧急清空，将 `AFDIAN_CONSENTS` 明确设为 `{}`，新建一次发布，不依赖平台凭据即可生成有效空名单。核对新版本的 `sponsors` 为 `[]`。恢复时重新核查展示规则，保留匿名和逐项隐藏设置。
- **关闭开关、删除密钥、预检成功和等待 24 小时都不会清除站点文件。** 需要停用时先验证空名单已生效，再关闭两项开关。旧制品、下载副本、旧版 JAR、截图和缓存需分别处理，不能保证全部收回。
- 如采用原有自托管进程，建议也传 `--pages` 强制项目过滤和明确署名。默认展示模式始终要求配置方案和两项排除规则。仅旧版白名单在未传此参数时允许省略方案。去掉 `--once` 后每轮等待 900 秒，变更环境变量必须重启该进程。

## 客户端迁移和离线行为

客户端设置保存在 `config/gt_shanhai/client/loading_animation.json`。新装默认开启 `sponsorOnline` 与 `sponsorMeteors`。原默认地址的 `sponsors.json` 自动切换到同站点的 `sponsors-v2.json`，自定义 `sponsorFeedUrl` 保留，需手动切换为兼容地址。原空地址保持关闭。旧配置缺少 `sponsorOnline` 时沿用 `world` 的开关状态。旧站点文件需由管理者另外核查并撤下。

下载器在后台请求公开快照，连接限时 3 秒，总等待限时 8 秒，拒绝重定向。游戏客户端不持有爱发电凭据。名单管理器启动后按 15 分钟间隔刷新，发起刷新后 30 秒内限制手动请求。刷新失败时仅可继续显示仍在有效期内的内存快照。有效期从生成时算起，最长 24 小时，重新下载旧文件不会续期。过期、收到有效空名单或关闭联网时停止显示原署名。名单不写入存档或磁盘缓存，也不回退到旧版内置名单。

同一进程和地址中保留最后收到的有效版本号与文件摘要，拒绝旧版本、同版本不同内容及过期回包。重启不保留摘要。重新启用后若版本未变，服务端须提供完全相同的文件。

历史表缺少稳定账号标识，不能按昵称推断撤回或补齐字段。[名单管理器](../src/main/java/com/dishanhai/gt_shanhai/client/loading/SponsorRoster.java)收到首份有效在线名单（包括空名单）后，整份停用内置资料，并在客户端配置目录写入不含个人信息的空文件 `sponsor_feed_seen`。此后即使断网、过期、切换地址或重启，也不会重新显示旧表。若配置目录不可写，跨重启保护无法保证。

[Forge 构建](../build.gradle)从本地 `src/main/resources/assets/gt_shanhai/loading/sponsors.json` 提取昵称、日期、实付分和档位，按档位生成图案，写入运行包中的 `assets/gt_shanhai/loading/meteor_history.json`。原始导出仍由 Git 和打包任务排除。缺少本地输入时生成空表，干净检出的构建默认无历史署名。持有 JAR 的人可读取这些字段。在线撤回无法改写已分发的 JAR，也无法通知从未联网的客户端。再次打包前应在本地输入中同步移除已撤回或要求隐藏资料的条目。

## 验收清单

| 场景 | 通过条件 |
| --- | --- |
| 模拟数据 | 重复订单不重复计数，同名账号彼此独立。默认展示模式不要求逐人登记。匿名、排除项和项目范围外的订单均不公开。 |
| 私下预检 | 默认展示模式即使没有例外也查询，紧急清空跳过查询。日志无个人信息、凭据和付款详情，`check` 不生成发布制品。 |
| 发布限制 | 在合成数据或隔离环境核查开关组合。关闭发布时不得上传，定时关闭时不得自动发布。旧任务重跑、提交已落后或站点地址不符时，相应检查失败。 |
| 公开站点 | 获准发布后核对静态首页、直连 JSON、版本号、有效期和逐项授权。验证未授权字段在文件中完全缺席。 |
| 客户端 | 在线名单生效时流星与赞助墙一致。内置名单仅用于流星。按昵称搜索可区分同名记录，滚轮和 Page Up、Page Down 可翻页，返回可退出详情。检查三语、窄窗口、长名称、键盘焦点、旁白、高对比及减少动效。 |
| 失效与撤回 | 使用合成快照验证无效响应、断网、过期、旧版回包、同版冲突和空名单。撤回后核对客户端不再显示对应署名或字段，关闭联网后不再请求名单。 |

分别记录模拟检查、真实对账、站点发布和客户端验收结果。公开报告只写通过条件和未验证范围，含真实署名、订单或配置详情的核对材料应保存在受限位置。

### 5.0.Alpha.8 进入世界流星复验

- 工作树基于 `9bbbc1fbb2681ac4b45c4798213ee4026deb7210`，含其他未提交的加载背景等改动。入口为「02 / 进入世界」，简中，2560 × 1600，GUI Scale 4。改动前的参考来自 Alpha.7 隔离截图 `build/starthanks/qa/run2/screenshots/sample-motion-0.png` 和 `sample-motion-1500.png`，只作构图参考。当前版本使用同包关闭流星的画面对照。
- [同步测试](../tools/afdian/test_sync.py)覆盖无逐人登记的默认展示、匿名、隐藏、账号与订单排除、旧白名单和空名单撤回。[流星测试](../src/test/java/com/dishanhai/gt_shanhai/client/loading/SponsorMeteorTest.java)检查错峰移动、减动定帧、窄窗口和原有轮换。爱发电工具测试 31 项、客户端赞助测试 36 项均通过。`FULL_NATIVE fullTest` 通过，JVM 4,436 项通过、6 项跳过。
- Forge 47.4.16 隔离候选使用合成订单和本机 HTTPS 快照，JAR SHA-256 为 `113e9eaa2ca9923104767313c8d17da8b42ae2d0ac0c6ea54df63bbfb6d25813`。`verifyModJar` 通过，已核实实际加载来源，未打包赞助名单。首次 7 GiB 堆取得加载截图后内存耗尽，未完成全部对照。
- 11 GiB 堆复验使用同一候选包。合成名单在实际加载页显示昵称、档位、累计金额与日期，隐藏金额和日期后保留档位，隐藏档位后改用通用星芒。测试脚本刷新时发生变量重声明，改用独立空名单启动。空名单运行取得 5 张现场图和 12 张定时采样，验证无署名星芒、关闭流星、关闭联网及减动表现。减动模式在 1.5 秒与 7 秒时上下流星区域像素一致。运行中收到空名单的即时撤回由名单单元测试覆盖，未完成同进程画面对照。
- 待验收项包括真实接口对账、站点发布后的下载、多人联机和其他语言的现场画面。本次不变更发布和定时同步开关。

### 5.0.Alpha.8 恢复历史流星信息

- 基线为 `9bbbc1fbb2681ac4b45c4798213ee4026deb7210` 及工作树已有的无文字星芒改动。用户在「02 / 进入世界」的裂陨背景截图中只见星芒，裁图保存在本地 `build/meteor19/baseline.png`，原 GUI Scale 未知。目标沿用现有三语昵称、档位、金额与日期模板，无文案或设定变更。
- Forge 1.20.1 的 `releaseJar`、`verifyModJar` 通过。候选 `build/meteor19/forge/libs/gt_shanhai-5.0.Alpha.8.jar` 的 SHA-256 为 `84cc59b13f0a39bfa400fc7c0c2e072601883b9c30146ef9da9cf50c8c14e359`。直接加载成品内的解析类，读出 13 位历史赞助者、14 笔记录和 5 种图案。逐行核对展示字段，原始导出未入包。
- 加载模块 130 项测试全部通过，其中赞助相关 39 项。覆盖流星开关、首次断网、在线替换、字段隐藏、空名单、过期及重启。文案扫描零错误，检查器 6 项测试通过。未运行全库回归，未发布或部署。
- 待验收：隔离 Forge 简中 2560 × 1600、GUI Scale 4 下的裂陨背景、轮换、减动和关闭流星。97 个依赖和候选包预检通过，复查仅有 1.90 GiB 可用内存，未满足隔离脚本的 12 GiB 启动条件，未启动游戏。未核对线下匿名及撤回请求。
