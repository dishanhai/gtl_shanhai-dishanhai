package com.dishanhai.gt_shanhai.common.item;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

class StellarPatternMultiplierSourceTest {

    private static final Path MACHINE = Path.of("src/main/java/com/dishanhai/gt_shanhai/common/machine/part",
            "RecipeTypePatternBufferPartMachine.java");
    private static final Path MIXIN = Path.of("src/main/java/com/dishanhai/gt_shanhai/mixin",
            "SuperPatternAutoMatchMixin.java");
    private static final Path HELPER = Path.of("src/main/java/com/dishanhai/gt_shanhai/common/item",
            "VirtualPatternEncodingHelper.java");
    private static final Path VIRTUAL_BUFFER_MIXIN = Path.of("src/main/java/com/dishanhai/gt_shanhai/mixin",
            "GTLCoreMEPatternBufferVirtualProviderMixin.java");

    @Test
    void stellarBufferPersistsMultiplierModeAndReadsPrimordialHost() throws IOException {
        String source = read(MACHINE);

        assertTrue(source.contains("@Persisted\n    private boolean outputMultiplierModeEnabled"));
        assertTrue(source.contains("@Persisted\n    private long patternOutputMultiplier = 1L"));
        assertTrue(source.contains("@DescSynced\n    @Persisted\n    private long cachedHostOutputMultiplier = 1L"),
                "读宿主结果必须缓存并同步到客户端 UI，不能让显示端重新按客户端控制器状态算 1x");
        assertTrue(source.contains("private long lastDetectedUniversalHostOutputMultiplier = Long.MIN_VALUE;"));
        assertTrue(source.contains("private long pendingDetectedUniversalHostOutputMultiplier = Long.MIN_VALUE;"));
        assertTrue(source.contains("OutputMultiplierResolver.resolveHostOutputMultiplier("));
        assertTrue(source.contains("LongInputWidget"));
        assertFalse(source.contains("IntInputWidget"));
        assertFalse(source.contains("controller instanceof PrimordialOmegaEngineModuleBase module"),
                "星律下单倍率必须走通用聚合器，不得回退到原初专用硬编码分支");
        assertTrue(source.contains("new OutputMultiplierConfigurator()"));
        assertTrue(source.contains("syncOutputMultiplierFromHost"));
        assertTrue(source.contains("syncOutputMultiplierFromPattern"));
        String enable = extractBlock(source, "public void setOutputMultiplierModeEnabled(boolean enabled)");
        assertTrue(enable.contains("syncOutputMultiplierFromHost();"),
                "开启倍率模式后必须立即读取宿主倍率，不能等待下一次轮询");
    }

    @Test
    void stellarBufferStaggersStablePollsAndConfirmsChangesOnTheNextTick() throws IOException {
        String source = read(MACHINE);
        String poll = extractBlock(source, "private void pollOutputMultiplierHostState()");

        assertTrue(source.contains("OUTPUT_MULTIPLIER_HOST_CHECK_TICKS = 5L"));
        assertTrue(source.contains("outputMultiplierHostSyncSubscription"));
        assertTrue(source.contains("outputMultiplierHostSyncSubscription = subscribeServerTick("));
        assertTrue(source.contains("this::pollOutputMultiplierHostState"));
        assertTrue(poll.contains("if (!outputMultiplierModeEnabled) return;"));
        assertTrue(poll.contains("!confirm && tick % OUTPUT_MULTIPLIER_HOST_CHECK_TICKS != 0L"));
        assertTrue(poll.contains("outputMultiplierConfirmationTick = tick + 1L"));
        assertTrue(poll.contains("!confirm || detected != pendingDetectedHostOutputMultiplier"));
        assertTrue(poll.contains("detected == lastDetectedHostOutputMultiplier"),
                "宿主倍率未变化时必须零刷新");
        assertTrue(poll.contains("detectedUniversal == lastDetectedUniversalHostOutputMultiplier"),
                "全局宿主倍率变化也必须触发内部倍率同步");
        assertTrue(poll.contains("fingerprint == lastDetectedForgeRecipeTypeFingerprint"),
                "伪神子模块支持的配方类型集合未变化时才允许零刷新");
        assertTrue(poll.contains("detected != pendingDetectedHostOutputMultiplier"),
                "宿主倍率变化必须经连续两次轮询确认（防抖），瞬时跳变不得触发全量样板重编码");
        assertTrue(poll.contains("detectedUniversal != pendingDetectedUniversalHostOutputMultiplier"),
                "全局宿主倍率变化必须经连续两次轮询确认后写回内部倍率");
        assertTrue(poll.contains("fingerprint != pendingDetectedForgeRecipeTypeFingerprint"),
                "伪神子模块增减但最大倍率不变时也必须经防抖确认后重写样板");
        assertTrue(source.contains("resolveForgeRecipeTypeFingerprint()"));
        assertTrue(poll.contains("refreshChangedHostOutputMultiplierPatterns(getPatternOutputMultiplier())"),
                "宿主倍率确认变化后应重写可见样板，但不得覆盖手动倍率字段");
        String refresh = extractBlock(source, "private void refreshChangedHostOutputMultiplierPatterns(");
        assertTrue(refresh.contains("previousOutputs.getLong(type) != resolvePatternOutputMultiplier(type)"));
        assertTrue(refresh.contains("previousForge.getLong(type) != resolvePatternForgeMultiplier(type)"));
        assertFalse(poll.contains("applyOutputMultiplierSettings(true, detected)"),
                "伪神 15x 等按配方类型生效的倍率不能写成所有样板共享倍率");
    }

    @Test
    void realPatternReturnIsRewrittenOnlyForStellarBuffer() throws IOException {
        String source = read(MIXIN);

        assertTrue(source.contains("priority = 1500"),
                "山海注入必须晚于 GTLAdd 对 getRealPattern 的默认优先级(1000) Overwrite 应用——"
                        + "Mixin 按 priority 升序应用,晚于=数值更大;900 会先应用并被 Overwrite 连同旧方法体抹掉");
        assertTrue(source.contains("method = \"getRealPattern\""));
        assertTrue(source.contains("at = @At(\"RETURN\")"));
        assertTrue(source.contains("self instanceof RecipeTypePatternBufferPartMachine stellar"));
        assertTrue(source.contains("stellar.gtShanhai$applyOutputMultiplier"));
    }

    @Test
    void stellarLifecycleMixinDoesNotChangeSuperPatternBufferBehavior() throws IOException {
        String source = read(MIXIN);
        String onLoad = extractBlock(source, "private void gtShanhai$refreshLoadedPatternCache(");

        assertTrue(onLoad.contains("if (!(self instanceof RecipeTypePatternBufferPartMachine stellar)) return;"),
                "共享父类 onLoad 注入必须先限定为星律，不能让超级样板总成执行山海重建任务");
        assertTrue(onLoad.contains("DShanhaiRecipeModifierAPI.restoreLoadedPatternControllers(stellar)"));
        assertFalse(onLoad.contains("new TickTask("), "TickTask 记录入队时间，不能保证延后执行");
        assertTrue(onLoad.contains("TaskHandler.enqueueServerTask(serverLevel, refresh, 1)"),
                "父类已完成样板解码与 AE 同步，第 1 tick 只能恢复控制器");
        assertTrue(onLoad.contains("TaskHandler.enqueueServerTask(serverLevel, refresh, 20)"),
                "第 20 tick 只应补做控制器恢复，不得再次全量扫描并解码样板");
        assertFalse(source.contains("gtShanhai$refreshLoadedPatternBuffer"),
                "父类 onLoad 已解码并发布全部样板，不得保留延迟逐槽扫描");
        assertFalse(source.contains("gtShanhai$resetLoadedPatternSlot"),
                "不得在父类写入电路缓存后再次清空槽缓存");
        assertFalse(source.contains("gtShanhai$autoMatchRecipeType"),
                "不得再向非星律样板总成注入配方类型自动匹配");
        assertFalse(source.contains("if (self instanceof RecipeTypePatternBufferPartMachine) return;"),
                "禁止保留专门修改非星律实例的反向类型守卫");
    }

    @Test
    void rewriteStartsFromBaseRecipeInsteadOfMultiplyingCurrentOutputsAgain() throws IOException {
        String source = read(HELPER);

        assertTrue(source.contains("rewritePatternOutputMultiplier"));
        assertTrue(source.contains("createScaledRecipeOutputs(recipe, targetMultiplier, outputContainers)"));
        assertTrue(source.contains("rewriteCycleContainerInputs"));
        assertTrue(source.contains("rewritePatternOutputMultiplierDirect(processingPattern, level,\n"
                        + "                requestedMultiplier, containerMultiplier)"),
                "反查 GTRecipe 失败时也要按神锻模式直接改写当前内部样板输出");
        assertTrue(source.contains("multiplyCycleContainerStacks(pattern.getSparseOutputs(), targetMultiplier, false)"));
        assertTrue(source.contains("PatternDetailsHelper.encodeProcessingPattern"));
    }

    @Test
    void stellarBufferCachesRewrittenMultiplierPatterns() throws IOException {
        String source = read(MACHINE);
        String method = extractBlock(source, "public IPatternDetails gtShanhai$applyOutputMultiplier(");

        assertTrue(source.contains("outputMultiplierPatternCache"),
                "神锻样板模式不得每次查询都重新查配方和 encode/decode 样板");
        assertTrue(method.contains("DShanhaiRecipeModifierAPI.getPatternCacheRevision()"),
                "倍率样板缓存必须随运行期配方修改失效");
        assertTrue(source.contains("patternDefinitionHash"),
                "缓存键必须按样板定义 NBT 复用，不能绑定每次 decode 得到的新对象身份");
        assertTrue(method.contains("makeOutputMultiplierPatternCacheKey(pattern, stack, recipeTypeId, multiplier, forgeMultiplier, recipeRevision)"));
        assertTrue(method.contains("outputMultiplierPatternCache.get(cacheKey)"));
        assertTrue(method.contains("cached.matches(pattern, stack, recipeTypeId, multiplier, forgeMultiplier, recipeRevision)"));
        assertTrue(method.contains("outputMultiplierPatternCache.put(cacheKey"));
        assertTrue(!source.contains("System.identityHashCode(pattern)"),
                "getRealPattern 可能重新 decode，同一栈不应因对象 identity 变化穿透缓存");
        assertTrue(source.contains("clearOutputMultiplierPatternCache();"),
                "倍率、样板或配方缓存变化时必须清掉重写样板缓存");
    }

    @Test
    void stellarBufferAppliesHostMultiplierPerRecipeType() throws IOException {
        String source = read(MACHINE);
        String apply = extractBlock(source, "public IPatternDetails gtShanhai$applyOutputMultiplier(");
        String sync = extractBlock(source, "public void syncOutputMultiplierFromHost()");
        String poll = extractBlock(source, "private void pollOutputMultiplierHostState()");

        assertTrue(apply.contains("resolvePatternOutputMultiplier(recipeTypeId)"),
                "伪神/子模块倍率必须按当前样板配方类型解析，不能直接使用全局 patternOutputMultiplier");
        assertTrue(source.contains("resolveConnectedHostOutputMultiplier(@Nullable String recipeTypeId)"));
        assertTrue(source.contains("OutputMultiplierResolver.resolveHostOutputMultiplier(\n"
                + "                getControllers(), getLevel(), getPos(), recipeTypeId)"));
        assertTrue(source.contains("resolveConnectedUniversalHostOutputMultiplier()"),
                "读宿主必须区分全局倍率与伪神的配方类型专属倍率");
        assertTrue(sync.contains("long universalMultiplier = resolveConnectedUniversalHostOutputMultiplier();"));
        assertTrue(sync.contains("applyOutputMultiplierSettings(true, universalMultiplier)"),
                "原初等全局宿主倍率必须写回输入栏，恢复读宿主按钮的可见效果");
        assertFalse(sync.contains("applyOutputMultiplierSettings(true, multiplier)"),
                "伪神最大倍率不能写成所有样板共享的手动倍率");
        assertFalse(poll.contains("applyOutputMultiplierSettings(true, detected)"),
                "宿主 recipe-type-aware 倍率变化时只刷新可见样板，不能覆盖手动倍率字段");
        assertTrue(poll.contains("refreshChangedHostOutputMultiplierPatterns(detectedUniversal)"),
                "宿主全局倍率变化时必须写回星律内部倍率字段");
        String refresh = extractBlock(source, "private void refreshChangedHostOutputMultiplierPatterns(");
        assertTrue(refresh.contains("patternOutputMultiplier = universalMultiplier;"));
    }

    @Test
    void forgeModeFollowsDynamicHostMultiplierAndOriginalContainerRules() throws IOException {
        String machine = read(MACHINE);
        String helper = read(HELPER);
        String apply = extractBlock(machine, "public IPatternDetails gtShanhai$applyOutputMultiplier(");
        String rewrite = extractBlock(helper, "public static IPatternDetails rewritePatternOutputMultiplier(IPatternDetails pattern, Level level,\n"
                + "            String recipeTypeId, long requestedMultiplier, long forgeMultiplier)");

        // 伪神倍率是 1~15 的连续值：缓存键、可见戳都要带上伪神自身倍率，封顶 15 之前每升一格都要重写
        assertTrue(apply.contains("resolvePatternForgeMultiplier(recipeTypeId)"));
        assertTrue(apply.contains("rewritePatternOutputMultiplier(\n"
                        + "                pattern, getLevel(), recipeTypeId, multiplier, forgeMultiplier)"));
        assertTrue(machine.contains("confirmedPatternForgeMultipliers.clear();"),
                "宿主倍率确认变化后，伪神自身倍率的确认缓存必须一起失效");
        assertTrue(machine.contains("OutputMultiplierResolver.resolveForgeOutputMultiplier(getControllers(), recipeTypeId)"));
        assertTrue(machine.contains("visibleOutputMultiplierStampMatches(slot, patternStack, multiplier, forgeMultiplier)"),
                "总倍率被手动倍率顶住时，伪神倍率升一格也必须让可见样板重写");

        // 原版 copyAndModifyRecipe：容器输入只吃伪神倍率；叠加层(枢纽/线程/引力波)只放大产出
        assertTrue(rewrite.contains("long containerMultiplier = forgeContext ? forgeMultiplier : targetMultiplier;"));
        assertTrue(rewrite.contains("inputs, currentMultiplier, containerMultiplier, inputContainers"));
        // 容器身份取配方内容的 recipe_cycle_container 槽名，未打标的 ultimate_material_forge / 子模块配方按普通物品放大
        assertTrue(helper.contains("RecipeCalculationHelper.INSTANCE.isRecipeCycleContainerContent(content)"));
        assertTrue(rewrite.contains("taggedContainerKeys(recipe.getInputContents(ItemRecipeCapability.CAP))"));
        assertTrue(rewrite.contains("taggedContainerKeys(recipe.getOutputContents(ItemRecipeCapability.CAP))"));

        // 空罐子：三条 stellar_forge 配方倍率 >= 2 时追加 单位量 x (倍率-1)
        assertTrue(rewrite.contains("rewrittenInputs = appendForgeSpecialInput(rewrittenInputs, recipe, forgeMultiplier);"));
        assertTrue(helper.contains("getFORGE_OF_THE_ANTICHRIST_SPECIAL_INPUT_RULES()"));
        assertTrue(helper.contains("ForgeOutputMultiplier.specialInputExtra("));
        assertTrue(helper.contains("AEProcessingPattern.MAX_INPUT_SLOTS"),
                "追加输入不能撑爆 AE 加工样板 81 格输入上限");
    }

    @Test
    void stellarBufferPublishesRewrittenPatternsToAeCraftingProvider() throws IOException {
        String source = read(MACHINE);
        String refreshOne = extractBlock(source, "private boolean refreshVisibleOutputMultiplierPattern(");
        String available = extractBlock(source, "public List<IPatternDetails> getAvailablePatterns()");

        assertTrue(source.contains("MEPatternBufferSlot2PatternAccessor"),
                "AE 下单读取 GTLCore slot2PatternMap，不能只改 getRealPattern 的临时返回值");
        assertTrue(refreshOne.contains("gtShanhai$getSlot2PatternMap()"));
        assertTrue(refreshOne.contains("createOutputMultiplierBasePattern(slot, patternStack)"),
                "刷新 AE 可见样板时必须从槽内原始样板重新构造 base pattern，避免反复乘已改写 pattern");
        assertTrue(refreshOne.contains("gtShanhai$applyOutputMultiplier(basePattern, patternStack)"));
        assertTrue(refreshOne.contains("slot2PatternMap.put(slot, effectivePattern)"),
                "星律倍率必须写回 AE 可见的内部样板 map，计划数量才会变成倍率后数量");
        assertTrue(refreshOne.contains("removeSlotFromGTRecipeCache(slot)"),
                "倍率变化后旧配方缓存必须失效，避免继续按 1x 样板执行");
        assertTrue(source.contains("reCalculatePatternSlotMap();"));
        assertTrue(source.contains("needPatternSync = true;"));
        assertTrue(available.contains("refreshVisibleOutputMultiplierPatterns(false)"),
                "AE 查询可用样板前要自校正一次，防止加载后先暴露旧 1x pattern");
        assertTrue(available.contains("publishedProductOutputsMissMultiplier()"),
                "AE 查询时若已发布样板仍是 1x，必须重新改写，不能把脏标记清掉后永远暴露 1x");
        String helper = read(HELPER);
        assertTrue(helper.contains("productOutputsReflectMultiplier"),
                "倍率改写不能在循环容器除不尽时直接退回 1x 样板");
        assertFalse(helper.contains("if (rewrittenInputs == null) return pattern"),
                "循环容器改写失败不得放弃整张样板的产出放大");
        assertTrue(helper.contains("PatternByproductOrder.copyDefinitionTags(source, encoded)"),
                "倍率重编码必须保留副产物下单根标签，否则 AE 可合成索引只剩主产物");
        assertTrue(helper.contains("keepsByproductOrder"),
                "重编码丢掉副产物标识时不得把这张样板发布给 AE");
    }

    @Test
    void availablePatternRefreshAvoidsRepeatedFullScansAndMapRebuilds() throws IOException {
        String source = read(MACHINE);
        String refreshOne = extractBlock(source, "private boolean refreshVisibleOutputMultiplierPattern(");
        String onChange = extractBlock(source, "protected void onPatternChange(int index)");
        String onLoad = extractBlock(source, "public void onLoad()");
        String refreshAll = extractBlock(source, "protected void refreshAllByProduct()");
        String available = extractBlock(source, "public List<IPatternDetails> getAvailablePatterns()");

        assertTrue(source.contains("outputMultiplierPatternsRefreshNeeded"),
                "倍率样板全量校正必须有脏标记，不能每次 AE 查询都重解码全部槽位");
        assertTrue(source.contains("visibleOutputMultiplierStampMatches"),
                "同一槽的样板、倍率和配方版本没变时，不得再次解码并重查配方");
        assertTrue(refreshOne.contains("sameVisiblePattern(currentPattern, effectivePattern)"),
                "产出数量没变时不得再标 needPatternSync，否则 AE 每个 tick 重建提供者并重扫配方");
        assertTrue(source.contains("confirmedPatternOutputMultipliers"),
                "热路径必须复用已确认的配方类型倍率，不能在宿主空闲/工作跳变时改变缓存键");
        assertTrue(available.contains("wildcardPatterns.isEmpty()) return patterns"),
                "无通配样板时必须直接复用父类不可变列表，避免重复复制");
        assertFalse(refreshOne.contains("reCalculatePatternSlotMap();"),
                "单槽倍率刷新不能重复执行父类已经完成的全局槽位映射重算");
        assertFalse(onChange.contains("refreshVisibleOutputMultiplierPattern(index, true)"),
                "父类 getRealPattern 已完成单槽倍率改写，子类不得再次解码同一张样板");
        assertTrue(onLoad.indexOf("outputMultiplierPatternsRefreshNeeded = false;")
                        < onLoad.indexOf("getAvailablePatterns()"),
                "父类加载已发布倍率样板，虚拟物品恢复前必须跳过重复的全槽倍率解码");
        assertFalse(refreshAll.contains("refreshVisibleOutputMultiplierPatterns(true)"),
                "父类 refreshAllByProduct 已经通过 getRealPattern 重建倍率样板，不得紧接着再全量解码");
    }

    @Test
    void multiplierRefreshAvoidsQuadraticReflectiveRefundSlotLookup() throws IOException {
        String machine = read(MACHINE);
        String mixin = read(VIRTUAL_BUFFER_MIXIN);
        String wildcardRefund = extractBlock(machine, "private void refundWildcardSlot(MEPatternBufferPartMachineBase.InternalSlot slot)");
        String refund = extractBlock(mixin, "private void gtShanhai$stripVirtualTargetsBeforeRefund(");
        String findSlot = extractBlock(mixin, "private Object gtShanhai$findSlotByInventories(");

        assertTrue(mixin.contains("IdentityHashMap"),
                "退款时应按库存对象身份缓存 InternalSlot");
        assertTrue(wildcardRefund.contains(
                        "access.gtShanhai$indexRefundSlot(slot, slot.getItemInventory(), slot.getFluidInventory())"),
                "星律已知当前通配符槽时必须零反射登记，避免首次退款扫描全部槽位");
        assertTrue(refund.contains("if (!gtShanhai$hasVirtualRefundState(itemInventory, fluidInventory)) return;"),
                "普通槽无虚拟状态时必须在定位 InternalSlot 前立即返回");
        assertTrue(findSlot.contains("gtShanhai$slotByItemInventory.get(itemInventory)"),
                "正常退款必须 O(1) 查询槽位");
        assertTrue(findSlot.contains("gtShanhai$rebuildSlotInventoryIndex()"),
                "其它 GTLCore 总成首次未命中必须自动构建身份索引");
        assertTrue(!findSlot.contains("for (int i = 0; i < getInternalSlotCount(); i++)"),
                "每次退款不得重新扫描全部 InternalSlot");
        assertTrue(mixin.contains("gtShanhai$getInternalSlotMethod"),
                "兜底索引构建使用的反射 Method 必须只解析一次并复用");
    }

    /** 工作区按 autocrlf 检出成 CRLF，多行断言统一按 LF 比对。 */
    private static String read(Path path) throws IOException {
        return Files.readString(path).replace("\r\n", "\n");
    }

    private static String extractBlock(String source, String declaration) {
        int start = source.indexOf(declaration);
        assertTrue(start >= 0, "缺少方法声明: " + declaration);
        int openBrace = source.indexOf('{', start);
        int depth = 0;
        for (int i = openBrace; i < source.length(); i++) {
            char current = source.charAt(i);
            if (current == '{') depth++;
            if (current == '}' && --depth == 0) {
                return source.substring(openBrace, i + 1);
            }
        }
        throw new AssertionError("方法体未闭合: " + declaration);
    }
}
