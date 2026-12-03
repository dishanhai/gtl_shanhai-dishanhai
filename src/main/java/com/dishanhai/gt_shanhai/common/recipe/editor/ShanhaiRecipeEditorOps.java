package com.dishanhai.gt_shanhai.common.recipe.editor;

import com.dishanhai.gt_shanhai.common.recipe.RecipeRebuildService;
import com.dishanhai.gt_shanhai.common.recipe.RecipeOriginalSnapshotStore;
import com.dishanhai.gt_shanhai.api.DShanhaiRecipeModifierAPI;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiFunction;
import java.util.function.Function;

public final class ShanhaiRecipeEditorOps {

    private static final AtomicLong REVISION = new AtomicLong();

    private final ShanhaiRecipeOverrideStore store;
    private final BiFunction<String, String, ShanhaiRecipeBase> editableBases;
    private final BiFunction<String, String, ShanhaiRecipeBase> originalBases;
    private final Function<ShanhaiRecipeBase, String> baseValidator;

    public ShanhaiRecipeEditorOps(ShanhaiRecipeOverrideStore store) {
        this(store,
                (type, id) -> ShanhaiRecipeBase.from(RecipeRebuildService.editableOf(type, id)),
                (type, id) -> ShanhaiRecipeBase.from(RecipeOriginalSnapshotStore.copyOf(type, id)));
    }

    ShanhaiRecipeEditorOps(ShanhaiRecipeOverrideStore store,
                          BiFunction<String, String, ShanhaiRecipeBase> editableBases,
                          BiFunction<String, String, ShanhaiRecipeBase> originalBases) {
        this(store, editableBases, originalBases, ShanhaiRecipeEditorValidation::validateBase);
    }

    ShanhaiRecipeEditorOps(ShanhaiRecipeOverrideStore store,
                          BiFunction<String, String, ShanhaiRecipeBase> editableBases,
                          BiFunction<String, String, ShanhaiRecipeBase> originalBases,
                          Function<ShanhaiRecipeBase, String> baseValidator) {
        this.store = Objects.requireNonNull(store, "store");
        this.editableBases = Objects.requireNonNull(editableBases, "editableBases");
        this.originalBases = Objects.requireNonNull(originalBases, "originalBases");
        this.baseValidator = Objects.requireNonNull(baseValidator, "baseValidator");
    }

    public record Edit(ShanhaiRecipeBase base, String baseFingerprint) {}

    public record Result(Status status, String message, long revision) {
        public enum Status {
            SUCCESS,
            CONFLICT,
            VALIDATION_ERROR,
            REBUILD_FAILED,
            PERMISSION_DENIED
        }
    }

    public Result preview(Edit edit) {
        String validation = validationError(edit);
        if (validation != null) {
            return new Result(Result.Status.VALIDATION_ERROR, validation, REVISION.get());
        }
        return new Result(Result.Status.SUCCESS, "preview-ready", REVISION.get());
    }

    public Result commit(Edit edit) {
        return commitInternal(edit, false);
    }

    private Result commitInternal(Edit edit, boolean requireSnapshot) {
        return storeCommit(edit, requireSnapshot, false, null);
    }

    public Result commit(Edit edit, MinecraftServer server) {
        return commit(edit, server, false, null);
    }

    /**
     * Adds a recipe that has no original. Rejects an id that already exists.
     */
    public Result create(Edit edit, MinecraftServer server) {
        String validation = validationError(edit);
        if (validation != null) {
            return new Result(Result.Status.VALIDATION_ERROR, validation, REVISION.get());
        }
        String id = edit.base().recipeId();
        if (liveIdTaken(id)) {
            return new Result(Result.Status.VALIDATION_ERROR, "这个配方 id 已经存在", REVISION.get());
        }
        if (com.gregtechceu.gtceu.api.registry.GTRegistries.RECIPE_TYPES.get(
                ResourceLocation.tryParse(edit.base().recipeTypeId())) == null) {
            return new Result(Result.Status.VALIDATION_ERROR, "invalid-recipe-type", REVISION.get());
        }
        try {
            store.putCreated(edit.base(), edit.baseFingerprint(), "shanhai-recipe-editor");
        } catch (Exception e) {
            return new Result(Result.Status.REBUILD_FAILED, "override-write-failed", REVISION.get());
        }
        if (server == null) {
            return new Result(Result.Status.SUCCESS, "recipe-created", REVISION.incrementAndGet());
        }
        try {
            RecipeRebuildService.RebuildReport report = RecipeRebuildService.refreshLookupEntries(
                    edit.base().recipeTypeId(), java.util.Set.of(id));
            com.dishanhai.gt_shanhai.network.RecipeSyncPacket.syncRecipeToAll(
                    edit.base().recipeTypeId(), id);
            return new Result(Result.Status.SUCCESS, "recipe-created-and-rebuilt", report.revision());
        } catch (Throwable t) {
            return new Result(Result.Status.REBUILD_FAILED, "override-written-rebuild-failed", REVISION.get());
        }
    }

    private static ShanhaiRecipeBase withRecipeId(ShanhaiRecipeBase base, String recipeId) {
        return base.withRecipeId(recipeId);
    }

    /**
     * {@code keepOriginal} false replaces or removes the opened recipe.
     * True keeps it and writes {@code liveRecipeId} beside it.
     * A null or equal live id keeps the opened id, which is the in-place replace.
     */
    public Result commit(Edit edit, MinecraftServer server, boolean keepOriginal, String liveRecipeId) {
        Result stored = storeCommit(edit, true, keepOriginal, liveRecipeId);
        if (stored.status() != Result.Status.SUCCESS || server == null) return stored;
        try {
            String live = canonicalLive(edit.base().recipeId(), liveRecipeId);
            Optional<ShanhaiRecipeOverrideStore.Entry> written =
                    store.find(edit.base().recipeTypeId(), live);
            RecipeRebuildService.RebuildReport report = RecipeRebuildService.refreshLookupEntries(
                    edit.base().recipeTypeId(),
                    affectedIds(edit.base().recipeId(), live, written));
            com.dishanhai.gt_shanhai.network.RecipeSyncPacket.syncRecipeToAll(
                    edit.base().recipeTypeId(), live);
            if (written.isPresent()
                    && !written.get().keepOriginal()
                    && !written.get().sourceRecipeId().equals(written.get().recipeId())) {
                com.dishanhai.gt_shanhai.network.RecipeSyncPacket.syncRecipeToAll(
                        edit.base().recipeTypeId(), written.get().sourceRecipeId());
            }
            return new Result(Result.Status.SUCCESS, "override-written-and-rebuilt", report.revision());
        } catch (Throwable t) {
            return new Result(Result.Status.REBUILD_FAILED, "override-written-rebuild-failed", REVISION.get());
        }
    }

    private Result storeCommit(Edit edit, boolean requireSnapshot, boolean keepOriginal, String liveRecipeId) {
        String validation = validationError(edit);
        if (validation != null) {
            return new Result(Result.Status.VALIDATION_ERROR, validation, REVISION.get());
        }
        ShanhaiRecipeBase current = currentBase(edit.base());
        if (current == null) {
            if (requireSnapshot) {
                return new Result(Result.Status.VALIDATION_ERROR, "recipe-not-found", REVISION.get());
            }
            // Keep the standalone/KubeJS API deterministic when no runtime
            // snapshot is installed; live packet commits always require one.
            if (!Objects.equals(ShanhaiRecipeFingerprint.of(edit.base()), edit.baseFingerprint())) {
                return new Result(Result.Status.CONFLICT, "base-fingerprint-mismatch", REVISION.get());
            }
        } else if (!Objects.equals(ShanhaiRecipeFingerprint.of(current), edit.baseFingerprint())) {
            return new Result(Result.Status.CONFLICT, "base-fingerprint-mismatch", REVISION.get());
        }
        String opened = edit.base().recipeId();
        String live = canonicalLive(opened, liveRecipeId);
        if (live.isEmpty()) {
            return new Result(Result.Status.VALIDATION_ERROR, "配方 id 不合法", REVISION.get());
        }
        Optional<ShanhaiRecipeOverrideStore.Entry> existing = store.find(edit.base().recipeTypeId(), opened);
        boolean openedAddition = existing
                .filter(entry -> !entry.sourceRecipeId().equals(entry.recipeId()))
                .isPresent();
        boolean openedCreated = existing.map(ShanhaiRecipeOverrideStore.Entry::created).orElse(false);
        String upstream = openedAddition ? existing.get().sourceRecipeId() : opened;
        if (keepOriginal && live.equals(upstream) && !openedCreated) {
            return new Result(Result.Status.VALIDATION_ERROR, "共存需要新的配方 id", REVISION.get());
        }
        if (!live.equals(opened) && liveIdTaken(live)) {
            return new Result(Result.Status.VALIDATION_ERROR, "这个配方 id 已经存在", REVISION.get());
        }
        // Conflict detection uses the current editable recipe. Retirement must always compare
        // against the original datapack source, including when editing a renamed addition.
        ShanhaiRecipeBase source = originalBases.apply(edit.base().recipeTypeId(), upstream);
        String sourceFingerprint = source != null
                ? ShanhaiRecipeFingerprint.of(source)
                : existing.map(ShanhaiRecipeOverrideStore.Entry::baseFingerprint).orElse(edit.baseFingerprint());
        try {
            if (openedCreated) {
                ShanhaiRecipeBase written = live.equals(opened) ? edit.base() : withRecipeId(edit.base(), live);
                store.putCreated(written, edit.baseFingerprint(), "shanhai-recipe-editor");
                if (!keepOriginal && !live.equals(opened)) {
                    store.remove(edit.base().recipeTypeId(), opened);
                }
            } else if (!keepOriginal && live.equals(opened) && !openedAddition) {
                store.put(edit.base(), sourceFingerprint, "shanhai-recipe-editor");
            } else {
                store.putLinked(edit.base(), sourceFingerprint, live, upstream,
                        keepOriginal, "shanhai-recipe-editor");
            }
            return new Result(Result.Status.SUCCESS, "override-written", REVISION.incrementAndGet());
        } catch (Exception e) {
            return new Result(Result.Status.REBUILD_FAILED, "override-write-failed", REVISION.get());
        }
    }

    public Result setIo(
            MinecraftServer server,
            GTRecipe target,
            JsonObject inputs,
            JsonObject outputs,
            JsonObject tickInputs,
            boolean rebuildIndex,
            boolean persist) {
        if (target == null) return invalidResult();
        ShanhaiRecipeBase source = ShanhaiRecipeBase.from(target);
        ShanhaiRecipeBase edited = new ShanhaiRecipeBase(
                source.recipeTypeId(), source.recipeId(), source.duration(), source.eut(),
                inputs == null ? source.inputs() : inputs,
                outputs == null ? source.outputs() : outputs,
                tickInputs == null ? source.tickInputs() : tickInputs,
                source.tickOutputs(),
                source.conditions(),
                source.blastTemp(),
                source.recipeData());
        return applyBaseEdit(new Edit(edited, ShanhaiRecipeFingerprint.of(source)), server, rebuildIndex, persist);
    }

    public Result applyEdits(
            MinecraftServer server,
            GTRecipe target,
            JsonObject inputs,
            JsonObject outputs,
            JsonObject tickInputs,
            Integer duration,
            Long eut,
            JsonArray conditions,
            boolean rebuildIndex,
            boolean persist) {
        if (target == null) return invalidResult();
        ShanhaiRecipeBase source = ShanhaiRecipeBase.from(target);
        ShanhaiRecipeBase edited = new ShanhaiRecipeBase(
                source.recipeTypeId(), source.recipeId(),
                duration == null ? source.duration() : duration,
                eut == null ? source.eut() : eut,
                inputs == null ? source.inputs() : inputs,
                outputs == null ? source.outputs() : outputs,
                tickInputs == null ? source.tickInputs() : tickInputs,
                source.tickOutputs(),
                conditions == null ? source.conditions() : conditions,
                source.blastTemp(),
                source.recipeData());
        return applyBaseEdit(new Edit(edited, ShanhaiRecipeFingerprint.of(source)), server, rebuildIndex, persist);
    }

    public Result removeRecipe(MinecraftServer server, GTRecipe target, boolean persist) {
        if (target == null || target.getId() == null) return invalidResult();
        String recipeId = target.getId().toString();
        boolean removed = DShanhaiRecipeModifierAPI.setRecipeEnabled(recipeId, false);
        if (!removed) {
            return new Result(Result.Status.VALIDATION_ERROR, "recipe-not-found", REVISION.get());
        }
        // setRecipeEnabled 已登記刪除規則並統一重建該類型，這裡只補一次定向同步
        if (server != null && target.recipeType != null && target.recipeType.registryName != null) {
            com.dishanhai.gt_shanhai.network.RecipeSyncPacket.syncRecipeToAll(
                    target.recipeType.registryName.toString(), recipeId);
        }
        return new Result(Result.Status.SUCCESS, persist ? "recipe-removed-and-persisted" : "recipe-removed",
                REVISION.incrementAndGet());
    }

    public Result restore(MinecraftServer server, GTRecipe target) {
        if (target == null || target.getId() == null) return invalidResult();
        String recipeId = target.getId().toString();
        if (target.recipeType == null || target.recipeType.registryName == null) return invalidResult();
        String typeId = target.recipeType.registryName.toString();
        boolean restored = DShanhaiRecipeModifierAPI.restoreDisabledRecipe(typeId, recipeId);
        if (!restored) return new Result(Result.Status.VALIDATION_ERROR, "recipe-not-disabled", REVISION.get());
        if (DShanhaiRecipeModifierAPI.findLookupRecipeById(typeId, recipeId) == null) {
            return new Result(Result.Status.REBUILD_FAILED, "recipe-restore-not-live", REVISION.get());
        }
        if (server != null) {
            com.dishanhai.gt_shanhai.network.RecipeSyncPacket.syncRecipeToAll(
                    typeId, recipeId);
        }
        return new Result(Result.Status.SUCCESS, "recipe-restored", REVISION.incrementAndGet());
    }

    public Result restoreDeleted(String typeId, String recipeId, MinecraftServer server) {
        GTRecipe original = RecipeOriginalSnapshotStore.copyOf(typeId, recipeId);
        if (original == null) original = RecipeRebuildService.editableOf(typeId, recipeId);
        return original == null
                ? new Result(Result.Status.VALIDATION_ERROR, "recipe-snapshot-missing", REVISION.get())
                : restore(server, original);
    }

    public Result rollback(String recipeId) {
        return rollback("", recipeId, null);
    }

    public Result rollback(String recipeId, MinecraftServer server) {
        return rollback("", recipeId, server);
    }

    /**
     * 帶配方類型的回滾：同名 path 可能同時存在於多個類型，
     * 依類型定位才不會 {@code find("")} 亂猜，也不會重建錯類型。
     */
    public Result rollback(String recipeTypeId, String recipeId, MinecraftServer server) {
        if (recipeId == null || recipeId.isEmpty()) return invalidResult();
        String type = recipeTypeId == null ? "" : recipeTypeId;
        Optional<ShanhaiRecipeOverrideStore.Entry> existing =
                type.isEmpty() ? store.find(recipeId)
                        : store.find(type, recipeId).filter(entry -> type.equals(entry.recipeTypeId()));
        if (existing.isEmpty()) {
            return new Result(Result.Status.VALIDATION_ERROR, "override-not-found", REVISION.get());
        }
        try {
            store.remove(type, recipeId);
        } catch (Exception e) {
            return new Result(Result.Status.REBUILD_FAILED, "override-remove-failed", REVISION.get());
        }
        String resolvedType = existing.get().recipeTypeId();
        if (resolvedType == null || resolvedType.isEmpty()) resolvedType = typeIdFor(recipeId);
        if (server == null || resolvedType.isEmpty()) {
            return new Result(Result.Status.SUCCESS, "override-removed", REVISION.incrementAndGet());
        }
        String rebuildType = resolvedType;
        try {
            Set<String> changedIds = affectedIds(existing.get().sourceRecipeId(), recipeId, existing);
            RecipeRebuildService.RebuildReport report =
                    RecipeRebuildService.refreshLookupEntries(rebuildType, changedIds);
            com.dishanhai.gt_shanhai.network.RecipeSyncPacket.syncRecipesToAll(rebuildType, changedIds);
            return new Result(Result.Status.SUCCESS, "override-removed-and-rebuilt", report.revision());
        } catch (Throwable t) {
            return new Result(Result.Status.REBUILD_FAILED, "override-removed-rebuild-failed",
                    REVISION.get());
        }
    }

    /**
     * Explicit restore entry point used by the holo editor. Unlike the old
     * rollback path it also rebuilds when the override file is already absent;
     * this is required after a delete/restore cycle where the live lookup no
     * longer contains the recipe.
     */
    public Result restore(String recipeId, MinecraftServer server) {
        return rollback(recipeId, server);
    }

    public Result undo(String recipeId) {
        return rollback(recipeId);
    }

    private static String typeIdFor(String recipeId) {
        if (recipeId == null || recipeId.isEmpty()) return "";
        for (String typeId : RecipeOriginalSnapshotStore.typeIds()) {
            if (RecipeOriginalSnapshotStore.copyOf(typeId, recipeId) != null) return typeId;
        }
        return "";
    }

    private static boolean valid(Edit edit) {
        return edit != null
                && edit.base() != null
                && !edit.base().recipeTypeId().isEmpty()
                && !edit.base().recipeId().isEmpty()
                && edit.baseFingerprint() != null
                && !edit.baseFingerprint().isEmpty();
    }

    private String validationError(Edit edit) {
        if (!valid(edit)) return "invalid-edit";
        return baseValidator.apply(edit.base());
    }

    private ShanhaiRecipeBase currentBase(ShanhaiRecipeBase requested) {
        if (requested == null) return null;
        return editableBases.apply(requested.recipeTypeId(), requested.recipeId());
    }

    private static Set<String> affectedIds(
            String opened, String live, Optional<ShanhaiRecipeOverrideStore.Entry> written) {
        Set<String> ids = new LinkedHashSet<>();
        if (opened != null && !opened.isEmpty()) ids.add(opened);
        if (live != null && !live.isEmpty()) ids.add(live);
        if (written != null && written.isPresent()) {
            ShanhaiRecipeOverrideStore.Entry entry = written.get();
            if (entry.recipeId() != null && !entry.recipeId().isEmpty()) ids.add(entry.recipeId());
            if (entry.sourceRecipeId() != null && !entry.sourceRecipeId().isEmpty()) {
                ids.add(entry.sourceRecipeId());
            }
        }
        return ids;
    }

    private static String canonicalLive(String opened, String liveRecipeId) {
        if (liveRecipeId == null || liveRecipeId.isBlank()) return opened == null ? "" : opened;
        ResourceLocation parsed = ResourceLocation.tryParse(liveRecipeId.trim());
        return parsed == null ? "" : parsed.toString();
    }

    private boolean liveIdTaken(String liveId) {
        if (store.find(liveId).isPresent()) return true;
        if (DShanhaiRecipeModifierAPI.findRecipeTypeById(liveId) != null) return true;
        for (String typeId : RecipeOriginalSnapshotStore.typeIds()) {
            if (RecipeOriginalSnapshotStore.copyOf(typeId, liveId) != null) return true;
        }
        return false;
    }

    private Result applyBaseEdit(Edit edit, MinecraftServer server, boolean rebuildIndex, boolean persist) {
        if (!valid(edit)) return invalidResult();
        Result result = commitInternal(edit, server != null);
        if (result.status() != Result.Status.SUCCESS || server == null || !rebuildIndex) return result;
        try {
            RecipeRebuildService.RebuildReport report = RecipeRebuildService.refreshLookupEntries(
                    edit.base().recipeTypeId(), Set.of(edit.base().recipeId()));
            com.dishanhai.gt_shanhai.network.RecipeSyncPacket.syncRecipeToAll(
                    edit.base().recipeTypeId(), edit.base().recipeId());
            return new Result(Result.Status.SUCCESS,
                    persist ? "override-written-and-rebuilt" : "override-written-and-rebuilt-session",
                    report.revision());
        } catch (Throwable ignored) {
            return new Result(Result.Status.REBUILD_FAILED, "override-written-rebuild-failed", REVISION.get());
        }
    }

    private static Result invalidResult() {
        return new Result(Result.Status.VALIDATION_ERROR, "invalid-edit", REVISION.get());
    }
}
