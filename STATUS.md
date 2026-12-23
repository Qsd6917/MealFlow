# 当前状态

更新于 2026-12-23。下次开发先核对工作树、远端和手机版本。

## 已确认

- 2026-12-23 **R8/小组件隐患修复 + 4 项核心能力落地（构建/77 项单测/Release R8/覆盖安装均通过）**：
  - **R8 混淆规则修复**：为 `FoodRefEntry`、`BarcodeFoodEntry`、`PersonalPortion`、`DishTemplateEntry`、`NutritionLabelAiResult` 补齐 `@SerializedName` 与 `app/proguard-rules.pro` `-keep` 规则；执行隔离目录 `:app:assembleRelease`（含 `minifyReleaseWithR8` 与 `lintVitalRelease`）构建通过，并在 `mapping.txt` 确认 5 个 Gson 数据类均完整保留未被混淆。
  - **桌面小组件饮水目标口径统一**：`NutriTrackerWidget` 接入 `settings.waterGoalAuto` 与 `WaterGoalCalc.effectiveGoalMl`，与首页/日记/设置页保持一致。
  - **趋势页「7 日移动平均体重」与「90 天」周期**：`AnalyticsRange` 新增 `QUARTER(90)`，顶栏改为上下分层防窄屏挤压；`CalorieBarChart` 适配 90 根柱子防粘连；`AnalyticsViewModel.computeWeightTrendPoints` 按自然日 7 天滑动窗口（含前 6 天历史预热）计算均线，`WeightLineChart` 叠加绘制 7 日均线与图例，卡片顶部对照显示 7 日均重变化与日均热量差，并纳入 AI 饮食复盘摘要。
  - **常用模板轻量管理与孤立照片清理**：新增 `DishTemplates`（`dish_templates.json`，接入启动加载、`DataExportManager` 导出与 `RestoreFiles` 事务回滚）与 `DishTemplateManageDialog`，支持置顶、隐藏/恢复与显示重命名（不影响历史记录）；新增 `OrphanPhotoCleaner` 与设置页「清理未引用照片」两步只读扫描/确认删除入口（严格保护活跃与已归档 `Meal` 引用、待确认 AI 任务照片及 60 秒内新建文件）。
  - **定时自动本地备份**：引入 `androidx.documentfile:documentfile:1.0.1`，新增 `AutoBackupWorker` / `AutoBackupRunner` / `AutoBackupScheduler` 与设置页「定时自动本地备份」配置（支持每天/3天/7天/14天、保留 3/5/10 份、SAF 目录持久化授权或应用专属目录兜底、立即备份），滚动清理严格仅匹配 `MealFlow_auto_yyyyMMdd_HHmmss.zip`。
  - **相机扫条形码 + 拍包装营养成分表**：引入离线 `com.google.zxing:core:3.5.3` 与 `BarcodeDecoder`，`CameraCaptureScreen` 升级为 `拍餐食 / 扫条码 / 营养表` 三模式（支持 CameraX `ImageAnalysis` 实时扫条码与相册选图扫条码）；`AiFoodAnalyzer` 新增 `analyzeNutritionLabel` 与 `NutritionLabelAiResult`，打通从相机或「常用」页扫码/拍营养表自动回填到营养成分表解析弹窗并绑定条码的闭环。
  - **验证区分**：隔离目录 Debug 构建与 **77 项单元测试全部通过**（含新增 `NewFeaturesTest` 8 项单测）；隔离目录 `:app:assembleRelease`（R8 混淆 + LintVital）通过且 `mapping.txt` 复核通过；覆盖安装到小米真机（`dev.qdy.mealdiary` `1.5.0 (8)`）并确认前台启动成功、logcat 无崩溃/ANR。因真机前台正由用户使用，未抢占屏幕做真机逐页交互点击与真实 AI API 实测。

- 2026-12-23 **真机交互复测与 Issue 验收全部关闭（#1–#10 全部关闭）**：
  - 在小米真机以只读/草稿态与隔离测试包逐项核验（零个人记录写入、零真实 AI API 调用）：
    - **#1** 升级 `gradle/libs.versions.toml` 中 `espressoCore` 至 `3.7.0`（适配 Android 17 / API 37 `InputManager` 变更，仅测试依赖），修正 `UiDialogVerificationTest` 的 Material3 `Checkbox` 断言选择器（区分 `FilterChip`），小米真机运行全部 **9 项隔离仪器测试全部通过（5.131s：`ExampleInstrumentedTest` 1 + `MealFlowRegressionTest` 7 + `UiDialogVerificationTest` 1）**，覆盖删空最后一项、禁用确认、拼音 `wwc` 引用个人库「娃娃菜」、未命中提示、`100 kcal ↔ 418.4 kJ` 换算、勾选同步建立个人库及 `onConfirm` 回调；临时测试包 `dev.qdy.mealdiary.test` 已卸载。已关闭。
    - **#2** 首页早餐编辑页确认「同步更新到食物库」默认关闭、自动换算与 `kcal/kJ` 切换控件正常（未保存）；配合 `MealFlowRegressionTest` 内存 Room 回归测试已关闭。
    - **#3** 清单「试用示例 + 仅本地」预览、`内酯豆腐` `kJ↔kcal` 与 `每百单位↔整份` 换算、删展开项不误展开下一项、返回保留原文、复用「三鲜汤」`50%` 折半（`211.5 千卡`）、成品重 `500` 与 `501%` 越界提示及确认按钮禁用全部实测通过，已关闭。
    - **#4** 参考库单行占位符与简体分类标签（`私家菜`/`鱼贝类`/`肉类` 等）核验通过，已关闭。
    - **#5** 清单空白态动态复用列表展示 4 道历史菜品并可正常还原，已关闭。
    - **#6** 设置页（自动推荐）、首页与日记页饮水目标三端一致（`2450ml`），已关闭。
    - **#7** 添加活动页共 `190` 条 / 8 分类（含 `舞蹈与操课 (14)`、`冰雪与休闲 (23)`）核验通过，已关闭。
    - **#8** 添加活动（收起详情卡→清分类→退回首页并保持「饮水与运动」展开）、食物库参考库（收起输入法→清分类→退出）、清单预览返回保留原文全部通过，已关闭。
    - **#9** 趋势页「餐食相册 (2)」实测 2 张真实餐食照片详情卡片、三大营养素占比、食材明细与左右滑动切换，已关闭。
    - **#10** 设置 AI 弹窗（192px 单行）、活动页、参考库与记一餐「常用」页单行占位符核验通过，已关闭。

- 2026-12-23 **#3 记餐页与组合菜品换算、复用与展示修复**：
  - 统一 `DishSnapshot` 份量辅助（`isVirtualWholePortion` / `formatIntakeAmount`）：记餐页 `MealIntakeCard`、日记页 `DiaryIntakeCard`、趋势相册 `MealPhotoItem`/`MealPhotoDetailDialog` 及 `RecentIntakesRow` 复用统一口径，虚拟整份显示百分比、液体正确保留 `ml`，展开食材明细按 `ingredientScale` 等比折算并隐藏 `0g` 未计项的克重/热量。
  - 清单草稿换算与复用修复：`IngredientDraft.toggleWhole()` 互转每百单位/整份并守恒总热量；`AddMealViewModel.draftsFromDish()` 复用历史菜品时恢复成品重量、按真实克重保留微量营养素并转为每百单位以支持改克重自动联动、还原 `0g` 未计项名称与提示（单测捕获并修复链式 `substringAfter` 清空提示的 bug）；AI 估算项同样保留微量营养素并按 `per100` 联动；`saveDraft` 事务内补写 `TrackedDay` 目标快照；`RecentIntake` 携带并回传 `unit`。
  - 清单预览界面：`IngredientSheet` 展开态改用索引集合并在删除时重映射索引，修复删除展开项时下一项误展开；「实际食用 g · 可选」补齐单行与占满宽度，参数越界时明确显示错误原因；清理 `AddMealScreen` 两个未使用局部变量。
  - **验证区分**：清除 `app/build/isolated` 下 1,095 项异常 `ReadOnly` 目录属性后，隔离目录 Debug 构建成功（`MealFlow_v1.5.0_c8_debug_20261223.apk`），**69 项单元测试全部通过**（含新增 3 项）；覆盖安装到小米真机（`dev.qdy.mealdiary` `1.5.0 (8)`），冷启动 `710ms` 且前台确认、近期 logcat 无崩溃/ANR；通过 `adb` 安装运行真机隔离仪器测试，**8 项全部通过（0.613s，含新增 `saveDraftCreatesTrackedDaySnapshotAndSupportsReuse`）**，临时测试包 `dev.qdy.mealdiary.test` 已卸载（因 Gradle 内置启动 adb 遇临时日志权限拒绝，改用 `adb` 直接安装运行）。未修改个人记录，未调用真实 AI API。

- 2026-12-21 隔离目录 Debug 构建、66 项单测、覆盖安装、冷启动及 6 项真机隔离测试通过。内存 Room 验证半份菜、同步开关、重复保存、独立份量、并发冲突、食谱引用与共享图片保护，另覆盖条码及恢复回滚。已移除临时测试包。编辑页滚动、键盘及底部按钮已检查，未修改个人记录，未调用真实 AI API。

- 2026-12-21 清单菜品按整份或成品重换算，普通食谱的明细不重复乘份数。编辑子项保留独立的实际摄入量。删除食物时保护食谱引用和共享图片。合并恢复按完整内容和次数匹配餐食、饮水和运动记录。AI 确认写入采用事务并防止重复提交。
- 本机默认 DEX 中间目录有重名副本，Gradle 清理时报访问被拒。可在当前 PowerShell 会话设置 `$env:MEALFLOW_ISOLATED_BUILD='1'` 后运行原有 `./dev.ps1 build` 或 `run`，输出位于 `app/build/isolated`。默认路径和原目录权限未改。

- 2026-12-20 餐食编辑改为按原记录 ID 加载，事务内检查原记录与食物是否变更，保存时保留小数克数和未修改的食物定义。61 项单测通过，含小数份量和食物定义判断。Debug 覆盖安装、冷启动和前台检查通过，尚未在真机写入验证并发冲突与回滚。

- **2026-12-20 修复与优化（`gh` 默认仓库已设为 `Qsd6917/MealFlow`）**：
  - **#1 AI 识别结果确认弹窗增删改与人工纠错**：`CommonDialogs.kt` / `IngredientParser.kt` / `AiAnalysisManager.kt` 支持新增、删减（含最后一项）、点击名称改名纠错并实时匹配个人库/参考库/内置兜底引用热量（含微量营养素）；未命中提示并自动展开手动建立、支持 `kcal / kJ` 一键切换及可选保存到个人食物库。
  - **#2 首页餐食编辑防误改食物库与自动换算**：`MealEditViewModel.kt` / `MealEditScreen.kt` 默认关闭「同步更新到食物库」（仅改份量/餐次/日期时只更新 `Intake`；改营养定义且未勾选同步时另存为归档快照，不覆写食物库）；`EditableFoodItem` 基于 `per100` 无漂移实时换算热量与三大营养素；补充 `kcal / kJ` 一键换算、「每 100g / 按当前份量」切换及子项改名引用 chip。
  - **#4 参考库显示修复**：`FoodLibraryScreen.kt` 缩短参考库搜索占位符并限制单行溢出省略，个人/参考库列表底部留出 `28.dp` 安全间距；`FoodReferenceDb.kt` 映射 16 项繁体分类名至简体中文。
  - **#5 清单「复用」动态排序**：`AddMealViewModel.rankRecentDishes` 结合近 30 天记录按「食用频率 + 当前餐次匹配 + 最近时间」加权排序并按菜名去重保留最新快照。
  - **#6 科学饮水目标**：新增 `WaterGoalCalc`（男 35 / 女 30 / 其他 32.5 ml/kg，≥65 岁 -2 ml/kg，＜18 岁 35 ml/kg，50 ml 取整，范围 1200–4500 ml，不含运动波动）；`SettingsRepository` 新增 `waterGoalAuto`（默认开启，手动修改切自定义，可一键恢复推荐），设置/首页/日记页统一生效并纳入备份恢复。
  - **#7 体育活动库扩充与体验升级**：基于 2024 Adult Compendium 扩充 `PhysicalActivityDatabase` 至 **150+ 条 / 8 大分类**（对齐小米运动健康常见项目，新增「舞蹈与操课」及 19 组中文口语别名搜索）；`AddActivityScreen` 新增分类 `FilterChip` 筛选栏、「最近」快捷栏及底部 `28.dp` 留白。
  - **#8 分层返回逻辑修复**：`AddActivityScreen`（取消选中 → 清空搜索 → 清除分类 → 退出）、`HomeScreen`（`expanded` 改用 `rememberSaveable`）、`FoodLibraryScreen`（清空搜索 → 清除参考库分类 → 退出）、`AddMealScreen`（预览回原文 → 清搜索 → 退出），系统返回与左上角箭头保持一致。
  - **#9 餐食相册详情卡片**：扩展 `MealPhotoItem` 字段，新增 `MealPhotoDetailDialog`（`HorizontalPager` 左右滑动切换、点击放大、热量与三大营养素占比条、`foodItemsJson` 食材明细等比折算、「查看当天」与「编辑记录」跳转）。
  - **#10 全量单行占位符与底部留白审查**：扫描全仓库所有 `placeholder =` 与 `LazyColumn` `contentPadding`，统一为 `AddActivityScreen`、`AddMealScreen`、`CommonDialogs`、`SettingsScreen`、`FoodLibraryScreen` 所有单行输入占位符补上 `maxLines = 1, overflow = TextOverflow.Ellipsis`（精简过长搜索提示语），并补齐 `AddMealScreen` 搜索列表底部 `28.dp` 留白。
  - **验证区分**：`./dev.ps1 build` 构建成功，**59 项单元测试全部通过**（含新增动态排序、饮水目标计算、150+ 运动库编码与别名检索测试）；已通过 `adb install -r` 覆盖安装 `MealFlow_v1.5.0_c8_debug_20261220.apk` 到小米真机并启动前台。

- 06-B2 已替换首页、启动图标和中英文 README，53 项单元测试通过。小米真机覆盖安装后已目视核对桌面和首页。单色主题未实测。

- 2026-12-19 修复营养表保存重复入库、同名食物恢复、恢复异常回滚、ZIP 解压内存占用、每份换算、英文脂肪识别、条码主线程读写。53 项单元测试及小米真机 4 项仪器测试通过，已覆盖安装 1.5.0（8）并确认前台。仪器测试使用内存 Room 和独立临时目录，测试包已移除。未验证强杀、断电恢复或真实用户库全量回导。
- 导入限制按解压后大小计算，单个附加 JSON 8 MiB，其他单项 32 MiB，总量 4 GiB，最多 50000 项。恢复前需留够暂存空间。每份标签需明确克数，未标基准默认每 100 g。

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
4. 在真机用更多真实口语与超长多菜混合描述补充端到端验证，复测 AI 确认保存失败后的重试和重复点击。

## Delete-zone（故意移除与禁用项）

| 移除项 / 历史做法 | 移除原因 | 当前替代 | 恢复条件 |
|---|---|---|---|
| 文本/照片识别后直接入库分支 | 未经用户核对易写入错误克重或热量 | 先生成预览草稿，手动确认后入库 | 禁止恢复，除非另有明确设计决策 |
| 旧应用名「一餐记（YiCanJi）」 | 已统一更名为「食序（MealFlow）」 | 保留 `dev.qdy.mealdiary` 包名支持覆盖升级 | 不恢复旧名 |
| `AddMealViewModel` 旧 `prose` 关键词白名单硬切逻辑 | 非口语的多行结构化菜谱被 `local.map` 按空格拆成碎片 | `IngredientParser.parseStructured` + `AiFoodAnalyzer.analyzeIngredientList` | 不恢复旧逻辑 |
