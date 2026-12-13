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

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onContainerClose(PacketHandleEvent event) {
        if (!(event.getPacket() instanceof ContainerClosePacket packet)) {
            return;
        }

        Player player = event.getPlayer();
        if (player == null) {
            return;
        }

        Optional<Inventory> topWindow = player.getTopWindow();
        if (topWindow.isEmpty() || !(topWindow.get() instanceof CustomInventory customInventory)) {
            return;
        }

        int windowId = player.getWindowId(customInventory);
        if (windowId >= 0 && windowId == packet.getContainerID()) {
            customInventory.markClientInitiatedClose(player, windowId);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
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

        // Moving between two virtual inventories is a menu operation, not a backed
        // withdrawal. In particular, do not call setOnTake before rejecting a move
        // within /invsee, or the target would lose an item even though the request
        // is cancelled at the destination.
        if (sourceInv instanceof CustomInventory sourceCustom
                && destInv instanceof CustomInventory destCustom) {
            Item afterTake = subtractAmount(sourceCurrent, amount);
            Item afterPlace = addAmount(destCurrent, sourceCurrent, amount);
            if (sourceCustom.click(player, sourceSlot, sourceCurrent, afterTake)
                    || destCustom.click(player, destSlot, destCurrent, afterPlace)) {
                event.setCancelled(true);
            }
            return;
        }

        if (sourceInv instanceof CustomInventory customInv) {
            Item afterTake = subtractAmount(sourceCurrent, amount);
            if (customInv.take(player, sourceSlot, sourceCurrent, afterTake)) {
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
            if (destInv instanceof CustomInventory || !destCurrent.isNull()) {
                if (customInv.click(player, sourceSlot, sourceCurrent, destCurrent)) {
                    event.setCancelled(true);
                }
                return;
            }
            // A swap into an empty player slot is a valid take-only operation. A
            // swap into an occupied slot is rejected because it would insert the
            // viewer's item into the target's inventory.
            if (customInv.take(player, sourceSlot, sourceCurrent, Item.AIR)) {
                event.setCancelled(true);
            }
            return;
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

        // Dropping from a backed inventory view must not delete an item from the
        // target and spawn it into the world. Drops use the ordinary menu click
        // callback, which the /invsee view rejects.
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
