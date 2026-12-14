package ReinfyTeam.FakeInvUI;

import org.powernukkitx.plugin.PluginBase;

public class FakeInvUI extends PluginBase {

    private static FakeInvUI INSTANCE;

    /**
     * Only used when the plugin is enabled natively. I recommend to use InventoryUI::setup()
     * instead of natively adding this on plugins.
     */
    @Override
    public void onEnable() {
        INSTANCE = this;
        InventoryUI.setup(this);
    }

    public static FakeInvUI getInstance() {
        return INSTANCE;
    }
}
