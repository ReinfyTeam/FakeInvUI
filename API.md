# API Usage

This provides comprehensive documentation for the FakeInvUI API, including class references, methods, and usage examples.

---

## Table of Contents

- [InventoryUI](#inventoryui)
- [CustomInventory](#custominventory)
- [CustomInventory.ClickHandler](#custominventoryclickhandler)
- [InventoryEntity](#inventoryentity)
- [Exceptions](#exceptions)

---

## `InventoryUI`

`ReinfyTeam.FakeInvUI.InventoryUI`

Bootstrap helper for initializing FakeInvUI systems.

### Fields

| Field | Type | Value | Description |
| :--- | :--- | :--- | :--- |
| `VERSION` | `public static final String` | `"1.1.0"` | Upstream InventoryUI protocol/port version identifier. |

### Methods

#### `setup(Plugin plugin)`

```java
public static void setup(Plugin plugin)
```

Initializes FakeInvUI using the provided `Plugin` instance. Safe to call multiple times; subsequent calls after the first initialization return immediately.

Actions performed on first call:
1. Registers `EventListener` with the server's `PluginManager`.
2. Schedules `InventoryTickTask` as a repeating task with period `1` tick.
3. Registers `InventoryEntity` (`"inventoryui:inventoryui"`) with `Registries.ENTITY` if not already registered, and rebuilds the entity identifiers NBT tag (`Registries.ENTITY.rebuildTag()`).

- **Throws:** `RuntimeException` wrapping `RegisterException` if custom entity registration fails.

#### `getInstance()`

```java
public static Plugin getInstance()
```

Returns the `Plugin` passed to `setup(Plugin)`, or `null` if `setup` has not been called yet.

---

### Methods

#### `onEnable()`

```java
@Override
public void onEnable()
```

Sets the singleton instance and invokes `InventoryUI.setup(this)`.

#### `getInstance()`

```java
public static FakeInvUI getInstance()
```

Returns the enabled `FakeInvUI` plugin instance.

---

## `CustomInventory`

`ReinfyTeam.FakeInvUI.CustomInventory extends org.powernukkitx.inventory.BaseInventory`

Virtual container inventory backed by an `InventoryEntity`. All slots `0` through `size - 1` are mapped to `ContainerEnumName.LEVEL_ENTITY_CONTAINER`.

### Constructors

| Signature | Description |
| :--- | :--- |
| `public CustomInventory(int size)` | Creates an inventory with title `"inventory"` and automatic vertical row length. |
| `public CustomInventory(int size, String title)` | Creates an inventory with the given title and automatic vertical row length. |
| `public CustomInventory(int size, String title, Integer verticalLength)` | Creates an inventory with the given title and explicit vertical length (`0`–`6`, or `null` for auto). |
| `public CustomInventory(int size, String title, Integer verticalLength, Consumer<Player> onOpen, Consumer<Player> onClose, ClickHandler onClick)` | Full constructor accepting optional lifecycle and click callbacks. |

#### Parameters

- **`size`** — Number of inventory slots. Must be greater than `0`; otherwise throws `IllegalInventorySizeException`.
- **`title`** — Window title rendered by `InventoryUIResourcePack`. Defaults to `"inventory"` if `null`.
- **`verticalLength`** — Visible vertical row count between `0` and `6` inclusive. If `null` or outside `[0, 6]`, it is automatically computed as `Math.min(6, (size / 9) + (size % 9 == 0 ? 0 : 1))`. Scrolling is automatically enabled (`isScroll() == true`) whenever `verticalLength * 9 < size`.
- **`onOpen`** — Optional `Consumer<Player>` invoked when a player opens this inventory.
- **`onClose`** — Optional `Consumer<Player>` invoked when a player closes this inventory.
- **`onClick`** — Optional `CustomInventory.ClickHandler` invoked on slot interactions.

### Opening & Closing for a Player

Use PowerNukkitX's standard window methods on `org.powernukkitx.Player`:

```java
// Open the CustomInventory
int windowId = player.addWindow(inventory);

// Close the CustomInventory programmatically
player.removeWindow(inventory);
```

### Public & Protected Methods

| Method | Return Type | Description |
| :--- | :--- | :--- |
| `getTitle()` | `String` | Returns the raw inventory title. |
| `getVerticalLength()` | `int` | Returns the configured or computed row count (`0`–`6`). |
| `isScroll()` | `boolean` | Returns `true` if `getVerticalLength() * 9 < getSize()`. |
| `setOnOpen(Consumer<Player> onOpen)` | `void` | Sets or replaces the open callback. |
| `setOnClose(Consumer<Player> onClose)` | `void` | Sets or replaces the close callback. |
| `setOnClick(ClickHandler onClick)` | `void` | Sets or replaces the click callback. |
| `onOpen(Player who)` | `void` | Spawns and links `InventoryEntity`, sends `ContainerOpenPacket` and inventory contents, then calls `handleOpen(who)` and `onOpen`. |
| `onClose(Player who)` | `void` | Sends `ContainerClosePacket`, despawns/closes the player's `InventoryEntity`, removes viewer, then calls `onClose` and `handleClose(who)`. |
| `onTick(int tick)` | `void` | Final deduplicated tick dispatcher; ensures `tick(int)` runs at most once per tick value. |
| `handleOpen(Player player)` | `protected void` | Overridable hook called when a player opens this inventory. |
| `handleClose(Player player)` | `protected void` | Overridable hook called when a player closes this inventory. |
| `click(Player player, int slot, Item sourceItem, Item targetItem)` | `public boolean` | Overridable hook called when a slot is interacted with. Defaults to invoking `onClick` if set, otherwise returns `false`. Return `true` to cancel the interaction. |
| `tick(int tick)` | `public void` | Overridable hook called every server tick while at least one player has this inventory open. |

---

## `CustomInventory.ClickHandler`

`ReinfyTeam.FakeInvUI.CustomInventory.ClickHandler`

```java
@FunctionalInterface
public interface ClickHandler {
    boolean handle(Player player, int slot, Item sourceItem, Item targetItem);
}
```

- **`player`** — The `org.powernukkitx.Player` performing the interaction.
- **`slot`** — The slot index (`0` to `size - 1`) within the `CustomInventory`.
- **`sourceItem`** — The item currently in the `CustomInventory` slot before the interaction (`Item.AIR` if empty).
- **`targetItem`** — The expected item in the `CustomInventory` slot after the interaction (`Item.AIR` if emptied).
- **Returns:** `true` to cancel the `ItemStackRequestActionEvent` and keep the slot unchanged; `false` to allow normal inventory transfer.

---

## `InventoryEntity`

`ReinfyTeam.FakeInvUI.InventoryEntity extends org.powernukkitx.entity.Entity implements CustomEntity`

Virtual container host entity registered under identifier `"inventoryui:inventoryui"`.

### Constants

| Constant | Type | Description |
| :--- | :--- | :--- |
| `IDENTIFIER` | `public static final String` | `"inventoryui:inventoryui"` |
| `DEF` | `public static final CustomEntityDefinition` | Custom entity definition (`eid = "minecraft:"`, `hasSpawnEgg = false`, `isSummonable = true`, zero collision box, non-pushable, no physics/gravity, non-persistent). |

### Methods

| Method | Return Type | Description |
| :--- | :--- | :--- |
| `InventoryEntity(IChunk chunk, CompoundTag nbt)` | Constructor | Required PowerNukkitX `CustomEntity` constructor. |
| `create(Player player, int slot)` | `public static InventoryEntity` | Creates an `InventoryEntity` at `player`'s location with `"ContainerSize"` NBT set to `slot`, scoped privately to `player`. |
| `getIdentifier()` | `String` | Returns `"inventoryui:inventoryui"`. |
| `spawnTo(Player player)` | `void` | Spawns the entity only to the owning `targetPlayer` (ignores other players). |
| `getSlot()` | `int` | Returns the configured container slot capacity. |
| `setSlot(int slot)` | `void` | Updates the slot capacity and sends `ActorDataTypes.CONTAINER_SIZE` metadata. |

---

## Exceptions

### `IllegalInventorySizeException`

`ReinfyTeam.FakeInvUI.exception.IllegalInventorySizeException extends RuntimeException`

Thrown by `CustomInventory` constructors when `size <= 0`.

Constructors:
- `IllegalInventorySizeException()`
- `IllegalInventorySizeException(String message)`