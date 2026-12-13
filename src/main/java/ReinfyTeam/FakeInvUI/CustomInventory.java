package ReinfyTeam.FakeInvUI;

import ReinfyTeam.FakeInvUI.exception.IllegalInventorySizeException;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.data.ActorLinkType;
import org.cloudburstmc.protocol.bedrock.data.actor.ActorLink;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerEnumName;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerType;
import org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket;
import org.cloudburstmc.protocol.bedrock.packet.ContainerOpenPacket;
import org.cloudburstmc.protocol.bedrock.packet.SetActorLinkPacket;
import org.powernukkitx.Player;
import org.powernukkitx.inventory.BaseInventory;
import org.powernukkitx.item.Item;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/**
 * Custom virtual inventory UI backed by an {@link InventoryEntity}, supporting
 * arbitrary slot counts, configurable vertical length (1-6 rows), scrolling,
 * and open/close/click/tick callbacks.
 */
public class CustomInventory extends BaseInventory {

    @FunctionalInterface
    public interface ClickHandler {
        /**
         * Called when a slot in this inventory is interacted with.
         *
         * @param player     the player performing the interaction
         * @param slot       the interacted slot index
         * @param sourceItem the item in the slot before the interaction
         * @param targetItem the item expected in the slot after the interaction
         * @return {@code true} to cancel the interaction
         */
        boolean handle(Player player, int slot, Item sourceItem, Item targetItem);
    }

    private int tick = -1;

    private final String title;
    private final int length;
    private final boolean scroll;
    private Consumer<Player> onOpen;
    private Consumer<Player> onClose;
    private ClickHandler onClick;
    private final Map<String, InventoryEntity> entities = new HashMap<>();

    /**
     * Container-close packets received from the client are answered by PNX's
     * ContainerCloseHandler after it removes the inventory. Remember those
     * packet IDs so onClose() does not send a second, contradictory close packet.
     * Weak keys avoid retaining disconnected Player instances.
     */
    private final Map<Player, Integer> clientInitiatedCloses = new WeakHashMap<>();

    /**
     * Recently server-closed window IDs. PNX's ContainerCloseHandler currently
     * responds to every inbound ContainerClosePacket, including a delayed close
     * for a window which the server has already closed. That response has
     * serverInitiatedClose=false and is rejected by Bedrock clients which are
     * waiting for the server-initiated close for the old window.
     *
     * Weak player keys prevent disconnected sessions from being retained. Entries
     * expire quickly and are bounded per player because window IDs are recycled.
     */
    private static final long SERVER_CLOSE_ACK_TTL_NANOS = 5_000_000_000L;
    private static final int MAX_PENDING_SERVER_CLOSE_ACKS = 16;
    private static final Object SERVER_CLOSE_ACK_LOCK = new Object();
    private static final Map<Player, Map<Integer, Long>> pendingServerCloseAcks = new WeakHashMap<>();

    public CustomInventory(int size) {
        this(size, "inventory", null, null, null, null);
    }

    public CustomInventory(int size, String title) {
        this(size, title, null, null, null, null);
    }

    public CustomInventory(int size, String title, Integer verticalLength) {
        this(size, title, verticalLength, null, null, null);
    }

    public CustomInventory(
            int size,
            String title,
            Integer verticalLength,
            Consumer<Player> onOpen,
            Consumer<Player> onClose,
            ClickHandler onClick
    ) {
        super(null, ContainerType.CONTAINER, validateSize(size));

        this.title = title != null ? title : "inventory";
        this.onOpen = onOpen;
        this.onClose = onClose;
        this.onClick = onClick;

        if (verticalLength != null && 0 <= verticalLength && verticalLength <= 6) {
            this.length = verticalLength;
        } else {
            int computedLength = (size / 9) + (size % 9 == 0 ? 0 : 1);
            if (computedLength > 6) {
                computedLength = 6;
            }
            this.length = computedLength;
        }

        this.scroll = this.length * 9 < size;
    }

    private static int validateSize(int size) {
        if (size <= 0) {
            throw new IllegalInventorySizeException("The size of the inventory must be greater than 0");
        }
        return size;
    }

    @Override
    public void init() {
        Map<Integer, ContainerEnumName> map = super.slotTypeMap();
        for (int i = 0; i < this.getSize(); i++) {
            map.put(i, ContainerEnumName.LEVEL_ENTITY_CONTAINER);
        }
    }

    @Override
    public boolean open(Player who) {
        // BaseInventory.open() registers the viewer after the open event. Reject an
        // invalid player state here so Player.addWindow() can remove the window
        // instead of leaving a registered, invisible top window behind.
        return who != null && who.isOnline() && who.getChunk() != null && super.open(who);
    }

    @Override
    public void onOpen(Player who) {
        super.onOpen(who);
        this.clientInitiatedCloses.remove(who);

        String name = who.getName();
        InventoryEntity entity = this.entities.get(name);
        if (entity != null && (entity.isClosed() || !entity.isFor(who))) {
            closeEntity(who, name);
            entity = null;
        }

        int windowId = who.getWindowId(this);
        if (windowId == -1) {
            return;
        }

        if (entity == null) {
            entity = InventoryEntity.create(who, this.getSize());
            int scrollFlag = this.scroll ? 1 : 0;
            entity.setNameTag("§" + this.length + "§" + scrollFlag + "§r§r§r§r§r§r§r§r§r" + this.title);
            this.entities.put(name, entity);
        }

        entity.spawnTo(who);

        SetActorLinkPacket linkPacket = new SetActorLinkPacket();
        linkPacket.setLink(new ActorLink(
                who.uniqueIdLong(),
                entity.uniqueIdLong(),
                ActorLinkType.RIDING,
                true,
                true,
                0.0f
        ));
        who.sendPacket(linkPacket);

        if (!who.isOnline()) {
            closeEntity(who, name);
            return;
        }

        ContainerOpenPacket openPacket = new ContainerOpenPacket();
        openPacket.setContainerID((byte) windowId);
        openPacket.setContainerType(ContainerType.CONTAINER);
        openPacket.setPosition(Vector3i.from(entity.getFloorX(), entity.getFloorY(), entity.getFloorZ()));
        openPacket.setTargetActorID(entity.uniqueIdLong());
        who.sendPacket(openPacket);

        this.sendContents(who);

        this.handleOpen(who);
        if (this.onOpen != null) {
            this.onOpen.accept(who);
        }
    }

    /**
     * Called by FakeInvUI's PacketHandleEvent listener before PNX handles an
     * inbound client ContainerClosePacket. PNX will send the one response packet
     * itself after Player.removeWindow() completes.
     */
    public void markClientInitiatedClose(Player player, int windowId) {
        if (player != null && windowId >= 0 && player.getWindowId(this) == windowId) {
            this.clientInitiatedCloses.put(player, windowId);
        }
    }

    /** Remember a server-initiated close before its packet is sent. */
    private static void rememberServerInitiatedClose(Player player, int windowId) {
        synchronized (SERVER_CLOSE_ACK_LOCK) {
            long now = System.nanoTime();
            Map<Integer, Long> pending = pendingServerCloseAcks.computeIfAbsent(player, ignored -> new HashMap<>());
            pending.entrySet().removeIf(entry -> now - entry.getValue() >= SERVER_CLOSE_ACK_TTL_NANOS);

            if (pending.size() >= MAX_PENDING_SERVER_CLOSE_ACKS) {
                Integer oldestId = null;
                long oldestTime = Long.MAX_VALUE;
                for (Map.Entry<Integer, Long> entry : pending.entrySet()) {
                    if (entry.getValue() < oldestTime) {
                        oldestTime = entry.getValue();
                        oldestId = entry.getKey();
                    }
                }
                if (oldestId != null) {
                    pending.remove(oldestId);
                }
            }
            pending.put(windowId, now);
        }
    }

    /**
     * Consumes a delayed client close for a window already closed by the server.
     * Such a packet must not reach PNX's unconditional close-response handler.
     */
    public static boolean consumeServerInitiatedCloseAck(Player player, int windowId) {
        synchronized (SERVER_CLOSE_ACK_LOCK) {
            Map<Integer, Long> pending = pendingServerCloseAcks.get(player);
            if (pending == null) {
                return false;
            }

            Long closedAt = pending.remove(windowId);
            long now = System.nanoTime();
            pending.entrySet().removeIf(entry -> now - entry.getValue() >= SERVER_CLOSE_ACK_TTL_NANOS);
            if (pending.isEmpty()) {
                pendingServerCloseAcks.remove(player);
            }
            return closedAt != null && now - closedAt < SERVER_CLOSE_ACK_TTL_NANOS;
        }
    }

    @Override
    public void onClose(Player who) {
        int windowId = who.getWindowId(this);
        Integer clientCloseId = this.clientInitiatedCloses.remove(who);
        boolean clientInitiated = clientCloseId != null && clientCloseId == windowId;

        // For a client-initiated close, PNX's ContainerCloseHandler sends the
        // response packet after Player.removeWindow(). Sending another packet
        // here causes duplicate/contradictory ContainerClosePacket warnings.
        // For server-initiated closes, FakeInvUI must send the close packet.
        if (windowId != -1 && !clientInitiated && who.isOnline()) {
            rememberServerInitiatedClose(who, windowId);
            ContainerClosePacket closePacket = new ContainerClosePacket();
            closePacket.setContainerID((byte) windowId);
            closePacket.setServerInitiatedClose(true);
            closePacket.setContainerType(this.getType());
            who.sendPacket(closePacket);
        }

        closeEntity(who, who.getName());
        super.onClose(who);

        if (this.onClose != null) {
            this.onClose.accept(who);
        }
        this.handleClose(who);
    }

    private void closeEntity(Player player, String playerName) {
        InventoryEntity entity = this.entities.remove(playerName);
        if (entity == null) {
            return;
        }

        // The entity is linked to the player to render the level-entity container.
        // Remove that client-side riding link before despawning it, or a later
        // CustomInventory instance can inherit a stale link.
        if (player != null && player.isOnline() && entity.isFor(player) && !entity.isClosed()) {
            SetActorLinkPacket unlinkPacket = new SetActorLinkPacket();
            unlinkPacket.setLink(new ActorLink(
                    player.uniqueIdLong(),
                    entity.uniqueIdLong(),
                    ActorLinkType.NONE,
                    true,
                    true,
                    0.0f
            ));
            player.sendPacket(unlinkPacket);
        }

        if (!entity.isClosed()) {
            entity.close();
        }
    }

    public final void onTick(int tick) {
        if (this.tick == tick) {
            return;
        }
        this.tick = tick;
        this.tick(tick);
    }

    public String getTitle() {
        return this.title;
    }

    public int getVerticalLength() {
        return this.length;
    }

    public boolean isScroll() {
        return this.scroll;
    }

    public void setOnOpen(Consumer<Player> onOpen) {
        this.onOpen = onOpen;
    }

    public void setOnClose(Consumer<Player> onClose) {
        this.onClose = onClose;
    }

    public void setOnClick(ClickHandler onClick) {
        this.onClick = onClick;
    }

    /**
     * Called when a player opens this inventory.
     */
    @SuppressWarnings("unused")
    protected void handleOpen(Player player) {
    }

    /**
     * Called when a player closes this inventory.
     */
    @SuppressWarnings("unused")
    protected void handleClose(Player player) {
    }

    /**
     * Called when a slot in the inventory is operated.
     *
     * @return {@code true} if the operation is canceled
     */
    public boolean click(Player player, int slot, Item sourceItem, Item targetItem) {
        return this.onClick != null && this.onClick.handle(player, slot, sourceItem, targetItem);
    }

    /**
     * Called every tick when at least one player has this inventory open.
     */
    @SuppressWarnings("unused")
    public void tick(int tick) {
    }
}
