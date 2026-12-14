package ReinfyTeam.FakeInvUI;

import org.powernukkitx.plugin.PluginBase;

public class FakeInvUI extends PluginBase {

    /**
     * Only used when the plugin is enabled natively. I recommend to use InventoryUI::setup()
     * instead of natively adding this on plugins.
     */
    @Override
    public void onEnable() {
        InventoryUI.setup(this);
    }

    /**
     * Returns the native FakeInvUI plugin instance, when this module was enabled as a plugin.
     * InventoryUI owns the plugin reference, so this class does not need a second static copy.
     *
     * @return the FakeInvUI plugin instance, or {@code null} when not enabled natively
     */
    public static FakeInvUI getInstance() {
        return InventoryUI.getInstance() instanceof FakeInvUI plugin ? plugin : null;
    }
}
