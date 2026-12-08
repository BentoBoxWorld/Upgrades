package world.bentobox.upgrades.dataobjects.rewards;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Material;
import org.bukkit.World.Environment;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.limits.EntityGroup;
import world.bentobox.limits.Limits;
import world.bentobox.limits.listeners.BlockLimitsListener;
import world.bentobox.limits.objects.IslandBlockCount;
import world.bentobox.upgrades.UpgradesAddon;
import world.bentobox.upgrades.UpgradesManager;

/**
 * Unit tests for the concrete {@link Reward} implementations. Covers
 * construction, name/description getters, the DB-aware description
 * overloads and the no-op branches of {@code apply}.
 */
class RewardsTest {

    @Mock private UpgradesAddon addon;
    @Mock private UpgradesManager upgradesManager;
    @Mock private User user;
    @Mock private Island island;

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
        MockitoAnnotations.openMocks(this);
        when(user.getTranslation(anyString())).thenReturn("x");
        when(user.getTranslation(anyString(), any(String[].class))).thenReturn("x");
        when(user.getUniqueId()).thenReturn(UUID.randomUUID());
        when(island.getUniqueId()).thenReturn(UUID.randomUUID().toString());
        when(island.getMemberSet()).thenReturn(com.google.common.collect.ImmutableSet.of());
        when(addon.getUpgradesManager()).thenReturn(upgradesManager);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void rewardConstants_matchExpectedPlaceholders() {
        assertEquals("[level]", Reward.LEVEL_VAR);
        assertEquals("[islandLevel]", Reward.ISLAND_LEVEL_VAR);
        assertEquals("[numberPlayer]", Reward.NUMBER_PLAYER_VAR);
    }

    // ─── RangeReward ─────────────────────────────────────────────────────

    @Test
    void rangeReward_metadataAndNames() {
        RangeReward r = new RangeReward();
        assertEquals("range_reward", r.getName());
        assertEquals(Material.OAK_FENCE, r.getIcon());
        assertNotNull(r.getAdminName(user));
        assertNotNull(r.getAdminDescription(user));
        assertNotNull(r.getPublicName(user));
        assertNotNull(r.getPublicDescription(user));
    }

    @Test
    void rangeReward_publicDescriptionWithDb() {
        RangeReward r = new RangeReward();
        RangeRewardDB db = new RangeRewardDB();
        db.setRangeUpgradeEquation("5");
        assertNotNull(r.getPublicDescription(user, db));
    }

    @Test
    void rangeRewardDB_validityChecks() {
        RangeRewardDB db = new RangeRewardDB();
        assertTrue(db.isValid());
        db.setRangeUpgradeEquation("");
        assertFalse(db.isValid());
        assertEquals(RangeReward.class, db.getRewardType());
    }

    // ─── CropGrowthReward ────────────────────────────────────────────────

    @Test
    void cropGrowthReward_metadataAndNames() {
        CropGrowthReward r = new CropGrowthReward();
        assertEquals("crop_growth_reward", r.getName());
        assertEquals(Material.WHEAT, r.getIcon());
        assertNotNull(r.getAdminName(user));
        assertNotNull(r.getAdminDescription(user));
        assertNotNull(r.getPublicName(user));
        assertNotNull(r.getPublicDescription(user));
    }

    @Test
    void cropGrowthReward_publicDescriptionWithDb() {
        CropGrowthReward r = new CropGrowthReward();
        CropGrowthRewardDB db = new CropGrowthRewardDB();
        db.setGrowthBonusEquation("0.5");
        assertNotNull(r.getPublicDescription(user, db));
    }

    @Test
    void cropGrowthReward_apply_isNoOp() {
        CropGrowthReward r = new CropGrowthReward();
        assertDoesNotThrow(() -> r.apply(addon, user, island, new CropGrowthRewardDB(), 1));
    }

    @Test
    void cropGrowthRewardDB_validityChecks() {
        CropGrowthRewardDB db = new CropGrowthRewardDB();
        assertTrue(db.isValid());
        db.setGrowthBonusEquation(null);
        assertFalse(db.isValid());
        assertEquals(CropGrowthReward.class, db.getRewardType());
    }

    // ─── SpawnerReward ───────────────────────────────────────────────────

    @Test
    void spawnerReward_metadataAndNames() {
        SpawnerReward r = new SpawnerReward();
        assertEquals("spawner_reward", r.getName());
        assertEquals(Material.SPAWNER, r.getIcon());
        assertNotNull(r.getAdminName(user));
        assertNotNull(r.getAdminDescription(user));
        assertNotNull(r.getPublicName(user));
        assertNotNull(r.getPublicDescription(user));
    }

    @Test
    void spawnerReward_publicDescriptionWithDb() {
        SpawnerReward r = new SpawnerReward();
        SpawnerRewardDB db = new SpawnerRewardDB();
        db.setSpawnBonusEquation("0.25");
        assertNotNull(r.getPublicDescription(user, db));
    }

    @Test
    void spawnerReward_apply_isNoOp() {
        SpawnerReward r = new SpawnerReward();
        assertDoesNotThrow(() -> r.apply(addon, user, island, new SpawnerRewardDB(), 1));
    }

    @Test
    void spawnerRewardDB_validityChecks() {
        SpawnerRewardDB db = new SpawnerRewardDB();
        assertTrue(db.isValid());
        db.setSpawnBonusEquation("");
        assertFalse(db.isValid());
        assertEquals(SpawnerReward.class, db.getRewardType());
    }

    // ─── LimitsReward ────────────────────────────────────────────────────

    @Test
    void limitsReward_metadataAndNames() {
        LimitsReward r = new LimitsReward();
        assertEquals("limits_reward", r.getName());
        assertEquals(Material.BARRIER, r.getIcon());
        assertNotNull(r.getAdminName(user));
        assertNotNull(r.getAdminDescription(user));
        assertNotNull(r.getPublicName(user));
        assertNotNull(r.getPublicDescription(user));
    }

    @Test
    void limitsReward_publicDescriptionWithDb() {
        LimitsReward r = new LimitsReward();
        LimitsRewardDB db = new LimitsRewardDB();
        db.setTarget("STONE");
        db.setAmountEquation("10");
        assertNotNull(r.getPublicDescription(user, db));
    }

    @Test
    void limitsReward_apply_bailsOutWhenLimitsNotProvided() {
        LimitsReward r = new LimitsReward();
        when(addon.isLimitsProvided()).thenReturn(false);
        assertDoesNotThrow(() -> r.apply(addon, user, island, new LimitsRewardDB(), 1));
        verify(addon).logWarning(anyString());
    }

    @Test
    void limitsRewardDB_validityChecks() {
        LimitsRewardDB db = new LimitsRewardDB();
        assertFalse(db.isValid());
        db.setTarget("STONE");
        db.setAmountEquation("5");
        assertTrue(db.isValid());
        assertEquals(LimitsReward.class, db.getRewardType());
    }

    @Test
    void limitsReward_parsesTargetsInAnyCase() {
        assertEquals(EntityType.COW, LimitsReward.parseEntity("cow"));
        assertEquals(EntityType.COW, LimitsReward.parseEntity(" minecraft:COW "));
        assertNull(LimitsReward.parseEntity("STONE"));
        assertEquals(Material.STONE, LimitsReward.parseBlock("minecraft:stone"));
        assertNull(LimitsReward.parseBlock("COW"));
        // Items are not blocks
        assertNull(LimitsReward.parseBlock("DIAMOND"));
    }

    @Test
    void limitsReward_checkTarget_explainsTypeMismatch() {
        assertNull(LimitsReward.checkTarget(addon, "ENTITY", "cow"));
        assertNull(LimitsReward.checkTarget(addon, "BLOCK", "hopper"));
        assertTrue(LimitsReward.checkTarget(addon, "BLOCK", "COW").contains("set the type to ENTITY"));
        assertTrue(LimitsReward.checkTarget(addon, "ENTITY", "HOPPER").contains("set the type to BLOCK"));
        assertNotNull(LimitsReward.checkTarget(addon, "ENTITY", "notathing"));
        assertNotNull(LimitsReward.checkTarget(addon, "WHAT", "COW"));
    }

    /** Wires a mocked Limits addon holding a real IslandBlockCount for the island. */
    private IslandBlockCount mockLimits(Map<EntityType, Integer> configEntityLimits, List<EntityGroup> groups) {
        Limits limits = mock(Limits.class);
        BlockLimitsListener bll = mock(BlockLimitsListener.class);
        world.bentobox.limits.Settings limitSettings = mock(world.bentobox.limits.Settings.class);
        IslandBlockCount ibc = new IslandBlockCount(island.getUniqueId(), "BSkyBlock");
        when(addon.isLimitsProvided()).thenReturn(true);
        when(addon.getLimitsAddon()).thenReturn(limits);
        when(limits.getBlockLimitListener()).thenReturn(bll);
        when(limits.getSettings()).thenReturn(limitSettings);
        when(limitSettings.getLimits(any())).thenReturn(configEntityLimits);
        when(limitSettings.getGroupLimitDefinitions()).thenReturn(groups);
        when(bll.getIsland(island)).thenReturn(ibc);
        return ibc;
    }

    private LimitsRewardDB limitsDb(String type, String target, String amount) {
        LimitsRewardDB db = new LimitsRewardDB();
        db.setLimitType(type);
        db.setTarget(target);
        db.setAmountEquation(amount);
        return db;
    }

    @Test
    void limitsReward_applyEntity_raisesOffsetEverywhereAndSaves() {
        IslandBlockCount ibc = mockLimits(Map.of(EntityType.COW, 10), List.of());
        LimitsReward r = new LimitsReward();
        LimitsRewardDB db = limitsDb("ENTITY", "cow", "5");

        assertTrue(r.canApply(addon, user, island, db, 1));
        r.apply(addon, user, island, db, 1);
        r.apply(addon, user, island, db, 2);

        for (Environment env : Environment.values()) {
            assertEquals(10, ibc.getEntityLimitOffset(env, EntityType.COW));
        }
        verify(addon.getLimitsAddon().getBlockLimitListener(), times(2)).setIsland(island.getUniqueId(), ibc);
        verify(addon, never()).logWarning(anyString());
    }

    @Test
    void limitsReward_applyEntity_warnsWhenLimitsHasNoBaseLimit() {
        IslandBlockCount ibc = mockLimits(Map.of(), List.of());
        LimitsReward r = new LimitsReward();
        r.apply(addon, user, island, limitsDb("ENTITY", "COW", "5"), 1);

        assertEquals(5, ibc.getEntityLimitOffset(Environment.NORMAL, EntityType.COW));
        verify(addon).logWarning(contains("no limit for COW"));
    }

    @Test
    void limitsReward_applyBlock_raisesOffsetAndSaves() {
        IslandBlockCount ibc = mockLimits(Map.of(), List.of());
        LimitsReward r = new LimitsReward();
        r.apply(addon, user, island, limitsDb("BLOCK", "hopper", "3"), 1);

        assertEquals(3, ibc.getBlockLimitOffset(Environment.NORMAL, Material.HOPPER.getKey()));
        verify(addon.getLimitsAddon().getBlockLimitListener()).setIsland(island.getUniqueId(), ibc);
    }

    @Test
    void limitsReward_applyEntityGroup_usesLimitsSpelling() {
        EntityGroup group = new EntityGroup("Animals", Set.of(EntityType.COW, EntityType.PIG), 10, Material.COW_SPAWN_EGG);
        IslandBlockCount ibc = mockLimits(Map.of(), List.of(group));
        LimitsReward r = new LimitsReward();
        LimitsRewardDB db = limitsDb("ENTITY_GROUP", "animals", "4");

        assertTrue(r.canApply(addon, user, island, db, 1));
        r.apply(addon, user, island, db, 1);

        assertEquals(4, ibc.getEntityGroupLimitOffset(Environment.NORMAL, "Animals"));
    }

    @Test
    void limitsReward_entityTargetWithBlockType_cannotApplyAndChangesNothing() {
        IslandBlockCount ibc = mockLimits(Map.of(EntityType.COW, 10), List.of());
        LimitsReward r = new LimitsReward();
        LimitsRewardDB db = limitsDb("BLOCK", "COW", "5");

        assertFalse(r.canApply(addon, user, island, db, 1));
        r.apply(addon, user, island, db, 1);

        assertEquals(0, ibc.getEntityLimitOffset(Environment.NORMAL, EntityType.COW));
        verify(addon.getLimitsAddon().getBlockLimitListener(), never()).setIsland(anyString(), any());
    }

    @Test
    void limitsReward_unknownGroup_cannotApply() {
        mockLimits(Map.of(), List.of());
        assertFalse(new LimitsReward().canApply(addon, user, island, limitsDb("ENTITY_GROUP", "nope", "1"), 1));
    }

    @Test
    void limitsReward_badFormula_cannotApply() {
        mockLimits(Map.of(EntityType.COW, 10), List.of());
        assertFalse(new LimitsReward().canApply(addon, user, island, limitsDb("ENTITY", "COW", "5 +* ("), 1));
    }

    // ─── CommandReward ───────────────────────────────────────────────────

    @Test
    void commandReward_metadataAndNames() {
        CommandReward r = new CommandReward();
        assertEquals("command_reward", r.getName());
        assertEquals(Material.COMMAND_BLOCK, r.getIcon());
        assertNotNull(r.getAdminName(user));
        assertNotNull(r.getAdminDescription(user));
        assertNotNull(r.getPublicName(user));
        assertNotNull(r.getPublicDescription(user));
    }

    @Test
    void commandRewardDB_validityChecks() {
        CommandRewardDB db = new CommandRewardDB();
        assertFalse(db.isValid());
        db.setCommands(List.of("say hi"));
        assertTrue(db.isValid());
        db.setConsole(false);
        assertFalse(db.isConsole());
        assertEquals(CommandReward.class, db.getRewardType());
    }
}
