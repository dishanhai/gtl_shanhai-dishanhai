package com.dishanhai.gt_shanhai.common.machine.starlifter;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.AEKeyTypesInternal;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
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
    void accumulatedResearchBeyondTheInputLimitSurvivesRestart() throws IOException {
        String input = "9".repeat(4096);
        var research = new StellarResearchLedger();
        var scaled = StellarEvolutionSavedData.parseAmount(input).multiply(StellarResearchLedger.SCALE);
        research.credit(scaled);
        research.credit(scaled);

        var account = UUID.randomUUID();
        var accountTag = new CompoundTag();
        accountTag.putUUID("Id", account);
        accountTag.putString("Earned", research.earned().toString());
        accountTag.putString("Spent", BigInteger.ZERO.toString());
        accountTag.putString("Remainder", research.remainder().toString());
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
    void schemaTwoInventoryAndAccountSurviveMigrationAutosaveAndRestart() throws Exception {
        // Persisted schema 2 fields from 0d964394. Later queue reserve, project and experiment fields are absent.
        var saved = net.minecraft.nbt.TagParser.parseTag("""
                {Schema:2,Stars:[{Id:[I;0,0,0,1],Owner:[I;0,0,0,2],TypeId:"red_dwarf",Seed:7L,
                 Artificial:0b,Original:["25","25","25","25"],Remaining:["22","25","25","25"]}],
                 Owners:[{Id:[I;0,0,0,2],Stage:0,Revision:4L,Earned:"150",Spent:"11",Remainder:"0",
                 Technology:{},Queue:[]}],Legacy:[],Sites:[{Position:{dimension:"minecraft:overworld",pos:[I;4,64,7]},
                 Owner:[I;0,0,0,2],Home:[I;0,0,0,1],ControllerTier:1,Progress:3,UserLimit:7L,
                 RequireFullBatch:0b,HoldOutput:0b,Priority:"balanced",HarvestRecipe:"gt_shanhai:stellar_deconstruction/stellar_harvest",
                 LastParallel:2L,LastLimit:"request",Sequence:5L,Energy:"18446744073709551618",
                 Inputs:[{Key:{"#c":"ae2:i",id:"minecraft:coal"},Amount:"19"}],
                 Outputs:[{Key:{"#c":"ae2:i",id:"minecraft:iron_ingot"},Amount:"41"}],Targets:[{Id:[I;0,0,0,1]}]}]}
                """);
        var file = writeLedger(saved);
        try (var ignored = installItemChannel()) {
            var storage = storage();
            var migrated = StellarEvolutionSavedData.loadLedger(storage, file);
            assertSchemaTwoBalances(migrated);
            storage.save();
            assertEquals(3, NbtIo.readCompressed(file.toFile()).getCompound("data").getInt("Schema"));
            assertSchemaTwoBalances(StellarEvolutionSavedData.loadLedger(storage(), file));
        }
    }

    private static void assertSchemaTwoBalances(StellarEvolutionSavedData data) {
        var owner = new UUID(0, 2);
        var home = new UUID(0, 1);
        var position = GlobalPos.of(Level.OVERWORLD, new BlockPos(4, 64, 7));
        assertTrue(data.available());
        assertEquals(BigInteger.valueOf(139), data.progress(owner).ledger().available());
        var site = data.site(position, owner);
        assertEquals(java.util.List.of(home), site.targets);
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

    private void assertRejectedWithoutWrite(CompoundTag saved) throws IOException {
        var file = writeLedger(saved);
        var contents = Files.readAllBytes(file);
        var storage = storage();
        var ledger = StellarEvolutionSavedData.loadLedger(storage, file);
        assertFalse(ledger.available());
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
