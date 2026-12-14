package com.dishanhai.gt_shanhai.common.machine.starlifter;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.AEKeyTypesInternal;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraftforge.registries.ForgeRegistry;
import net.minecraftforge.registries.RegistryBuilder;
import net.minecraftforge.registries.RegistryManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StellarEvolutionLedgerLoadTest {
    @TempDir
    Path directory;

    @Test
    void paidStageAndSubMicroResearchSurviveRestartWithoutRetroactiveCredit() throws Exception {
        var data = new StellarEvolutionSavedData();
        var position = GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO);
        var owner = UUID.randomUUID();
        var site = data.claim(position, position, owner, 7, 0, StellarEvolutionTest.defaults());
        site.advanceProgress(8);
        site.advanceProgress(12);
        var research = data.progress(owner).ledger();
        research.credit(BigInteger.valueOf(999_998));
        research.credit(BigInteger.ONE, 20);
        var saved = data.save(new CompoundTag());
        saved.getList("Owners", Tag.TAG_COMPOUND).getCompound(0).putInt("Stage", 14);
        var reopened = StellarEvolutionSavedData.loadLedger(storage(), writeLedger(saved));
        assertEquals(2, reopened.site(position, owner).progress);
        assertEquals(20, reopened.site(position, owner).millenniumBonus(14));
        var progress = reopened.progress(owner);
        var restored = progress.ledger();
        assertEquals(20, restored.millenniumRemainder());
        var projected = progress.projectedLevel("basic_parallel", 1).ledger();
        assertEquals(BigInteger.TWO, projected.projectedCredit(BigInteger.ONE, 80));
        assertEquals(BigInteger.ONE, projected.previewCredit(projected.projectedCredit(BigInteger.ONE, 80)));
        assertEquals(20, projected.millenniumRemainder());
        assertEquals(BigInteger.ZERO, restored.earned());
        assertEquals(BigInteger.ONE, restored.credit(BigInteger.ONE, 80));
        assertEquals(BigInteger.ONE, restored.remainder());
        assertEquals(0, restored.millenniumRemainder());

        var ownerTag = saved.getList("Owners", Tag.TAG_COMPOUND).getCompound(0);
        var siteTag = saved.getList("Sites", Tag.TAG_COMPOUND).getCompound(0);
        ownerTag.putInt("MillenniumRemainder", 100);
        assertThrows(IllegalArgumentException.class, () -> StellarEvolutionSavedData.load(saved));
        ownerTag.remove("MillenniumRemainder");
        siteTag.putInt("MinimumHarvestStage", 15);
        assertThrows(IllegalArgumentException.class, () -> StellarEvolutionSavedData.load(saved));
        siteTag.remove("MinimumHarvestStage");
        var legacy = StellarEvolutionSavedData.load(saved);
        assertEquals(0, legacy.progress(owner).ledger().millenniumRemainder());
        var inFlight = legacy.site(position, owner);
        assertEquals(2, inFlight.progress);
        inFlight.advanceProgress(14);
        assertEquals(0, inFlight.millenniumBonus(14));
        inFlight.resetProgress();
        assertEquals(80, inFlight.millenniumBonus(14));
    }

    @Test
    void accumulatedResearchBeyondTheInputLimitSurvivesRestart() throws IOException {
        String input = "9".repeat(4096);
        var research = new StellarResearchLedger();
        var scaled = StellarEvolutionSavedData.parseAmount(input).multiply(StellarResearchLedger.SCALE);
        research.credit(scaled);
        research.credit(scaled);

        var account = UUID.randomUUID();
        var accountTag = new CompoundTag();
        accountTag.putUUID("Id", account);
        accountTag.putInt("Stage", 0);
        accountTag.putLong("Revision", 0);
        accountTag.putString("Earned", research.earned().toString());
        accountTag.putString("Spent", BigInteger.ZERO.toString());
        accountTag.putString("Remainder", research.remainder().toString());
        accountTag.put("Technology", new CompoundTag());
        accountTag.put("Queue", new ListTag());
        var owners = new ListTag();
        owners.add(accountTag);
        var saved = new StellarEvolutionSavedData().save(new CompoundTag());
        saved.put("Owners", owners);
        Path file = writeLedger(saved);

        var reopened = StellarEvolutionSavedData.loadLedger(storage(), file);
        assertEquals(research.earned(), reopened.progress(account).ledger().earned());
        assertThrows(IllegalArgumentException.class, () -> StellarEvolutionSavedData.parseAmount(research.earned().toString()));
    }

    @Test
    void unsupportedExistingLedgerIsNeverReplacedDuringAutosave() throws IOException {
        var saved = new CompoundTag();
        saved.putInt("Schema", Integer.MAX_VALUE);
        Path file = writeLedger(saved);
        byte[] contents = Files.readAllBytes(file);
        var storage = storage();

        var unavailable = StellarEvolutionSavedData.loadLedger(storage, file);
        assertFalse(unavailable.available());
        unavailable.setDirty();
        storage.save();
        assertArrayEquals(contents, Files.readAllBytes(file));
        assertSame(unavailable, StellarEvolutionSavedData.loadLedger(storage, file));
    }

    @Test
    void invalidCompressedLedgerLeavesUnrelatedStartupAvailableAndPreservesBytes() throws IOException {
        Path file = directory.resolve("gt_shanhai_stellar_evolution.dat");
        byte[] invalid = {31, (byte) 139, 8, 0};
        Files.write(file, invalid);
        assertNull(StellarEvolutionSavedData.readStartupLedger(file));
        assertFalse(StellarEvolutionSavedData.loadLedger(storage(), file).available());
        assertArrayEquals(invalid, Files.readAllBytes(file));
    }

    @Test
    void genuinelyMissingLedgerCanBeCreated() {
        Path file = directory.resolve("gt_shanhai_stellar_evolution.dat");
        var ledger = StellarEvolutionSavedData.loadLedger(storage(), file);

        assertEquals(0, ledger.save(new CompoundTag()).getList("Owners", Tag.TAG_COMPOUND).size());
        assertFalse(Files.exists(file));
    }

    @Test
    void schemaOneOrdinalAndMissingOptionalFieldsSurviveAutosaveAndRestart() throws IOException {
        var saved = new CompoundTag();
        saved.putInt("Schema", 1);
        var stars = new ListTag();
        var star = new CompoundTag();
        UUID id = UUID.randomUUID();
        star.putUUID("Id", id);
        star.putUUID("Owner", UUID.randomUUID());
        star.putInt("Type", 1);
        var layers = new ListTag();
        for (int i = 0; i < 4; i++) layers.add(StringTag.valueOf("25"));
        star.put("Original", layers);
        star.put("Remaining", layers.copy());
        stars.add(star);
        saved.put("Stars", stars);
        saved.put("Owners", new ListTag());
        saved.put("Sites", new ListTag());
        saved.put("Legacy", new ListTag());
        var file = writeLedger(saved);
        var storage = storage();
        assertEquals("yellow_dwarf", StellarEvolutionSavedData.loadLedger(storage, file).star(id).typeId());
        storage.save();
        assertEquals(3, NbtIo.readCompressed(file.toFile()).getCompound("data").getInt("Schema"));
        assertEquals(BigInteger.valueOf(100), StellarEvolutionSavedData.loadLedger(storage(), file).star(id).reserve().remaining());
    }

    @Test
    void legacyInventoryAndProgressSurviveMigrationAutosaveAndRestart() throws Exception {
        // Schema 2 writer from 0d964394 and the ordinal star type from schema 1 writer dbfa2c61.
        var saved = net.minecraft.nbt.TagParser.parseTag("""
                {Schema:2,Stars:[{Id:[I;0,0,0,1],Owner:[I;0,0,0,2],TypeId:"red_dwarf",Seed:7L,
                 Artificial:0b,Original:["25","25","25","25"],Remaining:["22","25","25","25"]}],
                 Owners:[{Id:[I;0,0,0,2],Stage:2,Revision:4L,Earned:"150",Spent:"11",Remainder:"0",
                 Technology:{basic_parallel:1},Queue:[{Id:"stellar_core_matrix",Levels:1}]}],Legacy:[],
                 Sites:[{Position:{dimension:"minecraft:overworld",pos:[I;4,64,7]},
                 Owner:[I;0,0,0,2],Home:[I;0,0,0,1],ControllerTier:2,Progress:3,UserLimit:7L,
                 RequireFullBatch:1b,HoldOutput:1b,Priority:"balanced",HarvestRecipe:"gt_shanhai:stellar_deconstruction/stellar_harvest",
                 LastParallel:2L,LastLimit:"request",Sequence:5L,Energy:"18446744073709551618",
                 Inputs:[{Key:{"#c":"ae2:i",id:"minecraft:coal"},Amount:"19"}],
                 Outputs:[{Key:{"#c":"ae2:i",id:"minecraft:iron_ingot"},Amount:"41"}],Targets:[{Id:[I;0,0,0,1]}]}]}
                """);
        var schemaOne = saved.copy();
        schemaOne.putInt("Schema", 1);
        var legacyStar = schemaOne.getList("Stars", Tag.TAG_COMPOUND).getCompound(0);
        legacyStar.remove("TypeId");
        legacyStar.putInt("Type", 0);
        try (var ignored = installItemChannel()) {
            for (var legacy : java.util.List.of(schemaOne, saved)) {
                var file = writeLedger(legacy);
                var storage = storage();
                assertInventoryAndProgress(StellarEvolutionSavedData.loadLedger(storage, file));
                storage.save();
                assertEquals(3, NbtIo.readCompressed(file.toFile()).getCompound("data").getInt("Schema"));
                assertInventoryAndProgress(StellarEvolutionSavedData.loadLedger(storage(), file));
            }
        }
    }

    private static void assertInventoryAndProgress(StellarEvolutionSavedData data) {
        var owner = new UUID(0, 2);
        var home = new UUID(0, 1);
        var position = GlobalPos.of(Level.OVERWORLD, new BlockPos(4, 64, 7));
        assertTrue(data.available());
        var progress = data.progress(owner);
        assertEquals(BigInteger.valueOf(139), progress.ledger().available());
        assertEquals(2, progress.stage());
        assertEquals(4, progress.revision());
        assertEquals(1, progress.level("basic_parallel"));
        assertEquals(java.util.List.of(new StellarEvolutionProgress.ResearchOrder("stellar_core_matrix", 1)), progress.queue());
        var site = data.site(position, owner);
        assertEquals(2, site.controllerTier);
        assertEquals(3, site.progress);
        assertEquals(7L, site.userLimit);
        assertTrue(site.requireFullBatch);
        assertTrue(site.holdOutput);
        assertEquals(2L, site.lastParallel);
        assertEquals("request", site.lastLimit);
        assertEquals(java.util.List.of(home), site.targets);
        assertEquals("red_dwarf", data.star(home).typeId());
        assertEquals(BigInteger.valueOf(97), data.star(home).reserve().remaining());
        assertEquals(new BigInteger("18446744073709551618"), site.stock.energy());
        assertEquals(java.util.Map.of(AEItemKey.of(Items.COAL), BigInteger.valueOf(19)), site.stock.inputs());
        assertEquals(java.util.Map.of(AEItemKey.of(Items.IRON_INGOT), BigInteger.valueOf(41)), site.stock.outputs());
        assertEquals(5, site.stock.sequence());
    }

    private static AutoCloseable installItemChannel() throws ReflectiveOperationException {
        // The plain JUnit JVM has no Forge registry event. Give the real AE2 reader a scoped item channel.
        var field = AEKeyTypesInternal.class.getDeclaredField("registry");
        field.setAccessible(true);
        if (field.get(null) != null) return () -> {};
        var create = RegistryManager.class.getDeclaredMethod("createRegistry", ResourceLocation.class, RegistryBuilder.class);
        create.setAccessible(true);
        var name = new ResourceLocation("gt_shanhai", "ledger_test_key_types");
        @SuppressWarnings("unchecked")
        var registry = (ForgeRegistry<AEKeyType>) create.invoke(new RegistryManager("ledger_test"), name,
                new RegistryBuilder<AEKeyType>().setName(name));
        var add = ForgeRegistry.class.getDeclaredMethod("add", int.class, ResourceLocation.class, Object.class, String.class);
        add.setAccessible(true);
        var items = AEKeyType.items();
        add.invoke(registry, 0, items.getId(), items, "ae2");
        AEKeyTypesInternal.setRegistry(() -> registry);
        return () -> field.set(null, null);
    }

    @Test
    void missingWrongTypeAndWrongElementTypeNeverEraseExistingSites() throws IOException {
        var saved = new StellarEvolutionSavedData().save(new CompoundTag());
        saved.remove("Sites");
        for (int schema = 1; schema <= 3; schema++) {
            saved.putInt("Schema", schema);
            assertRejectedWithoutWrite(saved);
        }
        saved.putString("Sites", "damaged");
        assertRejectedWithoutWrite(saved);
        var wrongElements = new ListTag();
        wrongElements.add(StringTag.valueOf("damaged"));
        saved.put("Sites", wrongElements);
        assertRejectedWithoutWrite(saved);
    }

    @Test
    void stockAndBalancesCannotBeSilentlyReplacedWithZero() throws Exception {
        var data = new StellarEvolutionSavedData();
        var position = GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO);
        data.claim(position, position, UUID.randomUUID(), 7, 0, StellarEvolutionTest.defaults());
        for (String key : new String[]{"Inputs", "Outputs", "Energy", "EnergyBudget"}) {
            var saved = data.save(new CompoundTag());
            saved.getList("Sites", Tag.TAG_COMPOUND).getCompound(0).putLong(key, 123);
            assertRejectedWithoutWrite(saved);
        }
        var saved = data.save(new CompoundTag());
        saved.getList("Owners", Tag.TAG_COMPOUND).getCompound(0).remove("Earned");
        assertRejectedWithoutWrite(saved);
    }

    @Test
    void missingOrWronglyTypedProgressCannotBeOverwrittenByAutosave() throws Exception {
        var data = new StellarEvolutionSavedData();
        var position = GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO);
        data.claim(position, position, UUID.randomUUID(), 7, 0, StellarEvolutionTest.defaults());
        var saved = data.save(new CompoundTag());
        var owner = saved.getList("Owners", Tag.TAG_COMPOUND).getCompound(0);
        owner.putInt("Stage", 2);
        owner.putLong("Revision", 4);
        var technology = owner.getCompound("Technology");
        technology.putInt("basic_parallel", 1);
        var order = new CompoundTag();
        order.putString("Id", "stellar_core_matrix");
        order.putInt("Levels", 1);
        owner.getList("Queue", Tag.TAG_COMPOUND).add(order);
        var site = saved.getList("Sites", Tag.TAG_COMPOUND).getCompound(0);
        site.putInt("Progress", 3);
        site.putLong("Sequence", 5);
        assertTrue(StellarEvolutionSavedData.loadLedger(storage(), writeLedger(saved)).available());

        assertRequiredField(saved, owner, "Technology", new ListTag());
        assertRequiredField(saved, owner, "Stage", LongTag.valueOf(2));
        assertRequiredField(saved, owner, "Revision", IntTag.valueOf(4));
        technology.putLong("basic_parallel", 1);
        assertRejectedWithoutWrite(saved);
        technology.putInt("basic_parallel", 1);
        assertRequiredField(saved, order, "Id", IntTag.valueOf(2));
        assertRequiredField(saved, order, "Levels", LongTag.valueOf(1));
        assertRequiredField(saved, site, "ControllerTier", LongTag.valueOf(1));
        assertRequiredField(saved, site, "Progress", LongTag.valueOf(3));
        assertRequiredField(saved, site, "Sequence", IntTag.valueOf(5));
        assertRequiredField(saved, site, "UserLimit", IntTag.valueOf(7));
        assertRequiredField(saved, site, "RequireFullBatch", IntTag.valueOf(1));
        assertRequiredField(saved, site, "HoldOutput", StringTag.valueOf("true"));
        assertRequiredField(saved, site, "HoldOutput", net.minecraft.nbt.ByteTag.valueOf((byte) 2));
    }

    @Test
    void reloadAcceptsSharedHomeAndOwnDiscoveryButRejectsAnotherOwnersDiscovery() throws Exception {
        var data = new StellarEvolutionSavedData();
        var position = GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO);
        var rules = StellarEvolutionTest.defaults();
        var original = data.claim(position, position, UUID.randomUUID(), 7, 0, rules);
        var replacement = data.claim(position, position, UUID.randomUUID(), 7, 0, rules);
        var originalDiscovery = data.discover(original, 0, 0, 7, rules);
        var ownDiscovery = data.discover(replacement, 0, 0, 7, rules);
        replacement.targets.add(ownDiscovery);
        var saved = data.save(new CompoundTag());
        var valid = StellarEvolutionSavedData.loadLedger(storage(), writeLedger(saved));
        assertTrue(valid.available());
        assertEquals(replacement.targets, valid.site(position, replacement.owner).targets);
        var targets = saved.getList("Sites", Tag.TAG_COMPOUND).getCompound(1).getList("Targets", Tag.TAG_COMPOUND);
        targets.getCompound(1).putUUID("Id", originalDiscovery);
        assertRejectedWithoutWrite(saved);
    }

    private void assertRequiredField(CompoundTag saved, CompoundTag entry, String key, Tag malformed) throws IOException {
        var original = entry.get(key);
        entry.remove(key);
        assertRejectedWithoutWrite(saved);
        entry.put(key, malformed);
        assertRejectedWithoutWrite(saved);
        entry.put(key, original);
    }

    private void assertRejectedWithoutWrite(CompoundTag saved) throws IOException {
        var file = writeLedger(saved);
        var contents = Files.readAllBytes(file);
        var storage = storage();
        var ledger = StellarEvolutionSavedData.loadLedger(storage, file);
        assertFalse(ledger.available(), saved::toString);
        ledger.setDirty();
        storage.save();
        assertArrayEquals(contents, Files.readAllBytes(file));
    }

    private Path writeLedger(CompoundTag saved) throws IOException {
        SharedConstants.tryDetectVersion();
        var root = new CompoundTag();
        root.putInt("DataVersion", SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        root.put("data", saved);
        Path file = directory.resolve("gt_shanhai_stellar_evolution.dat");
        NbtIo.writeCompressed(root, file.toFile());
        return file;
    }

    private DimensionDataStorage storage() {
        return new DimensionDataStorage(directory.toFile(), DataFixers.getDataFixer());
    }
}
