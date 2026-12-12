package ReinfyTeam.FakeInvUI;

import org.powernukkitx.plugin.PluginBase;

import java.lang.ref.WeakReference;

public class FakeInvUI extends PluginBase {

    private static volatile WeakReference<FakeInvUI> INSTANCE = new WeakReference<>(null);

    /**
     * Only used when the plugin is enabled natively. I recommend to use InventoryUI::setup()
     * instead of natively adding this on plugins.
     */
    @Override
    public void onEnable() {
        setInstance(this);
        InventoryUI.setup(this);
    }

    private static void setInstance(FakeInvUI instance) {
        INSTANCE = new WeakReference<>(instance);
    }

    public static FakeInvUI getInstance() {
        return INSTANCE.get();
    }
}
