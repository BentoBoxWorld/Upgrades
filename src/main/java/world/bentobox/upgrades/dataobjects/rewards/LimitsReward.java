package world.bentobox.upgrades.dataobjects.rewards;

import org.bukkit.Material;
import org.bukkit.World.Environment;
import org.bukkit.entity.EntityType;
import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.Nullable;
import world.bentobox.bentobox.api.addons.GameModeAddon;
import world.bentobox.bentobox.api.panels.PanelItem;
import world.bentobox.bentobox.api.panels.builders.PanelItemBuilder;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.limits.EntityGroup;
import world.bentobox.limits.Limits;
import world.bentobox.limits.listeners.BlockLimitsListener;
import world.bentobox.limits.objects.IslandBlockCount;
import world.bentobox.upgrades.UpgradesAddon;
import world.bentobox.upgrades.config.Settings;
import world.bentobox.upgrades.dataobjects.FormulaVariables;
import world.bentobox.upgrades.dataobjects.UpgradeTier;
import world.bentobox.upgrades.ui.utils.AbPanel;

import java.security.InvalidParameterException;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class LimitsReward extends Reward {

    private static final String TYPE_BLOCK = "BLOCK";
    private static final String TYPE_ENTITY = "ENTITY";
    private static final String TYPE_ENTITY_GROUP = "ENTITY_GROUP";

    public LimitsReward() {
        super("limits_reward", Material.BARRIER);
    }

    @Override
    public String getAdminName(User user) {
        return user.getTranslation("upgrades.rewards.limits.name");
    }

    @Override
    public String getAdminDescription(User user) {
        return user.getTranslation("upgrades.rewards.limits.admindescription");
    }

    @Override
    public String getPublicName(User user) {
        return user.getTranslation("upgrades.rewards.limits.name");
    }

    @Override
    public String getPublicDescription(User user) {
        return user.getTranslation("upgrades.rewards.limits.description",
                "[type]", "?", "[target]", "?", "[amount]", "?");
    }

    @Override
    public String getPublicDescription(User user, RewardDB rewardDB) {
        LimitsRewardDB db = (LimitsRewardDB) rewardDB;
        return user.getTranslation("upgrades.rewards.limits.description",
                "[type]", db.getLimitType(),
                "[target]", db.getTarget(),
                "[amount]", db.getAmountEquation());
    }

    /**
     * Turns a target name into a block, accepting "stone", "STONE" or "minecraft:stone".
     * @return the block, or null if the name is not a block
     */
    @Nullable
    static Material parseBlock(String target) {
        Material mat = target == null ? null : Material.matchMaterial(target.trim());
        return mat != null && mat.isBlock() ? mat : null;
    }

    /**
     * Turns a target name into an entity type, accepting "cow", "COW" or "minecraft:cow".
     * @return the entity type, or null if the name is not an entity type
     */
    @Nullable
    static EntityType parseEntity(String target) {
        if (target == null) return null;
        String name = target.trim();
        if (name.toLowerCase(Locale.ENGLISH).startsWith("minecraft:")) {
            name = name.substring("minecraft:".length());
        }
        try {
            return EntityType.valueOf(name.toUpperCase(Locale.ENGLISH));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Finds the Limits entity group with this name, ignoring case.
     * @return the group's name as Limits spells it, or null if Limits has no such group
     */
    @Nullable
    static String findEntityGroup(UpgradesAddon addon, String target) {
        if (target == null || !addon.isLimitsProvided()) return null;
        return addon.getLimitsAddon().getSettings().getGroupLimitDefinitions().stream()
                .map(EntityGroup::getName)
                .filter(name -> name.equalsIgnoreCase(target.trim()))
                .findFirst().orElse(null);
    }

    /**
     * Checks that the target names something of the limit type.
     * @return null if it does, or what is wrong with it
     */
    @Nullable
    static String checkTarget(UpgradesAddon addon, String limitType, String target) {
        switch (limitType == null ? "" : limitType.toUpperCase(Locale.ENGLISH)) {
            case TYPE_BLOCK -> {
                if (parseBlock(target) != null) return null;
                return parseEntity(target) != null
                        ? "'" + target + "' is an entity, but the limit type is BLOCK: set the type to ENTITY"
                        : "'" + target + "' is not a block";
            }
            case TYPE_ENTITY -> {
                if (parseEntity(target) != null) return null;
                return parseBlock(target) != null
                        ? "'" + target + "' is a block, but the limit type is ENTITY: set the type to BLOCK"
                        : "'" + target + "' is not an entity type";
            }
            case TYPE_ENTITY_GROUP -> {
                return findEntityGroup(addon, target) != null ? null
                        : "'" + target + "' is not an entity group in the Limits config";
            }
            default -> {
                return "unknown limit type '" + limitType + "'";
            }
        }
    }

    @Override
    public boolean canApply(UpgradesAddon addon, User user, Island island, RewardDB rewardDB, int currentLevel) {
        if (!addon.isLimitsProvided()) {
            addon.logWarning("LimitsReward: Limits addon not available, so this upgrade cannot be bought");
            return false;
        }
        LimitsRewardDB db = (LimitsRewardDB) rewardDB;
        String problem = checkTarget(addon, db.getLimitType(), db.getTarget());
        if (problem != null) {
            addon.logWarning("LimitsReward: " + problem + ", so this upgrade cannot be bought");
            return false;
        }
        try {
            Settings.evaluate(db.getAmountEquation(), FormulaVariables.of(addon, island, currentLevel));
        } catch (RuntimeException e) {
            addon.logWarning("LimitsReward: amount '" + db.getAmountEquation() + "' cannot be calculated: "
                    + e.getMessage());
            return false;
        }
        return true;
    }

    @Override
    public void apply(UpgradesAddon addon, User user, Island island, RewardDB rewardDB, int currentLevel) {
        if (!canApply(addon, user, island, rewardDB, currentLevel)) {
            return;
        }

        LimitsRewardDB db = (LimitsRewardDB) rewardDB;
        Map<String, Double> variables = FormulaVariables.of(addon, island, currentLevel);
        int amount = (int) Settings.evaluate(db.getAmountEquation(), variables);

        Limits limits = addon.getLimitsAddon();
        BlockLimitsListener bLListener = limits.getBlockLimitListener();
        IslandBlockCount isb = bLListener.getIsland(island);

        // Upgrades are island-wide, so raise the offset in every environment
        switch (db.getLimitType().toUpperCase(Locale.ENGLISH)) {
            case TYPE_BLOCK -> {
                Material mat = parseBlock(db.getTarget());
                for (Environment env : Environment.values()) {
                    isb.setBlockLimitsOffset(env, mat.getKey(),
                            isb.getBlockLimitOffset(env, mat.getKey()) + amount);
                }
            }
            case TYPE_ENTITY -> {
                EntityType et = parseEntity(db.getTarget());
                for (Environment env : Environment.values()) {
                    isb.setEntityLimitsOffset(env, et, isb.getEntityLimitOffset(env, et) + amount);
                }
                warnIfNotLimited(addon, isb, et);
            }
            case TYPE_ENTITY_GROUP -> {
                String group = findEntityGroup(addon, db.getTarget());
                for (Environment env : Environment.values()) {
                    isb.setEntityGroupLimitsOffset(env, group,
                            isb.getEntityGroupLimitOffset(env, group) + amount);
                }
            }
            default -> {
                // canApply has rejected every other type
            }
        }
        // Store the change: Limits only saves records it is told about
        bLListener.setIsland(island.getUniqueId(), isb);
    }

    /**
     * Limits only adds an offset to a limit that exists. With no limit set for the entity
     * in the Limits config or by permission, the entity stays unlimited and the offset does nothing.
     */
    private void warnIfNotLimited(UpgradesAddon addon, IslandBlockCount isb, EntityType et) {
        Limits limits = addon.getLimitsAddon();
        for (Environment env : Environment.values()) {
            if (limits.getSettings().getLimits(env).containsKey(et) || isb.getEntityLimit(env, et) >= 0) {
                return;
            }
        }
        addon.logWarning("LimitsReward: Limits has no limit for " + et + ", so raising it has no effect."
                + " Set a base limit for " + et + " in the Limits config.yml (entitylimits) for the upgrade to work.");
    }

    @Override
    public AbPanel getAdminPanel(UpgradesAddon addon, GameModeAddon gamemode, User user, AbPanel parent,
                                 UpgradeTier tier, @Nullable RewardDB saved) {
        LimitsRewardDB dbObject;

        if (saved == null) {
            dbObject = new LimitsRewardDB();
            List<RewardDB> rewards = tier.getRewards();
            rewards.add(dbObject);
            tier.setRewards(rewards);
        } else if (saved instanceof LimitsRewardDB limitsRewardDB) {
            dbObject = limitsRewardDB;
        } else {
            throw new InvalidParameterException("DB object in LimitsReward which is not a LimitsRewardDB");
        }

        return new LimitsRewardPanel(addon, gamemode, user, parent, tier, dbObject);
    }

    private final class LimitsRewardPanel extends AbPanel {

        private static final String VALID = "valid";
        private static final String INVALID = "invalid";
        private static final String TYPE = "type";
        private static final String TARGET = "target";
        private static final String AMOUNT = "amount";

        private final UpgradeTier tier;
        private final LimitsRewardDB saved;

        public LimitsRewardPanel(UpgradesAddon addon, GameModeAddon gamemode, User user,
                                 AbPanel parent, @NonNull UpgradeTier tier,
                                 @NonNull LimitsRewardDB saved) {
            super(addon, gamemode, user, user.getTranslation("upgrades.rewards.limits.paneltitle"), parent);
            this.tier = tier;
            this.saved = saved;
            this.createInterface();
        }

        private void createInterface() {
            this.fillBorder(Material.BLACK_STAINED_GLASS_PANE);

            if (this.saved.isValid()) {
                this.setItems(VALID, new PanelItemBuilder().name(this.getUser()
                                .getTranslation("upgrades.ui.buttons.validconf"))
                        .icon(Material.GREEN_CONCRETE).build(), 10);
            } else {
                this.setItems(INVALID, new PanelItemBuilder().name(this.getUser()
                                .getTranslation("upgrades.ui.buttons.invalidconf"))
                        .icon(Material.RED_CONCRETE).build(), 10);
            }

            this.setItems(TYPE, new PanelItemBuilder()
                    .name(this.saved.getLimitType())
                    .icon(Material.COMPARATOR)
                    .clickHandler(this.onCycleType())
                    .build(), 20);

            this.setItems(TARGET, new PanelItemBuilder()
                    .name(this.saved.getTarget().isEmpty() ? "Not set" : this.saved.getTarget())
                    .icon(Material.PAPER)
                    .clickHandler(this.onSetTarget())
                    .build(), 22);

            this.setItems(AMOUNT, new PanelItemBuilder()
                    .name(this.saved.getAmountEquation())
                    .icon(Material.PAPER)
                    .clickHandler(this.onSetAmount())
                    .build(), 24);
        }

        private PanelItem.ClickHandler onCycleType() {
            return (panel, client, click, slot) -> {
                switch (this.saved.getLimitType()) {
                    case TYPE_BLOCK -> this.saved.setLimitType(TYPE_ENTITY);
                    case TYPE_ENTITY -> this.saved.setLimitType(TYPE_ENTITY_GROUP);
                    default -> this.saved.setLimitType(TYPE_BLOCK);
                }
                this.getAddon().getUpgradeDataManager().saveUpgradeTier(this.tier);
                this.createInterface();
                this.getBuild().build();
                return true;
            };
        }

        private PanelItem.ClickHandler onSetTarget() {
            return (panel, client, click, slot) -> {
                this.getAddon().getChatInput().askOneInput(
                        rule -> {
                            // A cancelled prompt gives null: keep what was there
                            if (rule != null) {
                                this.saved.setTarget(rule);
                                this.getAddon().getUpgradeDataManager().saveUpgradeTier(this.tier);
                            }
                            this.createInterface();
                            this.getBuild().build();
                        },
                        input -> checkTarget(this.getAddon(), this.saved.getLimitType(), input) == null,
                        "Enter target (" + this.saved.getLimitType() + "). Current: " + this.saved.getTarget(),
                        "Not a valid " + this.saved.getLimitType() + " target. Check the limit type first.",
                        client, false);
                return true;
            };
        }

        private PanelItem.ClickHandler onSetAmount() {
            return (panel, client, click, slot) -> {
                this.getAddon().getChatInput().askOneInput(
                        rule -> {
                            // A cancelled prompt gives null: keep what was there
                            if (rule != null) {
                                this.saved.setAmountEquation(rule);
                                this.getAddon().getUpgradeDataManager().saveUpgradeTier(this.tier);
                            }
                            this.createInterface();
                            this.getBuild().build();
                        },
                        input -> true,
                        "Enter amount formula. Current: " + this.saved.getAmountEquation(),
                        "", client, false);
                return true;
            };
        }
    }
}
