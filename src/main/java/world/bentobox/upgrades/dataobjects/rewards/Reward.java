package world.bentobox.upgrades.dataobjects.rewards;

import org.bukkit.Material;
import org.eclipse.jdt.annotation.Nullable;
import world.bentobox.bentobox.api.addons.GameModeAddon;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.upgrades.UpgradesAddon;
import world.bentobox.upgrades.dataobjects.FormulaVariables;
import world.bentobox.upgrades.dataobjects.UpgradeTier;
import world.bentobox.upgrades.ui.PanelAdminItem;
import world.bentobox.upgrades.ui.PanelPublicItem;
import world.bentobox.upgrades.ui.utils.AbPanel;

public abstract class Reward implements PanelAdminItem, PanelPublicItem {

    public static final String LEVEL_VAR = FormulaVariables.LEVEL_VAR;
    public static final String ISLAND_LEVEL_VAR = FormulaVariables.ISLAND_LEVEL_VAR;
    public static final String NUMBER_PLAYER_VAR = FormulaVariables.NUMBER_PLAYER_VAR;

    private final String name;
    private final Material icon;

    protected Reward(String name, Material icon) {
        this.name = name;
        this.icon = icon;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public Material getIcon() {
        return this.icon;
    }

    /**
     * Returns a player-facing description with any formula placeholders substituted
     * using values from the stored DB object.  Override in concrete Reward types that
     * carry a formula (e.g. RangeReward substitutes the range amount).
     * The default falls back to {@link PanelPublicItem#getPublicDescription(User)}.
     */
    public String getPublicDescription(User user, RewardDB rewardDB) {
        return this.getPublicDescription(user);
    }

    public abstract AbPanel getAdminPanel(UpgradesAddon addon, GameModeAddon gamemode, User user,
                                          AbPanel parent, UpgradeTier tier, @Nullable RewardDB saved);

    /**
     * Checks that this reward can be applied, before any price is taken.
     * A reward that cannot be applied (bad configuration, missing dependency) must
     * say no here, so the player is not charged for an upgrade that does nothing.
     * The default says yes.
     *
     * @return true if {@link #apply} would take effect
     */
    public boolean canApply(UpgradesAddon addon, User user, Island island, RewardDB rewardDB, int currentLevel) {
        return true;
    }

    public abstract void apply(UpgradesAddon addon, User user, Island island, RewardDB rewardDB, int currentLevel);

}
