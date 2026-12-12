package ReinfyTeam.FakeInvUI;

import org.powernukkitx.Server;
import org.powernukkitx.plugin.Plugin;
import org.powernukkitx.registry.Registries;
import org.powernukkitx.registry.RegisterException;
import org.powernukkitx.scheduler.Task;

import java.lang.ref.WeakReference;
import java.util.Objects;

/**
 * Inventory UI class helper.
 */
public class InventoryUI {

    private static final Object SETUP_LOCK = new Object();
    private static boolean setup = false;
    private static volatile WeakReference<Plugin> instance = new WeakReference<>(null);
    public static final String VERSION = "1.1.0";

    public static void setup(Plugin plugin) {
        synchronized (SETUP_LOCK) {
            if (setup) {
                return;
            }

            Objects.requireNonNull(plugin, "plugin");
            instance = new WeakReference<>(plugin);
            Server server = plugin.getServer();

            if (Registries.ENTITY.getEntityClass(InventoryEntity.IDENTIFIER) == null) {
                try {
                    Registries.ENTITY.registerCustomEntity(plugin, InventoryEntity.class);
                    Registries.ENTITY.rebuildTag();
                } catch (RegisterException e) {
                    throw new RuntimeException("Failed to register InventoryEntity", e);
                }
            }

            server.getPluginManager().registerEvents(new EventListener(), plugin);
            server.getScheduler().scheduleRepeatingTask((Task) new InventoryTickTask(plugin), 1);

            setup = true;
        }
    }

    public static Plugin getInstance() {
        return instance.get();
    }
}
