package ReinfyTeam.FakeInvUI;

import org.cloudburstmc.protocol.bedrock.data.actor.ActorDataTypes;
import org.cloudburstmc.protocol.bedrock.data.actor.ActorFlags;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerType;
import org.powernukkitx.Player;
import org.powernukkitx.entity.Entity;
import org.powernukkitx.entity.custom.CustomEntity;
import org.powernukkitx.entity.custom.CustomEntityDefinition;
import org.powernukkitx.event.entity.EntityDamageEvent;
import org.powernukkitx.level.format.IChunk;
import org.powernukkitx.nbt.tag.CompoundTag;
import java.lang.ref.WeakReference;

/**
 * Virtual container entity used by {@link CustomInventory} to render the
 * InventoryUI resource pack container interface without placing world blocks.
 */
public class InventoryEntity extends Entity implements CustomEntity {

    public static final String IDENTIFIER = "inventoryui:inventoryui";

    public static final CustomEntityDefinition DEF = CustomEntityDefinition.simpleBuilder(IDENTIFIER)
            .eid("minecraft:")
            .hasSpawnEgg(false)
            .isSummonable(true)
            .collisionBox(0.0f, 0.0f)
            .pushable(false, false)
            .physics(false, false, false)
            .isPersistent(false)
            .build();

    private int slot;
    private WeakReference<Player> targetPlayer;

    public InventoryEntity(IChunk chunk, CompoundTag nbt) {
        super(chunk, nbt);
        super.setImmobile(true);
    }

    /**
     * Creates an {@link InventoryEntity} at the given player's location.
     *
     * @param player the target player
     * @param slot   the container slot capacity
     * @return the created entity instance
     */
    public static InventoryEntity create(Player player, int slot) {
        IChunk chunk = player.getChunk();
        CompoundTag nbt = Entity.getDefaultNBT(player.getLocation())
                .putInt("ContainerSize", slot);
        Entity created = Entity.createEntity(IDENTIFIER, chunk, nbt);
        InventoryEntity entity = created instanceof InventoryEntity invEntity
                ? invEntity
                : new InventoryEntity(chunk, nbt);
        entity.targetPlayer = new WeakReference<>(player);
        return entity;
    }

    @Override
    public String getIdentifier() {
        return IDENTIFIER;
    }

    @Override
    protected void initEntity() {
        super.initEntity();
        this.setCanBeSavedWithChunk(false);
        this.setHealthMax(1);
        this.setHealthCurrent(1);
        this.setDataProperty(ActorDataTypes.NAMETAG_ALWAYS_SHOW, (byte) 0, false);
        this.setDataFlag(ActorFlags.CAN_SHOW_NAME, false);
        this.setDataFlag(ActorFlags.FIRE_IMMUNE, true);
        this.setDataFlag(ActorFlags.NO_AI, true);
        this.setDataFlag(ActorFlags.SILENT, true);
        this.setDataFlag(ActorFlags.HAS_GRAVITY, false);
        this.setDataFlag(ActorFlags.HAS_COLLISION, false);
        this.setDataFlag(ActorFlags.CAN_CLIMB, false);

        CompoundTag tag = this.getNbt();
        this.slot = (tag != null && tag.containsInt("ContainerSize")) ? tag.getInt("ContainerSize") : 9;

        this.actorDataMap.put(ActorDataTypes.CONTAINER_TYPE, (byte) ContainerType.CONTAINER.getId());
        this.actorDataMap.put(ActorDataTypes.CONTAINER_SIZE, this.slot);
        this.actorDataMap.put(ActorDataTypes.CONTAINER_STRENGTH_MODIFIER, 0);
    }

    @Override
    public void spawnTo(Player player) {
        if (this.targetPlayer != null && this.targetPlayer.get() != player) {
            return;
        }
        super.spawnTo(player);
    }

    boolean isFor(Player player) {
        return this.targetPlayer == null || this.targetPlayer.get() == player;
    }

    /**
     * Prevents the shallow clone inherited from {@code Location} from duplicating
     * PowerNukkitX entity identifiers and lifecycle state.
     *
     * @throws UnsupportedOperationException because server-managed entities cannot be cloned safely
     */
    @Override
    public InventoryEntity clone() {
        throw new UnsupportedOperationException("InventoryEntity instances cannot be cloned");
    }

    @Override
    public float getWidth() {
        return 0.0f;
    }

    @Override
    public float getHeight() {
        return 0.0f;
    }

    @Override
    public float getLength() {
        return 0.0f;
    }

    @Override
    protected float getDefaultGravity() {
        return 0.0f;
    }

    @Override
    protected float getDrag() {
        return 0.0f;
    }

    @Override
    public boolean canCollide() {
        return false;
    }

    @Override
    public boolean hasCollision() {
        return false;
    }

    @Override
    public boolean hasGravity() {
        return false;
    }

    @Override
    public boolean canBePushedByEntities() {
        return false;
    }

    @Override
    public boolean canBePushedByPiston() {
        return false;
    }

    @Override
    public boolean canBeMovedByCurrents() {
        return false;
    }

    @Override
    public boolean canBeSavedWithChunk() {
        return false;
    }

    @Override
    public void setOnFire(int seconds) {
        // No-op: virtual UI entity cannot burn.
    }

    @Override
    public boolean attack(EntityDamageEvent source) {
        return false;
    }

    @Override
    public boolean onUpdate(int currentTick) {
        return false;
    }

    public int getSlot() {
        return this.slot;
    }

    public void setSlot(int slot) {
        this.slot = slot;
        this.setDataProperty(ActorDataTypes.CONTAINER_SIZE, slot);
    }
}
