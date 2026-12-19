# 当前状态

更新于 2026-12-19。下次开发先核对工作树、远端和手机版本。

## 已确认

- **构建与单元测试**：最近一次 `./dev.ps1 run -Serial <设备序列号>` 构建成功并覆盖安装到小米真机（`dev.qdy.mealdiary` 1.5.0（8））。全量单元测试（`:app:testDebugUnitTest`）全部通过，含结构化菜谱、前缀菜名、编号列表、多菜品单位、AI `dish` 字段解析、千焦/千卡换算、`FoodReferenceDb` JSON/CSV 导入解析及 `OpenFoodFactsClient`（含 Search-a-licious `hits` 格式）测试。
- **本轮已上线功能与修复（2026-12-19 · 含 1.6.0 P0/P1）**：
  - **统一食物查询与别名字典（P0/P1）**：清单导入与「常用」搜索框统一走 `IngredientParser.resolveFood` / `FoodReferenceDb.expandAliases`（优先级：`输入标注 > 个人食物库（收藏优先） > 参考食物库 > 内置 pantry 离线兜底`）；内置 23 组中文常用别名与高频全拼/首字母检索（如 `jxr`→`鸡胸脯肉`、`xhs`→`番茄`、`xlh`→`西兰花`）。
  - **鲜/干/生/熟高差提示与一键切换 chip（P0/P1）**：`FoodReferenceDb.findAmbiguityCandidates` 检测 `香菇`/`木耳`/`银耳`/`虾仁`/`腐竹`/`海带` 等高差条目，解析未填包装标注时提示 `注意鲜/干差异`，展开 `IngredientCard` 可通过 `FlowRow` 快捷 chip 一键切换。
  - **常用非标准份量换算（P1）**：`IngredientParser` 新增 `commonPortions` / `estimatePortionGrams`（支持 `个/枚/颗/根/碗/片/盒/块/只/粒/茶匙/汤匙/小勺/大勺/勺`），备注标明 `按每<单位>约 X g`。
  - **参考库分类浏览（P1）**：`FoodLibraryScreen` 新增第 3 个标签页 `参考库`（`个人` / `食谱` / `参考库`），支持按分类 `FilterChip` 浏览并复用别名/拼音检索；`FoodLibraryViewModel.logMeal` 自动兼容 `id == 0L` 参考条目入库。
  - **个人容器校准（P2）**：新增 `PersonalPortions`（`filesDir/personal_portions.json`，启动加载并随 `DataExportManager` ZIP 备份/合并恢复）；`IngredientParser.estimatePortionGrams` 优先读取个人校准值；「食物库」顶栏新增标尺按钮打开「我的容器校准」弹窗。
  - **包装营养成分表解析（P2）**：新增 `NutritionLabelParser`（支持中文营养表 `kJ→kcal` 换算及三大营养素/饱和脂肪/糖/纤维/钠提取）与 `AddMealScreen` 实时预览保存弹窗。
  - **商品条形码查询与闭环缓存（P2）**：新增 `PersonalBarcodes`（`filesDir/personal_barcodes.json`，随 ZIP 备份恢复）与 `OpenFoodFactsClient.lookupBarcode`（对接 `world.openfoodfacts.org/api/v2/product/<code>.json`）；「常用」搜索框输入 8–14 位条码时按 `个人缓存 → Open Food Facts` 查询，未命中可一键打开营养成分表解析并绑定条码。
  - **本地离线参考库扩充（P2，仅本地 `.gitignore`）**：合并台湾 FDA 开放食品营养成分资料集（`InfoId=20`，净增 2,184 条），本机 `food_ref.json` 已由 4,194 扩充至 **6,378 条**（713.8 KB）。
  - **自定义参考库备份恢复（P0）**：`DataExportManager` 导出 ZIP 时打包 `custom_food_ref.json`，导入时按 `ImportScope.includeDiet` 与 `skipDuplicateRecords` 合并恢复，兼容旧备份。
  - **首页日期切换**：`HomeViewModel` 新增 `selectedDateOverride` / `realToday` / `isToday` / `shiftDate` / `goToToday`；`HomeScreen` 顶栏改为 `‹  M月D日  ›` 切换器（今天禁用 `›`，点日期仍进日记页），查看历史日期时显示 `M月D日饮食` 与「回今天」，且不覆盖今日目标快照。
  - **Open Food Facts 在线搜索**：新增 `OpenFoodFactsClient`，对接新版 `https://search.openfoodfacts.org/search`（旧 `cgi/search.pl` 实测返回 `HTTP 503`），兼容 `hits` 数组、`brands` 数组标签前缀剥离、`energy-kj_100g` 与钠/盐单位换算；零新增依赖、零 APK 体积膨胀。
  - **本地中文食物参考库与自定义导入**：新增只读 `FoodReferenceDb`（个人本地 `app/src/main/assets/food_ref.json` 已加入 `.gitignore` 防误推公开远端；合并 Sanotsu 第 6 版与 `boohee_spider` 共 4,194 条 / 439.6 KB）；「食物库」右上角支持导入自定义 JSON/CSV 参考库、查看条数与清空。
  - **吸收 `free-fitness` 精选能力**：趋势页新增「AI 饮食复盘」卡片（按周期 SHA-256 数据指纹缓存）与「餐食相册」横向缩略图流；设置页导入支持 `ImportScope` 分模块选择与合并模式（跳过重复记录）。
  - **真机问题修复**：
    - 修复编辑记录保存报 `SQLITE_CONSTRAINT_FOREIGNKEY`（`MealRepository.upsert` 更新时返回正确 `meal.id`）；
    - 修复 `PortionLogDialog` / `RecipeLogDialog` 快捷份量按钮窄屏竖排挤压（改用 `FlowRow`）；
    - 修复搜索「西红柿」「葡萄」闪退（`LazyColumn` key 改为 `"lib_${it.id}_${it.name}"`）；
    - 清空 `IngredientSheet` 输入框默认占位文字（保留「试用示例」）；
    - 修复 AI 饮食复盘仅输出 `1. 仅` 被截断并锁死缓存（`max_tokens` 提至 `1500`、`finish_reason == "length"` 过短不缓存、缓存键升至 `review_v2_...`、支持点「重新生成」）。
- **真机与真实 API 实测**：
  - 已完成 `docs/agents/`（GitHub `Qsd6917/MealFlow` 问题追踪、5 个分诊标签、`single-context` 领域文档约定）及 `AGENTS.md` `## Agent skills` 接入。
  - 独占真机复测中央入口（23:41 及 00:01 均正确进入「加餐」）和指定餐次入口（点「早餐 +」进入「早餐」），切换日期（原文输入与预览状态）草稿均保留。
  - 修复了「菜名：番茄炒蛋...」多行菜谱在「AI 解析」模式下被 `local.map` 按空格劈成 30 个垃圾碎片的严重缺陷；真机实测粘贴完整菜谱（含 `· 西红柿：约 300g（2个），热量 45 千卡（15 kcal/100g）`、`9 kcal/g`、`数据来源：...`）在 AI 解析下准确输出 4 项、菜名「番茄炒蛋(按常见家常做法估算)」、合计 `541.8 千卡`。
  - 修复了 `AiFoodAnalyzer` 无菜名时瞎编超长菜名、漏掉单品调料及覆盖包装标注的问题；真机实测 `IngredientParser.example` 在「仅本地」（10 项全出，豆腐 `106.6`、虾仁 `23.2`）和「智能解析」（12 项全出，菜名留空不瞎编，豆腐和虾仁包装标注保留，`8ml` 酱油醋与 `姜丝`、`盐胡椒粉` 正确补全）均正常。
  - 新增 `AiFoodAnalyzer.analyzeIngredientList` 超长清单分段合并能力（超过 10 行或 450 字符按行/分句拆分请求后合并营养素）。
  - 修复 `PortionLogDialog` 对未填写成品重量的组合菜（`portionLabel == "整份"` 且 `portionGrams == 100.0`）不再误显示为 `(100g)`，改为百分比显示。
  - 修复 `IngredientSheet` 点击「改填千焦 / 改填千卡」时仅改单位不换算数值的问题；真机实测内酯豆腐 `每100g 千焦 223` 点击「改填千卡」后自动换算为 `53.3`，总热量保持 `106.6 千卡`。
  - 真机验证「复用 · 白菜豆腐汤」可正确恢复 10 项食材并在切换 `50%` 时实时折算为 `184.6 千卡`；未勾选「本次不计入待补项的热量」时确认按钮禁用，确认前零写入。

## 下一轮验收顺序

1. 真机复测首页 `‹ / ›` 切换历史日期与「回今天」，以及「常用」搜索页点击「在线搜索 Open Food Facts」检索包装食品（如「可口可乐」「燕麦奶」）。
2. 在隔离测试数据中实测确认写入、防重复点击只记一次、删除与首页/趋势联动，以及「复用菜品修改配比并保存」后的历史快照独立性。
3. 补齐真机图片识别、应用重启、旧版升级和备份恢复（`DataExportManager`）分模块合并导入回归；完善独立模板管理。
4. 在真机用更多真实口语与超长多菜混合描述补充端到端验证（androidTest 因离线依赖解析未能在真机直接运行）。

## Delete-zone（故意移除与禁用项）

| 移除项 / 历史做法 | 移除原因 | 当前替代 | 恢复条件 |
|---|---|---|---|
| 文本/照片识别后直接入库分支 | 未经用户核对易写入错误克重或热量 | 先生成预览草稿，手动确认后入库 | 禁止恢复，除非另有明确设计决策 |
| 旧应用名「一餐记（YiCanJi）」 | 已统一更名为「食序（MealFlow）」 | 保留 `dev.qdy.mealdiary` 包名支持覆盖升级 | 不恢复旧名 |
| `AddMealViewModel` 旧 `prose` 关键词白名单硬切逻辑 | 非口语的多行结构化菜谱被 `local.map` 按空格拆成碎片 | `IngredientParser.parseStructured` + `AiFoodAnalyzer.analyzeIngredientList` | 不恢复旧逻辑 |
