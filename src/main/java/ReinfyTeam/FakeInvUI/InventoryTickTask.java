package ReinfyTeam.FakeInvUI;

import org.powernukkitx.Player;
import org.powernukkitx.Server;
import org.powernukkitx.inventory.Inventory;
import org.powernukkitx.plugin.Plugin;
import org.powernukkitx.scheduler.PluginTask;

import java.util.Optional;

/**
 * Repeating server task that ticks any {@link CustomInventory} currently open
 * as a player's top window.
 */
public class InventoryTickTask extends PluginTask<Plugin> {

    private int tick = 0;

    public InventoryTickTask(Plugin owner) {
        super(owner);
    }

    @Override
    public void onRun(int currentTick) {
        Server server = this.getOwner().getServer();
        for (Player player : server.getOnlinePlayers().values()) {
            Optional<Inventory> topWindow = player.getTopWindow();
            if (topWindow.isPresent() && topWindow.get() instanceof CustomInventory customInventory) {
                customInventory.onTick(this.tick);
            }
        }
        this.tick++;
    }
}
