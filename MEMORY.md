# 产品与技术约定

## 记餐体验

食序面向个人日常记餐。首页只展示摘要，按餐次、菜品、食材逐级展开。独立食物可与组合菜品共存。中央入口按本地时间推荐餐次，指定餐次入口和用户手动选择优先。切换日期或餐次要保留草稿。

早餐从 05:00 到 10:00，午餐从 11:00 到 14:00，晚餐从 17:00 到 21:00，各段不含结束时间，其余为加餐。

## 准确性与控制权

- 热量优先级依次为用户标注、个人库、本地参考、AI 估算、待补。千焦除以 4.184 换算为千卡。毫升不能直接视为克。待补项只有明确确认才可忽略。
- 仅本地模式不调用 AI。智能模式优先本地处理。文本与照片识别先生成预览，手动确认后才记账。保留原文和失败后的可用结果。
- 明确给出的菜名决定分组。关系不明时让用户选择，避免擅自拼接冗长菜名。食用比例只计算一次，不能重复统计菜品与食材。

## 代码入口

源码基目录为 app/src/main/java/com/example/nutritracker，安装包 ID 为 dev.qdy.mealdiary。

- feature/meal 下的 IngredientParser（含 parseStructured 结构化菜谱与菜名行解析）、IngredientSheet、AddMealViewModel 分别处理清单拆分、预览和保存。DishSnapshot 复用 Meal.foodItemsJson 保存明细，按 Intake.amount 统计摄入；未填写成品重量时内部基准为 100.0（portionLabel="整份"），UI 层（如 PortionLogDialog）按百分比展示，避免误显示为 100g。
- feature/camera 下的 AiFoodAnalyzer 处理模型请求与返回（FoodItem.dish 用于结构化菜品分组，analyzeIngredientList 支持显式菜名保护与超长清单分段合并），AiAnalysisManager 负责后台任务。清单文本预览还会从 AddMealViewModel 直接调用 analyzeIngredientList，两条路径均需验证。
- feature/home/HomeViewModel 与 HomeScreen 负责首页分层展示及顶栏日期切换（`selectedDateOverride` 为 null 时跟随逻辑今日；查看历史日期时不覆盖今日目标快照）。修改份量时同时核对 MealEditViewModel、趋势统计和 data/DataExportManager。
- feature/meal/FoodReferenceDb 为只读参考库加载器（支持内置 `assets/food_ref.json` 与用户自定义 JSON/CSV 导入，`food_ref.json` 因版权来源已加入 `.gitignore`，不推公开远端；`custom_food_ref.json` 由 `DataExportManager` 随 ZIP 备份恢复）。内置常用别名组与高频拼音/首字母索引（`expandAliases`）及鲜干高差候选检测（`findAmbiguityCandidates`）。`LazyColumn` 展示参考库或在线结果时严禁仅用 `meal.id` 作为 key（未落库条目 `id` 均为 `0L`）。
- 清单导入与「常用」搜索统一遵循 `IngredientParser.resolveFood` 优先级：`输入标注 > 个人食物库（收藏优先） > 参考食物库 > 内置 pantry 离线兜底`。非标准常用份量由 `IngredientParser.commonPortions` / `estimatePortionGrams` 提供可编辑参考值。
- feature/meal/OpenFoodFactsClient 使用 `https://search.openfoodfacts.org/search`（旧 `cgi/search.pl` 常返回 `HTTP 503`），解析优先 `hits`（兼容 `products`）与 `brands` 数组标签，支持 `energy-kj_100g` 及 `sodium_100g`/`salt_100g` 换算。
- feature/analytics 下的 AI 饮食复盘使用 SHA-256 周期指纹缓存（前缀 `review_v2_`，`max_tokens = 1500`，`finish_reason == "length"` 且过短时不写入缓存）。
- `PersonalPortions`（`personal_portions.json`）、`PersonalBarcodes`（`personal_barcodes.json`）与 `DishTemplates`（`dish_templates.json`）均随 `NutriTrackerApp` 启动异步加载，并由 `DataExportManager` / `RestoreFiles` 在 `ImportScope.includeDiet` 下随 ZIP 备份/合并恢复与事务回滚；`IngredientParser.estimatePortionGrams` 优先读取个人校准值，再回落全局 `commonPortions`；`AddMealViewModel.rankRecentDishes` 结合 `DishTemplates` 处理置顶/隐藏/重命名。
- `CameraCaptureScreen` 支持 `FOOD / BARCODE / NUTRITION_LABEL` 三模式：条码扫描使用纯 Java 离线 `zxing-core` + `BarcodeDecoder`（CameraX `ImageAnalysis` 与相册选图均支持，零 GMS 依赖）；拍营养表通过 `AiFoodAnalyzer.analyzeNutritionLabel` 提取并回填到 `AddMealScreen` 营养表解析弹窗（不改动 `NutritionLabelParser` 既有 `ml` 拒绝契约）。
- `OpenFoodFactsClient.lookupBarcode` 使用 `https://world.openfoodfacts.org/api/v2/product/<code>.json`；未命中时引导 `NutritionLabelParser` 或拍营养表建档并绑定条码。
- `worker/AutoBackupWorker` 负责定时自动本地备份（`WorkManager` + SAF `DocumentFile` 持久化目录或应用专属目录兜底），滚动清理严格仅匹配 `^MealFlow_auto_\d{8}_\d{6}\.zip$`。
- `util/OrphanPhotoCleaner` 扫描 `filesDir/meal_thumbnails` 时必须合并 `mealRepo.getAll()`（含已归档历史记录）与 `aiAnalysisManager.tasks` 的存活引用并保留 60 秒宽限期。
- `NutriTrackerWidget` 通过 `WaterGoalCalc.effectiveGoalMl` 同步自动推荐饮水目标；所有 Gson 持久化和传输数据类需同时带 `@SerializedName` 并在 `app/proguard-rules.pro` 保持 `-keep`。
- data/DataExportManager 支持 `ImportScope` 分模块选择与合并模式（跳过重复记录）。
- 工程协作与分诊配置位于 docs/agents/（issue-tracker.md、triage-labels.md、domain.md），由 AGENTS.md 末尾索引。
