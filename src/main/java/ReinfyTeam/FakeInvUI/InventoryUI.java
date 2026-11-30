package ReinfyTeam.FakeInvUI;

import org.powernukkitx.Server;
import org.powernukkitx.plugin.Plugin;
import org.powernukkitx.registry.Registries;
import org.powernukkitx.registry.RegisterException;
import org.powernukkitx.scheduler.Task;

/**
 * Inventory UI class helper.
 */
public class InventoryUI {

    private static boolean setup = false;
    private static Plugin instance;
    public static final String VERSION = "1.1.0";

    public static void setup(Plugin plugin) {
        if (setup) {
            return;
        }

        instance = plugin;
        Server server = plugin.getServer();

        server.getPluginManager().registerEvents(new EventListener(), plugin);
        server.getScheduler().scheduleRepeatingTask((Task) new InventoryTickTask(plugin), 1);

        if (Registries.ENTITY.getEntityClass(InventoryEntity.IDENTIFIER) == null) {
            try {
                Registries.ENTITY.registerCustomEntity(plugin, InventoryEntity.class);
                Registries.ENTITY.rebuildTag();
            } catch (RegisterException e) {
                throw new RuntimeException("Failed to register InventoryEntity", e);
            }
        }

        setup = true;
    }

    public static Plugin getInstance() {
        return instance;
    }
}
