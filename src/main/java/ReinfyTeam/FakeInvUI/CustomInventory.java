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
import java.util.Map;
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

        String name = who.getName();
        InventoryEntity entity = this.entities.get(name);
        if (entity != null && (entity.isClosed() || !entity.isFor(who))) {
            this.entities.remove(name);
            if (!entity.isClosed()) {
                entity.close();
            }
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
            this.closeEntity(name);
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

    @Override
    public void onClose(Player who) {
        int windowId = who.getWindowId(this);
        if (windowId != -1) {
            ContainerClosePacket closePacket = new ContainerClosePacket();
            closePacket.setContainerID((byte) windowId);
            closePacket.setServerInitiatedClose(who.getClosingWindowId() != windowId);
            closePacket.setContainerType(this.getType());
            who.sendPacket(closePacket);
        }

        String name = who.getName();
<<<<<<< HEAD
        InventoryEntity entity = this.entities.remove(name);
        if (entity != null) {
            // The inventory entity is linked to the player to make Bedrock render
            // the level-entity container. Remove that client-side riding link
            // before despawning the entity; otherwise a stale link can prevent a
            // later InventoryUI instance from opening correctly.
            if (who.isOnline()) {
                SetActorLinkPacket unlinkPacket = new SetActorLinkPacket();
                unlinkPacket.setLink(new ActorLink(
                        who.uniqueIdLong(),
                        entity.uniqueIdLong(),
                        ActorLinkType.NONE,
                        true,
                        true,
                        0.0f
                ));
                who.sendPacket(unlinkPacket);
            }

            if (!entity.isClosed()) {
                entity.close();
            }
        }
=======
        this.closeEntity(name);
>>>>>>> 02f54f60c0c4a40b6ef6faed2d94849d7093a369

        super.onClose(who);

        if (this.onClose != null) {
            this.onClose.accept(who);
        }
        this.handleClose(who);
    }

    private void closeEntity(String playerName) {
        InventoryEntity entity = this.entities.remove(playerName);
        if (entity != null && !entity.isClosed()) {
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
    @SuppressWarnings("unused") // Subclasses use this callback parameter when overriding the hook.
    protected void handleOpen(Player player) {
    }

    /**
     * Called when a player closes this inventory.
     */
    @SuppressWarnings("unused") // Subclasses use this callback parameter when overriding the hook.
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
    @SuppressWarnings("unused") // Subclasses use this callback parameter when overriding the hook.
    public void tick(int tick) {
    }
}
