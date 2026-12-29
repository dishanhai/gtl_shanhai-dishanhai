package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * 山海模组网络通道。
 * 用于向客户端广播机器成形/解体的环隐藏操作。
 */
public class ShanhaiNetwork {

    private static final String PROTOCOL_VERSION = "56";
    private static final ResourceLocation CHANNEL_NAME = new ResourceLocation(GTDishanhaiMod.MOD_ID, "main");
    private static int packetId = 0;

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            CHANNEL_NAME,
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    public static void init() {
        CHANNEL.registerMessage(
                packetId++,
                SHideRingPacket.class,
                SHideRingPacket::encode,
                SHideRingPacket::new,
                ShanhaiNetwork::handleHideRing
        );
        CHANNEL.registerMessage(
                packetId++,
                SelectableRecipeTypeSetPacket.class,
                SelectableRecipeTypeSetPacket::encode,
                SelectableRecipeTypeSetPacket::new,
                SelectableRecipeTypeSetPacket::handle
        );
        CHANNEL.registerMessage(
                packetId++,
                FtbqQueueTaskPacket.class,
                FtbqQueueTaskPacket::encode,
                FtbqQueueTaskPacket::new,
                FtbqQueueTaskPacket::handle
        );
        CHANNEL.registerMessage(
                packetId++,
                FtbqSubmitterListRequestPacket.class,
                FtbqSubmitterListRequestPacket::encode,
                FtbqSubmitterListRequestPacket::new,
                FtbqSubmitterListRequestPacket::handle
        );
        CHANNEL.registerMessage(
                packetId++,
                FtbqSubmitterListResponsePacket.class,
                FtbqSubmitterListResponsePacket::encode,
                FtbqSubmitterListResponsePacket::new,
                FtbqSubmitterListResponsePacket::handle
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopActionPacket.class,
                ShopActionPacket::encode,
                ShopActionPacket::new,
                ShopActionPacket::handle
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopOpenPacket.class,
                ShopOpenPacket::encode,
                ShopOpenPacket::new,
                ShopOpenPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopEditPacket.class,
                ShopEditPacket::encode,
                ShopEditPacket::new,
                ShopEditPacket::handle
        );
        CHANNEL.registerMessage(
                packetId++,
                CurrencyActionPacket.class,
                CurrencyActionPacket::encode,
                CurrencyActionPacket::new,
                CurrencyActionPacket::handle
        );
        CHANNEL.registerMessage(
                packetId++,
                WalletAccountSyncPacket.class,
                WalletAccountSyncPacket::encode,
                WalletAccountSyncPacket::new,
                WalletAccountSyncPacket::handle
        );
        CHANNEL.registerMessage(
                packetId++,
                ExchangePacket.class,
                ExchangePacket::encode,
                ExchangePacket::new,
                ExchangePacket::handle
        );
        CHANNEL.registerMessage(
                packetId++,
                ExchangeEditPacket.class,
                ExchangeEditPacket::encode,
                ExchangeEditPacket::new,
                ExchangeEditPacket::handle
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopRefreshPacket.class,
                ShopRefreshPacket::encode,
                ShopRefreshPacket::new,
                ShopRefreshPacket::handle
        );
        CHANNEL.registerMessage(
                packetId++,
                WalletOpenRequestPacket.class,
                WalletOpenRequestPacket::encode,
                WalletOpenRequestPacket::new,
                WalletOpenRequestPacket::handle
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopSettingsPacket.class,
                ShopSettingsPacket::encode,
                ShopSettingsPacket::new,
                ShopSettingsPacket::handle
        );
        // 商店目录分块包必须追加注册，避免移动现有消息 ID；方向固定，阻止反向伪造。
        CHANNEL.registerMessage(
                packetId++,
                ShopCatalogChunkRequestPacket.class,
                ShopCatalogChunkRequestPacket::encode,
                ShopCatalogChunkRequestPacket::new,
                ShopCatalogChunkRequestPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopCatalogChunkPacket.class,
                ShopCatalogChunkPacket::encode,
                ShopCatalogChunkPacket::new,
                ShopCatalogChunkPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopCatalogManifestPacket.class,
                ShopCatalogManifestPacket::encode,
                ShopCatalogManifestPacket::new,
                ShopCatalogManifestPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopCatalogStatePacket.class,
                ShopCatalogStatePacket::encode,
                ShopCatalogStatePacket::new,
                ShopCatalogStatePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopCostPreviewRequestPacket.class,
                ShopCostPreviewRequestPacket::encode,
                ShopCostPreviewRequestPacket::new,
                ShopCostPreviewRequestPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopCostPreviewPacket.class,
                ShopCostPreviewPacket::encode,
                ShopCostPreviewPacket::new,
                ShopCostPreviewPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopAutoCraftRequestPacket.class,
                ShopAutoCraftRequestPacket::encode,
                ShopAutoCraftRequestPacket::new,
                ShopAutoCraftRequestPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopAutoCraftPlanPacket.class,
                ShopAutoCraftPlanPacket::encode,
                ShopAutoCraftPlanPacket::new,
                ShopAutoCraftPlanPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopAutoCraftConfirmPacket.class,
                ShopAutoCraftConfirmPacket::encode,
                ShopAutoCraftConfirmPacket::new,
                ShopAutoCraftConfirmPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopReorderPacket.class,
                ShopReorderPacket::encode,
                ShopReorderPacket::new,
                ShopReorderPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopCartEditPacket.class,
                ShopCartEditPacket::encode,
                ShopCartEditPacket::new,
                ShopCartEditPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopCartSyncPacket.class,
                ShopCartSyncPacket::encode,
                ShopCartSyncPacket::new,
                ShopCartSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopCartPurchaseResultPacket.class,
                ShopCartPurchaseResultPacket::encode,
                ShopCartPurchaseResultPacket::new,
                ShopCartPurchaseResultPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopFavoriteEditPacket.class,
                ShopFavoriteEditPacket::encode,
                ShopFavoriteEditPacket::new,
                ShopFavoriteEditPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopFavoriteSyncPacket.class,
                ShopFavoriteSyncPacket::encode,
                ShopFavoriteSyncPacket::new,
                ShopFavoriteSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopToggleHiddenPacket.class,
                ShopToggleHiddenPacket::encode,
                ShopToggleHiddenPacket::new,
                ShopToggleHiddenPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopBatchManagePacket.class,
                ShopBatchManagePacket::encode,
                ShopBatchManagePacket::new,
                ShopBatchManagePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                CurrencyAeBalanceRequestPacket.class,
                CurrencyAeBalanceRequestPacket::encode,
                CurrencyAeBalanceRequestPacket::new,
                CurrencyAeBalanceRequestPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                CurrencyAeBalancePacket.class,
                CurrencyAeBalancePacket::encode,
                CurrencyAeBalancePacket::new,
                CurrencyAeBalancePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                packetId++,
                PatternSourceRequestPacket.class,
                PatternSourceRequestPacket::encode,
                PatternSourceRequestPacket::decode,
                PatternSourceRequestPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                PatternSourceResponsePacket.class,
                PatternSourceResponsePacket::encode,
                PatternSourceResponsePacket::decode,
                PatternSourceResponsePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        // 会员中心（会员购买 + 银行存/贷）追加注册，避免移动现有消息 ID
        CHANNEL.registerMessage(
                packetId++,
                ShopMembershipBuyPacket.class,
                ShopMembershipBuyPacket::encode,
                ShopMembershipBuyPacket::new,
                ShopMembershipBuyPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopBankActionPacket.class,
                ShopBankActionPacket::encode,
                ShopBankActionPacket::new,
                ShopBankActionPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopBankQueryRequestPacket.class,
                ShopBankQueryRequestPacket::encode,
                ShopBankQueryRequestPacket::new,
                ShopBankQueryRequestPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopBankQueryPacket.class,
                ShopBankQueryPacket::encode,
                ShopBankQueryPacket::new,
                ShopBankQueryPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        // 分类页签拖拽排序追加注册，避免移动现有消息 ID
        CHANNEL.registerMessage(
                packetId++,
                ShopCategoryReorderPacket.class,
                ShopCategoryReorderPacket::encode,
                ShopCategoryReorderPacket::new,
                ShopCategoryReorderPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShanhaiStructureHighlightPacket.class,
                ShanhaiStructureHighlightPacket::encode,
                ShanhaiStructureHighlightPacket::new,
                ShanhaiStructureHighlightPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShanhaiPatternContainerMetadataPacket.class,
                ShanhaiPatternContainerMetadataPacket::encode,
                ShanhaiPatternContainerMetadataPacket::decode,
                ShanhaiPatternContainerMetadataPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShanhaiPatternRemoteConfigPacket.class,
                ShanhaiPatternRemoteConfigPacket::encode,
                ShanhaiPatternRemoteConfigPacket::decode,
                ShanhaiPatternRemoteConfigPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShanhaiPatternTerminalOpenRequestPacket.class,
                ShanhaiPatternTerminalOpenRequestPacket::encode,
                ShanhaiPatternTerminalOpenRequestPacket::decode,
                ShanhaiPatternTerminalOpenRequestPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        // 量子 CPU 状态提示追加注册，避免移动现有消息 ID。
        CHANNEL.registerMessage(
                packetId++,
                QuantumCraftingStatusRequestPacket.class,
                QuantumCraftingStatusRequestPacket::encode,
                QuantumCraftingStatusRequestPacket::decode,
                QuantumCraftingStatusRequestPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                QuantumCraftingStatusResponsePacket.class,
                QuantumCraftingStatusResponsePacket::encode,
                QuantumCraftingStatusResponsePacket::decode,
                QuantumCraftingStatusResponsePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        // 「任务 → 商店商品」手动绑定：同样追加在末尾，不动上面任何现有消息 ID
        CHANNEL.registerMessage(
                packetId++,
                ShopQuestLinkSyncPacket.class,
                ShopQuestLinkSyncPacket::encode,
                ShopQuestLinkSyncPacket::new,
                ShopQuestLinkSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopQuestLinkEditPacket.class,
                ShopQuestLinkEditPacket::encode,
                ShopQuestLinkEditPacket::new,
                ShopQuestLinkEditPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopSubmissionSyncPacket.class,
                ShopSubmissionSyncPacket::encode,
                ShopSubmissionSyncPacket::new,
                ShopSubmissionSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopSubmitPacket.class,
                ShopSubmitPacket::encode,
                ShopSubmitPacket::new,
                ShopSubmitPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopStageEditPacket.class,
                ShopStageEditPacket::encode,
                ShopStageEditPacket::new,
                ShopStageEditPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                JeiPatternQuickEncodeRequestPacket.class,
                JeiPatternQuickEncodeRequestPacket::encode,
                JeiPatternQuickEncodeRequestPacket::new,
                JeiPatternQuickEncodeRequestPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                JeiPatternByproductUploadRequestPacket.class,
                JeiPatternByproductUploadRequestPacket::encode,
                JeiPatternByproductUploadRequestPacket::new,
                JeiPatternByproductUploadRequestPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopStagePreviewRequestPacket.class,
                ShopStagePreviewRequestPacket::encode,
                ShopStagePreviewRequestPacket::new,
                ShopStagePreviewRequestPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShopStagePreviewPacket.class,
                ShopStagePreviewPacket::encode,
                ShopStagePreviewPacket::new,
                ShopStagePreviewPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        // JEI 收藏缺失项查询追加注册，保持既有消息 ID 不移动。
        CHANNEL.registerMessage(
                packetId++,
                JeiBookmarkMissingItemsRequestPacket.class,
                JeiBookmarkMissingItemsRequestPacket::encode,
                JeiBookmarkMissingItemsRequestPacket::new,
                JeiBookmarkMissingItemsRequestPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                JeiBookmarkMissingItemsResponsePacket.class,
                JeiBookmarkMissingItemsResponsePacket::encode,
                JeiBookmarkMissingItemsResponsePacket::new,
                JeiBookmarkMissingItemsResponsePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        // 货币中心快速售出追加注册，保持既有消息 ID 不移动。
        CHANNEL.registerMessage(
                packetId++,
                CurrencyQuickSellPacket.class,
                CurrencyQuickSellPacket::encode,
                CurrencyQuickSellPacket::new,
                CurrencyQuickSellPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                RecipeEditorQueryPacket.class,
                RecipeEditorQueryPacket::encode,
                RecipeEditorQueryPacket::new,
                RecipeEditorQueryPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                RecipeEditorCommitPacket.class,
                RecipeEditorCommitPacket::encode,
                RecipeEditorCommitPacket::new,
                RecipeEditorCommitPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                RecipeEditorResultPacket.class,
                RecipeEditorResultPacket::encode,
                RecipeEditorResultPacket::new,
                RecipeEditorResultPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        // 中子星渲染控制追加注册，保持既有消息 ID 不移动。
        CHANNEL.registerMessage(
                packetId++,
                PrimordialStarRenderActionPacket.class,
                PrimordialStarRenderActionPacket::encode,
                PrimordialStarRenderActionPacket::new,
                PrimordialStarRenderActionPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        // 配方编辑器详情追加注册，保持既有消息 ID 不移动。
        CHANNEL.registerMessage(
                packetId++,
                RecipeEditorDetailPacket.class,
                RecipeEditorDetailPacket::encode,
                RecipeEditorDetailPacket::new,
                RecipeEditorDetailPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                RecipeEditorMachinePacket.class,
                RecipeEditorMachinePacket::encode,
                RecipeEditorMachinePacket::new,
                RecipeEditorMachinePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                RecipeEditorDraftRequestPacket.class,
                RecipeEditorDraftRequestPacket::encode,
                RecipeEditorDraftRequestPacket::new,
                RecipeEditorDraftRequestPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                RecipeEditorDraftSyncPacket.class,
                RecipeEditorDraftSyncPacket::encode,
                RecipeEditorDraftSyncPacket::new,
                RecipeEditorDraftSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                packetId++,
                RecipeEditorExportPacket.class,
                RecipeEditorExportPacket::encode,
                RecipeEditorExportPacket::new,
                RecipeEditorExportPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                RecipeEditorEncodePacket.class,
                RecipeEditorEncodePacket::encode,
                RecipeEditorEncodePacket::new,
                RecipeEditorEncodePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                RecipeEditorJeiOpenPacket.class,
                RecipeEditorJeiOpenPacket::encode,
                RecipeEditorJeiOpenPacket::new,
                RecipeEditorJeiOpenPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                packetId++,
                ShanhaiPatternStellarDetailPacket.class,
                ShanhaiPatternStellarDetailPacket::encode,
                ShanhaiPatternStellarDetailPacket::decode,
                ShanhaiPatternStellarDetailPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        // 详情页买卖的结构化回执（驱动确认按钮的等待 / 成功 / 部分 / 未成交反馈）
        CHANNEL.registerMessage(
                packetId++,
                ShopActionResultPacket.class,
                ShopActionResultPacket::encode,
                ShopActionResultPacket::new,
                ShopActionResultPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(packetId++, PatternGeneratorOpenPacket.class,
                PatternGeneratorOpenPacket::encode, PatternGeneratorOpenPacket::new,
                PatternGeneratorOpenPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, PatternGeneratorActionPacket.class,
                PatternGeneratorActionPacket::encode, PatternGeneratorActionPacket::new,
                PatternGeneratorActionPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(packetId++, PatternGeneratorStatePacket.class,
                PatternGeneratorStatePacket::encode, PatternGeneratorStatePacket::new,
                PatternGeneratorStatePacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, PatternGeneratorPresetPacket.class,
                PatternGeneratorPresetPacket::encode, PatternGeneratorPresetPacket::new,
                PatternGeneratorPresetPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, UltimateTerminalConfigPacket.class,
                UltimateTerminalConfigPacket::encode, UltimateTerminalConfigPacket::new,
                UltimateTerminalConfigPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(packetId++, UltimateTerminalNetworkStatus.Request.class,
                UltimateTerminalNetworkStatus.Request::encode, UltimateTerminalNetworkStatus.Request::new,
                UltimateTerminalNetworkStatus.Request::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(packetId++, UltimateTerminalNetworkStatus.Reply.class,
                UltimateTerminalNetworkStatus.Reply::encode, UltimateTerminalNetworkStatus.Reply::new,
                UltimateTerminalNetworkStatus.Reply::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, ShanhaiTerminalReportPacket.class,
                ShanhaiTerminalReportPacket::encode, ShanhaiTerminalReportPacket::new,
                ShanhaiTerminalReportPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, StellarWarningDismissPacket.class,
                StellarWarningDismissPacket::encode, StellarWarningDismissPacket::new,
                StellarWarningDismissPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(packetId++, ShopBranchCopyPacket.class,
                ShopBranchCopyPacket::encode, ShopBranchCopyPacket::new,
                ShopBranchCopyPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(packetId++, ShopAvailabilityPacket.class,
                ShopAvailabilityPacket::encode, ShopAvailabilityPacket::new, ShopAvailabilityPacket::handle);
        CHANNEL.registerMessage(packetId++, ShanhaiPatternTerminalUpdateChunkPacket.class,
                ShanhaiPatternTerminalUpdateChunkPacket::encode, ShanhaiPatternTerminalUpdateChunkPacket::decode,
                ShanhaiPatternTerminalUpdateChunkPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, ShopPersonalHiddenSyncPacket.class,
                ShopPersonalHiddenSyncPacket::encode, ShopPersonalHiddenSyncPacket::new,
                ShopPersonalHiddenSyncPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, GuixuAnnihilationPacket.class,
                GuixuAnnihilationPacket::encode, GuixuAnnihilationPacket::new,
                GuixuAnnihilationPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, StarLifterSyncPacket.class,
                StarLifterSyncPacket::encode, StarLifterSyncPacket::new,
                StarLifterSyncPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, StarLifterVisualPacket.class,
                StarLifterVisualPacket::encode, StarLifterVisualPacket::new,
                StarLifterVisualPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, GuixuMonitorOpenPacket.class,
                GuixuMonitorOpenPacket::encode, GuixuMonitorOpenPacket::new,
                GuixuMonitorOpenPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(packetId++, OrbitalMaterialPacket.class,
                OrbitalMaterialPacket::encode, OrbitalMaterialPacket::new,
                OrbitalMaterialPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, OrbitalVisualPacket.class,
                OrbitalVisualPacket::encode, OrbitalVisualPacket::new,
                OrbitalVisualPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, OrbitalTerminalPacket.class, OrbitalTerminalPacket::encode,
                OrbitalTerminalPacket::new, OrbitalTerminalPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, OrbitalTerminalPacket.Request.class, OrbitalTerminalPacket.Request::encode,
                OrbitalTerminalPacket.Request::new, OrbitalTerminalPacket.Request::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(packetId++, MillenniumSyncPacket.class, MillenniumSyncPacket::encode,
                MillenniumSyncPacket::new, MillenniumSyncPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, MillenniumHazardPacket.class, MillenniumHazardPacket::encode,
                MillenniumHazardPacket::new, MillenniumHazardPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, AsteriaSyncPacket.class, AsteriaSyncPacket::encode,
                AsteriaSyncPacket::new, AsteriaSyncPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, StellarLoadPacket.class, StellarLoadPacket::encode,
                StellarLoadPacket::new, StellarLoadPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, StarfallNetwork.Snapshot.class, StarfallNetwork.Snapshot::encode,
                StarfallNetwork.Snapshot::new, StarfallNetwork.Snapshot::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, StarfallNetwork.Request.class, StarfallNetwork.Request::encode,
                StarfallNetwork.Request::new, StarfallNetwork.Request::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        RecipeSyncPacket.init();
        StarLifterHudNetwork.init();
        com.dishanhai.gt_shanhai.common.machine.aetherophasic.AetherophasicStructureReload.init();
    }

    private static void handleHideRing(SHideRingPacket packet, Supplier<net.minecraftforge.network.NetworkEvent.Context> ctx) {
        var context = ctx.get();
        if (context.getDirection().getReceptionSide().isClient()) {
            context.enqueueWork(() -> handleHideRingClient(packet));
        }
        context.setPacketHandled(true);
    }

    @OnlyIn(Dist.CLIENT)
    private static void handleHideRingClient(SHideRingPacket packet) {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) return;
        if (packet.add) {
            // A formed packet may precede the first render. Real blocks stay visible until meshes exist.
            if (!com.dishanhai.gt_shanhai.client.renderer.machine.PrimordialOmegaEngineRingBuffer.hasReadyMeshes()) return;
            if (!com.dishanhai.gt_shanhai.client.ShanhaiRingHelper.canSubstitute(level, packet.pos, packet.facing)) return;
            com.dishanhai.gt_shanhai.client.ShanhaiRingHelper.hideRings(level, packet.pos, packet.facing, true);
        } else {
            com.dishanhai.gt_shanhai.client.ShanhaiRingHelper.restoreRings(level, packet.pos, packet.facing);
        }
    }

    // ========== 快捷发送 ==========

    public static void sendHideRingToClients(ServerLevel level, SHideRingPacket packet) {
        CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), packet);
    }

    public static void sendGuixuAnnihilation(ServerLevel level, GuixuAnnihilationPacket packet) {
        CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), packet);
    }
}
