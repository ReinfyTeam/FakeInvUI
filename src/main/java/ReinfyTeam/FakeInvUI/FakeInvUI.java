package ReinfyTeam.FakeInvUI;

import org.powernukkitx.plugin.PluginBase;
import org.powernukkitx.plugin.PluginLoadOrder;
import org.powernukkitx.plugin.annotation.PluginMeta;

@PluginMeta(
        name = "FakeInvUI",
        version = "1.0.0",
        authors = {
                "ReinfyTeam"
        },
        api = {
                "3.0.0"
        },
        description = "Fake Inventory Ui by tedo0627 ported to PowerNukkitX.",
        website = "https://github.com/ReinfyTeam/FakeInvUI",
        order = PluginLoadOrder.POSTWORLD
)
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
