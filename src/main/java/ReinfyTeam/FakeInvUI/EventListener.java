package ReinfyTeam.FakeInvUI;

import org.cloudburstmc.protocol.bedrock.data.inventory.FullContainerName;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.ItemStackRequestSlotInfo;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.DropAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.ItemStackRequestAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.SwapAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.TransferItemStackRequestAction;
import org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket;
import org.powernukkitx.Player;
import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.EventPriority;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.inventory.ItemStackRequestActionEvent;
import org.powernukkitx.event.server.PacketHandleEvent;
import org.powernukkitx.inventory.Inventory;
import org.powernukkitx.inventory.request.NetworkMapping;
import org.powernukkitx.item.Item;

import java.util.Optional;

/**
 * Intercepts inventory interactions and tags client-originated close requests
 * so CustomInventory does not send a second ContainerClosePacket response.
 */
public class EventListener implements Listener {

    @EventHandler(priority = EventPriority.LOWEST)
    public void onContainerClose(PacketHandleEvent event) {
        if (!(event.getPacket() instanceof ContainerClosePacket packet)) {
            return;
        }

        Player player = event.getPlayer();
        if (player == null) {
            return;
        }

        int windowId = packet.getContainerID();

        // A packet marked server-initiated is an acknowledgement/echo for a close
        // that originated on the server. PNX beta currently treats it as a fresh
        // client close and sends a second response with serverInitiatedClose=false.
        // Cancel it before ContainerCloseHandler can emit that invalid response.
        if (packet.isServerInitiatedClose()) {
            CustomInventory.consumeServerInitiatedCloseAck(player, windowId);
            event.setCancelled(true);
            return;
        }

        // Some Bedrock clients send a delayed close for the old window after the
        // server already replaced it. Suppress that stale packet by its recently
        // server-closed window ID, even if its server-initiated flag is false.
        if (CustomInventory.consumeServerInitiatedCloseAck(player, windowId)) {
            event.setCancelled(true);
            return;
        }

        // A genuine user close is only tagged when the ID still maps to this
        // CustomInventory. Looking up by packet ID is safer than assuming it is
        // always the current top window.
        Inventory inventory = player.getWindowById(windowId);
        if (inventory instanceof CustomInventory customInventory) {
            customInventory.markClientInitiatedClose(player, windowId);
        }
    }

    @EventHandler
    public void onItemStackRequestAction(ItemStackRequestActionEvent event) {
        Player player = event.getPlayer();
        Optional<Inventory> topWindow = player.getTopWindow();
        if (topWindow.isEmpty() || !(topWindow.get() instanceof CustomInventory)) {
            return;
        }

        ItemStackRequestAction action = event.getAction();
        if (action instanceof TransferItemStackRequestAction transfer) {
            handleTransfer(event, player, transfer);
        } else if (action instanceof SwapAction swap) {
            handleSwap(event, player, swap);
        } else if (action instanceof DropAction drop) {
            handleDrop(event, player, drop);
        }
    }

    private void handleTransfer(ItemStackRequestActionEvent event, Player player, TransferItemStackRequestAction transfer) {
        ItemStackRequestSlotInfo sourceInfo = transfer.getSource();
        ItemStackRequestSlotInfo destInfo = transfer.getDestination();

        Inventory sourceInv = resolveInventory(player, sourceInfo);
        Inventory destInv = resolveInventory(player, destInfo);
        if (sourceInv == null || destInv == null) {
            return;
        }

        int sourceSlot = sourceInv.fromNetworkSlot(sourceInfo.getSlot());
        int destSlot = destInv.fromNetworkSlot(destInfo.getSlot());
        Item sourceCurrent = nonNullItem(sourceInv.getItem(sourceSlot));
        Item destCurrent = nonNullItem(destInv.getItem(destSlot));
        int amount = transfer.getAmount();

        if (sourceInv instanceof CustomInventory customInv) {
            Item afterTake = subtractAmount(sourceCurrent, amount);
            if (customInv.click(player, sourceSlot, sourceCurrent, afterTake)) {
                event.setCancelled(true);
                return;
            }
        }

        if (destInv instanceof CustomInventory customInv) {
            Item afterPlace = addAmount(destCurrent, sourceCurrent, amount);
            if (customInv.click(player, destSlot, destCurrent, afterPlace)) {
                event.setCancelled(true);
            }
        }
    }

    private void handleSwap(ItemStackRequestActionEvent event, Player player, SwapAction swap) {
        ItemStackRequestSlotInfo sourceInfo = swap.getSource();
        ItemStackRequestSlotInfo destInfo = swap.getDestination();

        Inventory sourceInv = resolveInventory(player, sourceInfo);
        Inventory destInv = resolveInventory(player, destInfo);
        if (sourceInv == null || destInv == null) {
            return;
        }

        int sourceSlot = sourceInv.fromNetworkSlot(sourceInfo.getSlot());
        int destSlot = destInv.fromNetworkSlot(destInfo.getSlot());
        Item sourceCurrent = nonNullItem(sourceInv.getItem(sourceSlot));
        Item destCurrent = nonNullItem(destInv.getItem(destSlot));

        if (sourceInv instanceof CustomInventory customInv) {
            if (customInv.click(player, sourceSlot, sourceCurrent, destCurrent)) {
                event.setCancelled(true);
                return;
            }
        }

        if (destInv instanceof CustomInventory customInv) {
            if (customInv.click(player, destSlot, destCurrent, sourceCurrent)) {
                event.setCancelled(true);
            }
        }
    }

    private void handleDrop(ItemStackRequestActionEvent event, Player player, DropAction drop) {
        ItemStackRequestSlotInfo sourceInfo = drop.getSource();
        Inventory sourceInv = resolveInventory(player, sourceInfo);
        if (!(sourceInv instanceof CustomInventory customInv)) {
            return;
        }

        int sourceSlot = sourceInv.fromNetworkSlot(sourceInfo.getSlot());
        Item sourceCurrent = nonNullItem(sourceInv.getItem(sourceSlot));
        Item afterDrop = subtractAmount(sourceCurrent, drop.getAmount());

        if (customInv.click(player, sourceSlot, sourceCurrent, afterDrop)) {
            event.setCancelled(true);
        }
    }

    private static Inventory resolveInventory(Player player, ItemStackRequestSlotInfo slotInfo) {
        if (slotInfo == null) {
            return null;
        }
        FullContainerName fullName = slotInfo.getFullContainerName();
        if (fullName == null) {
            return null;
        }
        try {
            return NetworkMapping.getInventory(player, fullName.getContainerName(), fullName.getDynamicID());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Item nonNullItem(Item item) {
        return item != null ? item : Item.AIR;
    }

    private static Item subtractAmount(Item current, int amount) {
        if (current.isNull() || amount >= current.getCount()) {
            return Item.AIR;
        }
        return current.clone().setCount(current.getCount() - amount);
    }

    private static Item addAmount(Item destCurrent, Item sourceCurrent, int amount) {
        if (sourceCurrent.isNull()) {
            return destCurrent;
        }
        if (destCurrent.isNull()) {
            return sourceCurrent.clone().setCount(amount);
        }
        return destCurrent.clone().setCount(destCurrent.getCount() + amount);
    }
}
