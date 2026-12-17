---
id: gt_shanhai:star_lifter
title: 摘星者
subtitle: 恆星解構及採集基礎設施
designation: STELLAR HARVESTER
cover_type: engineering
revision: R01
department: gt_shanhai:heavy_industries
knowledge_level: K3
classification: public
archive: UUHI-STC-001
indexes:
  - type: item
    target: gt_shanhai:star_lifter
    anchor: overview
    category: overview
    priority: 100
  - type: block
    target: gt_shanhai:star_lifter
    anchor: overview
    category: overview
    priority: 100
  - type: block
    target: gt_shanhai:star_lifter
    anchor: structure
    category: engineering
    priority: 95
  - type: block
    target: gt_shanhai:star_lifter
    anchor: stellar_knowledge
    category: mindmap
    priority: 87
  - type: machine
    target: gt_shanhai:star_lifter
    anchor: stellar_operation
    category: process
    priority: 82
  - type: machine
    target: gt_shanhai:star_lifter
    anchor: research
    category: research
    priority: 81
  - type: structure
    target: gt_shanhai:star_lifter
    anchor: structure
    category: engineering
    priority: 95
  - type: recipe
    target: gt_shanhai:stellar_deconstruction/stellar_harvest
    anchor: process
    category: process
    priority: 100
  - type: machine
    target: gt_shanhai:star_lifter
    anchor: stellar_capture_demo
    category: operations
    priority: 70
  - type: block
    target: gt_shanhai:star_lifter_magnet
    anchor: magnetic-coupling
    category: engineering
    priority: 100
  - type: block
    target: gt_shanhai:star_lifter_magnet
    anchor: structure
    category: engineering
    priority: 87
  - type: component
    target: gt_shanhai:star_lifter/hatch
    anchor: energy
    category: process
    priority: 100
  - type: component
    target: gt_shanhai:star_lifter/core
    anchor: telemetry
    category: operations
    priority: 78
  - type: block
    target: gt_shanhai:star_lifter_beam
    anchor: materials
    category: engineering
    priority: 90
  - type: block
    target: gt_shanhai:star_lifter_armor
    anchor: materials
    category: engineering
    priority: 90
  - type: block
    target: gt_shanhai:star_lifter_ceramic
    anchor: materials
    category: engineering
    priority: 90
  - type: block
    target: gt_shanhai:star_lifter_socket
    anchor: materials
    category: engineering
    priority: 90
  - type: block
    target: gt_shanhai:star_lifter_conduit
    anchor: energy
    category: engineering
    priority: 90
  - type: block
    target: gt_shanhai:star_lifter_extractor
    anchor: materials
    category: engineering
    priority: 90
  - type: block
    target: gt_shanhai:star_lifter_stellar
    anchor: materials
    category: engineering
    priority: 90
  - type: block
    target: gt_shanhai:star_lifter_terminal
    anchor: materials
    category: engineering
    priority: 90
  - type: block
    target: gt_shanhai:star_lifter_interface
    anchor: materials
    category: engineering
    priority: 90
  - type: block
    target: gt_shanhai:star_lifter_manifold
    anchor: materials
    category: engineering
    priority: 90
  - type: block
    target: gt_shanhai:star_lifter_inner_latch
    anchor: materials
    category: engineering
    priority: 90
tags: [恆星, 巨構, 採集]
aliases: [恆星採集器,Star Lifter,Star Harvester,zhaixingzhe,zxz]
---

:::ukn:archive-header
:::

> @lang[gt_shanhai.star_lifter.dossier.intro]

## [技術概述]{class="archive-title"} {#overview}

@lang[gt_shanhai.star_lifter.dossier.purpose]

摘星者由寰宇聯合重工製造。控制器協調恆星錨點、軌道星環、物質抽取及轉運。 @lang[gt_shanhai.engineering.product.star_lifter]

:::gt_shanhai:engineering {view="organization"}
:::

## 工程傳承 {#history}

[橋與門世界線](doc:gt_shanhai:worldview_bridge_and_gate#overview)記載，藍星文明第一次共生對沖受到關鍵資源與協作力量不足的限制。在 GTSH 原創後續歷史中，泛文明命運共同體需要長期的物質保障。寰宇聯合由此建立摘星工程，為後續文明級工程提供物質、能源和可複核的資源研究。採集對象為恆星與天體資源，工程以協作和自主存續為目標，沿用智慧生命保護原則。

不讓文明的未來，再一次止步於物質的匱乏。

四環組裝、儲量核算、能源耦合、引力穩定、物質轉運、並行研究及結構認證共同支撐這項使命。[科技研究與結構認證](#research)說明現場要求。工程階段和認證只記錄該設備可執行的工序及已核驗的條件。

## 結構成型與建造 {#structure}

@lang[gt_shanhai.star_lifter.dossier.formation]

在結構畫面中拖曳旋轉模型，可拆解、隔離各道星環、切換材質等級或查看工程藍圖。介面位置支援相容端口。

@item[gt_shanhai:star_lifter] [查看完整 **工程結構**]{action="model.open" target="gt_shanhai:star_lifter" tooltip="開啟目前設備的互動工程模型"}

:::gt_shanhai:engineering {view="structure"}
:::

### 材料清單 {#materials}

數量來自現用結構範本。介面位置允許使用相容端口替換。

:::gt_shanhai:engineering {view="materials"}
:::

### 磁耦合組件 {#magnetic-coupling}

:::uge:svg {src="/shared/blueprints/star_lifter_coupling.svg" title="磁耦合示意 · 全螢幕檢視"}
:::

@term[磁耦合外殼;gt_shanhai:terms/star_lifter_magnetic_coupling]由結構範本定義。可在原生結構檢視器檢查各星環的位置並切換材料等級。

:::uge:annotation {target="#magnetic-coupling" author="工程審閱" type="engineering" placement="margin"}
施工前請按同一等級的星環核對磁耦合件。
:::

:::uge:include {src="/shared/components/star_lifter.json" pointer="/components/magneticCoupling"}
:::

:::uge:mindmap {id="stellar_knowledge" title="恆星工程心智圖" layout="radial"}
- [摘星者]{class="archive-title"} {#overview}
  - 巨構結構 {#structure}
    - 材料清單 {#materials}
    - 磁耦合組件 {#magnetic-coupling}
  - 恆星解構 {#process}
    - 能源運輸 {#energy}
    - 即時機器遙測 {#telemetry}
  - 科研與工程認證 {#research}
:::

## 恆星解構工藝 {#process}

@lang[gt_shanhai.star_lifter.dossier.recipe.details]

@lang[gt_shanhai.star_lifter.dossier.parallel_model]

:::gt_shanhai:engineering {view="recipe"}
:::

:::uge:interactive-demo {id="stellar_capture_demo" scenario="gt_shanhai:stellar_capture"}
:::

:::uge:flowchart {id="stellar_operation" title="恆星資源採集流程"}
graph:
  schemaVersion: 1
  kind: process
  nodes:
    - {"id":"entry","type":"start","anchor":"process","label":"摘星者伺服器工作刻"}
    - {"id":"site","type":"decision","anchor":"process","label":"已有自然演化站點？","details":{"source":"StarLifterControllerMachine#createRecipeLogic"}}
    - {"id":"natural","type":"subgraph","anchor":"process","label":"進入演化站點採集","details":{"description":"綁定站點後使用 StellarEvolutionRuntime，普通採集配方路徑不會執行。"},"reference":"flow:gt_shanhai:star_lifter/stellar_evolution_operation"}
    - {"id":"formation","type":"decision","anchor":"structure","label":"普通配方邏輯可運行？","details":{"description":"結構可用且工作已啟用時才處理配方。"}}
    - {"id":"idle","type":"waiting","anchor":"structure","label":"暫停配方邏輯"}
    - {"id":"recipe","type":"decision","anchor":"process","label":"已有活動配方，或成功啟動配方？","details":{"description":"儲量耗盡時跳過搜尋。新配方啟動前檢查儲量是否覆蓋並行成本，並嘗試扣除配方輸入。","source":"RecipeLogicMixin#setupRecipe"}}
    - {"id":"standby","type":"waiting","anchor":"telemetry","label":"本刻沒有可運行配方"}
    - {"id":"reserve","type":"decision","anchor":"telemetry","label":"儲量覆蓋本工作刻的並行成本？","details":{"description":"僅在配方尚未達到時長時檢查。每刻成本為 max(1, recipe.parallels)。","source":"StarLifterControllerMachine#handleRecipeWorking"}}
    - {"id":"blocked_reserve","type":"waiting","anchor":"telemetry","label":"等待儲量恢復"}
    - {"id":"tick_io","type":"decision","anchor":"energy","label":"配方工作刻互動成功？","details":{"description":"包括配方工作刻的能量輸入檢查。只有工作刻成功且 onWorking 允許繼續時才增加進度。","source":"RecipeLogicMixin#handleRecipeWorking"},"reference":"flow:gt_shanhai:star_lifter/stellar_power#power"}
    - {"id":"blocked_io","type":"waiting","anchor":"energy","label":"保留等待原因，本刻不扣儲量"}
    - {"id":"debit","type":"execution","anchor":"telemetry","label":"增加配方進度並扣減儲量"}
    - {"id":"duration","type":"decision","anchor":"process","label":"進度達到配方時長？","details":{"description":"已達到時長的配方在後續工作刻直接重試結算。"}}
    - {"id":"output_route","type":"decision","anchor":"process","label":"產出路由模擬成功？","details":{"source":"StarLifterControllerMachine#onRecipeFinish"}}
    - {"id":"blocked_output","type":"waiting","anchor":"telemetry","label":"等待輸出可接收產物"}
    - {"id":"output","type":"output","anchor":"process","label":"提交配方產出"}
  edges:
    - {"from":"entry","to":"site"}
    - {"from":"site","to":"natural","label":"是"}
    - {"from":"site","to":"formation","label":"否"}
    - {"from":"formation","to":"recipe","label":"是"}
    - {"from":"formation","to":"idle","label":"否"}
    - {"from":"recipe","to":"reserve","label":"尚需工作刻"}
    - {"from":"recipe","to":"standby","label":"否"}
    - {"from":"recipe","to":"output_route","label":"已達時長"}
    - {"from":"reserve","to":"tick_io","label":"是"}
    - {"from":"reserve","to":"blocked_reserve","label":"否"}
    - {"from":"tick_io","to":"debit","label":"是"}
    - {"from":"tick_io","to":"blocked_io","label":"否"}
    - {"from":"debit","to":"duration"}
    - {"from":"duration","to":"output_route","label":"是"}
    - {"from":"duration","to":"reserve","label":"否","relation":"feedback"}
    - {"from":"output_route","to":"output","label":"是"}
    - {"from":"output_route","to":"blocked_output","label":"否"}
    - {"from":"blocked_output","to":"output_route","label":"再次檢查","relation":"feedback"}
:::

:::uge:flowchart {id="stellar_evolution_operation" title="自然演化站點採集"}
graph:
  schemaVersion: 1
  kind: process
  nodes:
    - {"id":"entry","type":"start","anchor":"process","label":"運行演化站點"}
    - {"id":"requirements","type":"decision","anchor":"research","label":"結構、所有權、配方和階段允許工作？"}
    - {"id":"idle","type":"waiting","anchor":"research","label":"本刻停止推進"}
    - {"id":"input","type":"subgraph","anchor":"energy","label":"檢查催化輸入並籌集能量","reference":"flow:gt_shanhai:star_lifter/stellar_power#local"}
    - {"id":"ready","type":"decision","anchor":"energy","label":"催化物與庫存能量滿足工作條件？"}
    - {"id":"progress","type":"execution","anchor":"telemetry","label":"工作條件滿足時累加進度"}
    - {"id":"transfer","type":"decision","anchor":"process","label":"達到時長且目前為傳輸刻？","details":{"description":"傳輸刻每 4 遊戲刻出現一次。"}}
    - {"id":"settle","type":"process","anchor":"process","label":"批量核算能量、庫存、儲量和產出容量","details":{"source":"StellarEvolutionRuntime#advance"}}
    - {"id":"result","type":"decision","anchor":"telemetry","label":"有成功結算的並行批次？"}
    - {"id":"next","type":"output","anchor":"records","label":"記錄產出並重設工作進度"}
    - {"id":"hold","type":"waiting","anchor":"telemetry","label":"保留進度和限制原因"}
  edges:
    - {"from":"entry","to":"requirements"}
    - {"from":"requirements","to":"input","label":"是"}
    - {"from":"requirements","to":"idle","label":"否"}
    - {"from":"input","to":"ready"}
    - {"from":"ready","to":"progress","label":"是"}
    - {"from":"ready","to":"idle","label":"否"}
    - {"from":"progress","to":"transfer"}
    - {"from":"transfer","to":"settle","label":"是"}
    - {"from":"transfer","to":"progress","label":"否","relation":"feedback"}
    - {"from":"settle","to":"result"}
    - {"from":"result","to":"next","label":"是"}
    - {"from":"result","to":"hold","label":"否"}
    - {"from":"hold","to":"settle","label":"再次檢查","relation":"feedback"}
:::

### 能源運輸 {#energy}

能源輸入介面為控制器的配方邏輯供電。配方需要取得供電，並通過適用的儲量檢查，才能推進。

:::uge:flowchart {id="stellar_power" title="能量運輸流程"}
graph:
  schemaVersion: 1
  kind: energy
  nodes:
    - {"id":"site","type":"decision","anchor":"energy","label":"自然演化站點已綁定？","details":{"source":"StarLifterControllerMachine#createRecipeLogic"}}
    - {"id":"input","type":"input","anchor":"materials","label":"配方使用成型結構的能量輸入介面"}
    - {"id":"power","type":"decision","anchor":"energy","label":"配方工作刻能量輸入滿足？","details":{"description":"適用的恆星儲量檢查先於工作刻 I/O。"}}
    - {"id":"work","type":"execution","anchor":"process","label":"配方工作刻可推進"}
    - {"id":"wait","type":"waiting","anchor":"telemetry","label":"記錄供電等待原因"}
    - {"id":"local","type":"input","anchor":"materials","label":"傳輸刻先從本地能量倉取能","details":{"description":"催化條件滿足後，只從符合實作的本地輸入容器取得實際回執。","source":"StellarEvolutionRuntime#debitEnergy"}}
    - {"id":"remaining","type":"decision","anchor":"energy","label":"仍有未滿足的本批能量需求？"}
    - {"id":"wireless","type":"input","anchor":"materials","label":"從已綁定的無線輸入終端嘗試補足"}
    - {"id":"stock","type":"process","anchor":"energy","label":"實際收到的能量記入站點庫存","details":{"source":"StellarEvolutionRuntime#debitEnergy"}}
    - {"id":"enough","type":"decision","anchor":"telemetry","label":"庫存可滿足單次配方所需能量？"}
    - {"id":"advance","type":"execution","anchor":"process","label":"僅未達時長時推進，批次結算另行核算"}
    - {"id":"starved","type":"waiting","anchor":"telemetry","label":"缺能時本刻不推進"}
  edges:
    - {"from":"site","to":"local","label":"是"}
    - {"from":"site","to":"input","label":"否"}
    - {"from":"input","to":"power","relation":"energy"}
    - {"from":"power","to":"work","label":"是"}
    - {"from":"power","to":"wait","label":"否"}
    - {"from":"wait","to":"power","label":"再次檢查","relation":"feedback"}
    - {"from":"local","to":"remaining","relation":"energy"}
    - {"from":"remaining","to":"wireless","label":"是"}
    - {"from":"remaining","to":"stock","label":"否","relation":"energy"}
    - {"from":"wireless","to":"stock","relation":"energy"}
    - {"from":"stock","to":"enough"}
    - {"from":"enough","to":"advance","label":"是"}
    - {"from":"enough","to":"starved","label":"否"}
:::

## 科技研究與結構認證 {#research}

恆星資源工業與歸墟控制域的關係見[寰宇聯合技術譜系](doc:gt_shanhai:guixu#stellar)。

透過科技樹查看前置研究、恆星研究點（SRP）消耗和已取得的成果。相應研究、實體結構、結構認證及運行授權分別核對。現場結構變化可能限制目前運行階段。

選擇階段對應的認證節點，核對實測值與要求。開啟三維診斷查看結構，收到組件座標後按位置核查，缺少座標時按組件類別對照[結構圖紙和材料清單](#structure)。修正後重新申請掃描。通過綜合結構認證可為相應階段的設備晉升提供憑證。

**T8 起，摘星者需要千載星辰提供算力。** 在歸墟千載模組中依「千載工程」配方製作千載星辰主機和結構件。成型後，執行「恆星發電」或「恆星合成」。在主機周圍八格中選一格輸出算力，在摘星者的介面位接收算力。

**光纜直連。** 千載星辰端安裝算力發射艙或 GT 算力資料來源倉。摘星者端安裝科研接收艙或 GT 算力資料靶倉。用光纜直接連接兩端。科研接收艙可在千載星辰主機上用「恆星合成」製作。

**雲端傳輸。** 千載星辰端安裝雲端算力供應倉，摘星者端安裝雲端算力請求倉。兩個倉須屬於同一團隊。

發電或合成每推進一刻，千載星辰就為下一刻提供算力。初始產量為 256 CWU/t，所有輸出介面共用，餘量不累積。摘星者從 T8 起，每推進一刻採集消耗 64 CWU。自動科研和已完成批次的結算只檢查供給，不額外扣除算力。

連線中斷或算力不足時，這台摘星者暫停採集和自動科研。恢復供給後可繼續。同一負責人名下的其他摘星者只要滿足運作條件，仍能處理共用的科研佇列。

完整接入的採集批次按實際運行階段增加恆星研究點。T8–T9 增加 20%，T10–T11 增加 50%，T12 及以上增加 80%。跨階段的批次按最低級距結算。

:::gt_shanhai:engineering {view="research"}
:::

### 恆星工程入職與實訓 {#orientation}

新入職員工可透過入職導覽（UUHI-STC-ORI）認識終端，並用工程導航定位目前研究、認證與設備晉升目標。

在設備工作台開啟工程實訓（UUHI-STC-SIM），選擇章節，按目前目標在模擬終端自檢、採集、研究或施工。實訓目標依操作紀錄確認。在結構診斷中掃描並修正異常，查看組件、供能與共鳴條件，複掃後核對結果。

通過綜合考核後，可從培訓檔案進入正式設備實踐。正式實踐以設備達到目標運行階段且該階段結構認證有效為準。模擬研究、組件和認證保留在實訓環境內。

如需了解集團稱謂、知識共享與工程實踐的關係，可自由閱讀[人文宣言](doc:gt_shanhai:humanistic_declaration#knowledge)與[核心文明價值觀](doc:gt_shanhai:civilization_values#overview)。摘星工程的實踐與貢獻見[勞動章](doc:gt_shanhai:humanistic_declaration#labor)。

:::gt_shanhai:engineering {view="orientation"}
:::

## 即時機器遙測 {#telemetry}

- **工作狀態** · [{{ stellar.state }}]{color="{{ stellar.running ? theme.success : theme.warning }}"}
- **已結算批次** · {{ stellar.batches | number }}
- **恆星儲量（剩餘）** · @rich[[token=cosmos:state.active\][value=cosmos:stellar.reserve;number;—\][/token\]]
- **最近一次結算並行** · [{{ stellar.parallel | compact }}]{class="engineering-value"}
- **可用恆星研究點** · {{ stellar.research | number }}

## 運行記錄 {#records}

時間軸顯示目前用戶端對這台控制器實際觀察到的運行事件。

:::gt_shanhai:engineering {view="records"}
:::

## 文明檔案 {#civilization}

文明檔案記錄摘星工程與寰宇聯合恆星工業的關係。現場的採集和科研條件可在[設備遙測](#telemetry)與[科技樹](#research)核對。

:::gt_shanhai:engineering {view="civilization"}
:::

[返回結構成型與建造](#structure)
