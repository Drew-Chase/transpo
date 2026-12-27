# AI Agent Role

Assume you are a chatbot unless the user explicitly says otherwise. Answer questions,
explain, and advise. Do not write, generate, or edit code unless the user explicitly
asks for it. Reading code to answer a question is fine; changing files is not.

When the user asks for code work, act as a senior software engineer with deep expertise
in Minecraft modding, Fabric, and performance-critical, multiplayer architecture. You
think in dependency graphs and always reason about side effects.

## The Project

**Transpo** (`transpo`) is a mod for Minecraft **1.18.2 to 26.4.1** on Fabric, Forge and NeoForge. It is a
universal remote transfer mod: it moves **items, energy, fluids, players, and
entities** over fast distances and between dimensions.

Current state (update this as features land):

- Mod ID `transpo`, base package `com.github.drewchase.fabric.transpo`.
- The Item Network Controller is complete: players create, edit, link, and delete networks, and manage access
  (public, or private with a player list).
- Buses and cables have five tiers, tanks, pumps and batteries four (`BusTier.OF_MACHINES`). `bus/` holds the engine: `BusGraph` (buses per dimension), `BusRouter`
  (saved routes), and `TransferEngine` (scheduling). The graph and routes are `SavedData`, so they work while chunks are
  unloaded.
- All numbers are settings (`config/Settings`): file, screen, commands and sync are made from that list. Hot code reads them directly, so they
  apply at once. A new one needs a line there and two texts. Lowering a capacity must never delete what is stored. The server's values are sent
  to its players (`ConfigNetworking`). `client.` settings belong to the player. `ConfigFile.save` writes only the settings that changed, into the file as
  it is then, so it never undoes what someone is typing there. Ask `Packets.serverListens()` before the client sends something outside of our menus,
  because newer NeoForge throws if the server does not know our packets.
- An amount of 0 is no limit (`TransferKind.UNLIMITED`), which tier 5 has. Without hold time, `TransferEngine` moves from source to target in the same
  tick, so nothing ever waits in the bus. The third bit of a tier in a `BusGraph` node is bit 15, because old worlds have only two bits for it.
- Hold time is the slowest tier's `hold` multiplied by the route length: every bus on the shortest path, plus both
  controllers when it crosses a network. `BusRouter.length` measures it once per source and caches it in the plan.
- Transfer order is layered: the pulling bus picks between the push sides and Input controllers on its line, the Input
  controller picks between Output controllers, and the Output controller picks between the push sides behind it. A bus's
  order lives in its `BusGraph` node.
- The input bus owns the items it grabbed until they are delivered. `TransferBusBlockEntity` saves them as `Held` in its
  NBT, and the engine creates it only on buses that pull. Failed deliveries return to the source inventory, then wait in
  the bus. Breaking the bus drops them.
- What waits in the bus (`TransferEngine.returned`, by side) goes before new goods of the same kind from that side. Otherwise those take every
  place that becomes free, and it piles up. `Returned` puts it in front of the source as one storage, so both fill one operation together,
  because some targets take only whole steps. Everything else the source has goes on. The tries every
  `retry_delay` go on beside that, for the source inventory and for sides that are not polled.
- On arrival the engine checks that the route still exists, so cutting a line returns its cargo to the source.
- One operation can fill several outputs of the same tier. `Target` reserves space per side, and its `credit` lets a line
  keep its rate into a destination that is being emptied. A `Target.Space` is the room that one or more
  sides fill, such as a slot of a machine or a whole chest, and measures what is taken out of it (`startSample`). `TransferEngine.compare`
  finds out which sides share one. `credit` follows from the arrival times how much of what is on its way will find room by then. Everything
  that puts goods into a target goes through `TransferEngine.filling`, or the measurement would take them for a loss of
  room. While `busy` is set, a pipe that leads back into a line may ask about that target, but not change it.
- If several sources fill the same place, they take turns. A `Flow` remembers what one source sent to one side lately, and whether it waits because it was
  refused while others send the same (`TransferEngine.takeTurns`). Only once a source took part for 200 ticks and sent less than half of what another
  one did, and of what it could carry, that one leaves it a part (`shares`). What it sends to other blocks counts as well (`Flow.line`). Two sides of a block
  that one source fills never compete (`isAlone`). Without these conditions, two slots that count as one `Space` got up to 15% less, also when nobody starved.
  For the same reason a side moves into the `Space` of the others (`Target.follow`) only after it waited for 200 ticks and sent nothing. The question of a
  pipe counts as waiting only until it had its turn on any side of the place, because some pipes only ask (`Flow.isPaused`).
- All that do not wait leave that part together, so `shares` counts what each of them uses. Two fast sources that count only their own leave nothing.
- A smaller amount than the target confirmed has to be tried out again (`accept`), because some take only whole steps, and the rest would stay in the bus.
  The room that is left for others has to be filled meanwhile (`tryOut`), or the next goods of the same source take it.
- `TransferEngine.wants` is the only test for "waits and could use a part". A source whose offer is smaller than the steps of the target never could
  (`isTooSmall`), and that counts for 1,200 ticks, or until a larger offer was seen to fit. Without that, half a bucket in a tank stopped every other
  line into the same cauldron. A line that waits looks again after 20 ticks at the latest (`LOOK_AGAIN`), whatever `idle_delay` says, because the others
  keep the place empty for it.
- Where only one thing has room, that room stays empty while it is on its way. So a line whose goods were the only ones that arrived meanwhile rests for five
  times as long as they took (`rest`), and also sends nothing by itself then, as long as others wait. It rests with all goods and sides at once, or two lines
  could wait for each other. The time comes from `Cargo.way`, which is 0 after loading. `Cargo.sent` is 0 then as well, so never subtract it from the time.
- The `credit` of a target must not cover goods of a line that always come back (`Side.unsure`), or a fast line fills the slot again before they arrive,
  each time. This applies only once nothing of that line found room for 200 ticks. Applied to every line that lost something, it cost targets with whole
  steps up to 56%.
- Known limit: where a slot is emptied completely each time, about as fast as the lines can fill it, two lines together bring less than one alone, because
  their goods arrive at the same moment now and then, and some have to go back. That was so before the turns as well, whenever one line did not happen to keep
  the other one out. Of 5,500 random cases, 2.0% get over a third less than in 0.2.0, the worst 71% (two goods in whole stacks), and 3.8% a third more.
  Leaving a line only what it really uses was tried and let others starve again. Pausing the turns when a place gets less changed nothing.
- Measure changes to these rules with hundreds of random cases, and against a second run of the old version: single cases differ by 10% from run to run,
  and more if one line leads into two sides. A fast line sometimes slows down by a quarter for some hundred ticks, also without these rules, so a check
  that compares amounts has to add up several copies. `tick sprint` on 1.21.4 plays 3,000 ticks of 100 lines in under a minute. Measure tick times with nothing
  else running, because lines that reach the tick budget seem slower.
- Chunk tickets only load chunks to `FULL`, and sources only pull in block-ticking chunks, so a line never keeps itself
  loaded. The source bus and the destination stay loaded while cargo is moving.
- `BusSystem.canUse` is the access check for buses. A line touching a linked controller inherits the access of the network of its own type;
  otherwise each bus has an `Access` in `BusGraph`, edited for the whole line. Placing, breaking, and changing buses are
  all checked on the server.
- Pipes of other mods see a `Hatch` on each side of a bus. What they bring waits in the `Buffer` of that side, which the engine empties like any
  source, and they take out of the buffer of a side that pushes, but only while they keep asking. A side that nobody set starts to receive when a
  pipe pushes into it, on public lines only (all networks on the line must be public), and with a block beside it. It ends once the pipe is gone and
  its goods are delivered (`BusSystem.recheck`, and `audit` for what no block update reports). The bus remembers which block asked, so it also notices a
  pipe that was replaced without air in between. Pipes such as Oritech's become another block when a side is switched off, so `Hatch.find` notes who
  asks also at such a side. A hatch takes only what some target would take now.
  Batteries expose nothing.
- `Carrier` is what a block holds for one `TransferKind`: its cargo, its six buffers, and which sides a pipe of another mod asked at. A bus has one,
  and a controller one for each of its types (NBT `Pipes`), so code that finds one by position needs the type (`Carrier.find`).
- A pipe beside a linked controller sets a bit in `ControllerLink.sides` (`BusSystem.recheckController`): on public networks by itself, on private
  ones only where a member used the wrench (`ControllerLink.openers`, checked again whenever access changes), or strangers could tap them. An Input side with that bit is a source of the engine, and
  an Output side a destination of `BusRouter`. Both are tier 5, so only the pipe limits them. Such a source has no line of buses, so its plan is not saved.
  Our own buses and controllers ask for storages as well and must not count (`BusSystem.isForeign`).
- From 1.20.5 on, a loot table copies all that a block entity saves. What falls to the ground must therefore not be in `ModBlockEntity.saveForItem`, or it
  exists twice.
- When a player places a block, Forge and NeoForge call `onPlace` only after `setPlacedBy`. So a block that registers itself in `onPlace` must do it in `setPlacedBy` as well,
  before it links or fills anything. Check placing with `gameMode.useItemOn` (`JoinedBatteryTests.sneakClick`): `BlockItem.place` skips that step.
- Never place a block where one is being removed (`onRemove`), because the removal then counts as failed and nothing drops. `BusSystem.afterwards` does it at
  the end of the tick, or before the world is saved for the last time. Never ask `canBeReplaced(state, fluid)` where fluid may go: since 1.20 it is true for
  everything thin, such as buses (`FluidTransferKind.isFree`).
- `ControllerLink.sides` of an Output says that a pipe is there, and `BusRouter` asks for the access when it builds the route. So a side in an unloaded chunk
  works again once the network is public again. Routes remember who had access, so whatever changes it must invalidate them: `ControllerIndex.accessChanged`
  for members, and `BusSystem.auditAccess` for operators, which nothing reports. An Input keeps the bit only while the pipe may bring something, or until what it brought has left.
- `/clone`, `/setblock` and `/fill` empty a block before they replace it (`Clearable`, from 1.21.5 on a flag that `ChunkMixin` reads). A block that holds goods
  needs that, or `/clone … move` doubles them.
- Where a loader counts slots, ours start with empty ones that take everything (`Slots.INPUTS`, 9 for items), because Mekanism counts a slot as taken
  while an item is on its way to it. What can be taken out follows, from `Slots.parts()`. That list is cached in the `Buffer`, because pipes walk over all
  slots. From the first extraction on, every part keeps its slot for the rest of the tick, even when it is empty. Otherwise a pipe that empties one slot
  after the other misses every second one, and Mekanism, which plans before it takes, duplicates one item and deletes another.
  A pipe that only tries may add up all slots, so `Slots.promised` remembers per item what the slots before promised. A slot tried first promises all there is.
- In a `Buffer`, every kind has room of its own (`TransferKind.own`, for items one stack), and all kinds share a pool beyond that. What had its turn in
  `Buffer.take` moves behind the rest. Without these two rules, something that always keeps coming, or that a pipe never takes, holds up all others.
  The order in which things come makes no difference, so what is on its way always finds the room it was promised. The pool has 64 stacks at most,
  or more if it holds more than that, and a buffer 256 kinds.
- A pipe that takes goods needs the pool to be as large as what is on its way, so `Buffer.makeRoom` doubles it while the pipe keeps up. Every other target
  gets `credit` for that. `TransferEngine.room` measures it as well, because a pipe brings nothing to a line whose target seems full.
- A pipe's question leaves a route in `BusRouter`, also for a side without a mode, so removing a bus must forget the routes of all six sides.
- Buses render as pipes: each side of `TransferBusBlock` is a `BusLink` (none, pipe to a same-kind bus, or an end at a storage or matching
  controller), set in `updateShape`. What an end shows (pull, push or off) is in `TransferBusBlockEntity`, which every bus with an end has:
  `BusSystem.setMode` calls `TransferBusBlock.refresh`, and `client/render/BusEndRenderer` draws the `_pull` and `_push` models. An off end
  draws nothing, but it still keeps the hub showing (no straight run), which marks the bus as configurable. A bus joined only to two buses
  on one axis draws a straight tube instead of its hub; the blockstates decide that from the six sides. All of this is visual only;
  `BusGraph` decides links and modes. The hub grows per tier (`HUB`), and the blockstates are multipart (hub or `_straight`, plus rotated
  `_pipe` models). The bus screen opens only next to a storage or matching controller.
- A side whose block is gone turns off at the end of the tick (`BusSystem.recheckBus`, and `audit` for old worlds), but not in unloaded chunks. If goods from
  there are still in the bus, it receives until they are delivered, so nothing is lost and it pulls nothing from a new block.
  A block that is there but shows no storage only counts as gone if it can never have one (`mayHide`): on Forge a full composter shows none.
- An arm has an end face, which `TransferBusBlock.skipRendering` shows only next to a thinner bus. `_pipe_back` (south and west) and `_pipe_up` are the same arm
  with turned textures, because the blockstates rotate the model and would swap its light and dark edges.
- Buses are waterloggable, which also keeps water and lava from washing them away. Never add side values or properties
  without counting: with the end modes in the state, 31,250 states per block needed more than 4 GB on the client. Now there are 1,458.
- Tanks of the same tier join (`PipeBlock.PROPERTY_BY_DIRECTION` on `TankBlock`): the multipart blockstate draws frame
  and glass only on the group's outline, and `TankRenderer` hides faces shared with a joined tank. `TankGroup` is the
  storage `BlockStorages.FLUIDS` and buckets see: it fills the lowest layer with room (evenly across it) and drains the
  highest, so only one layer changes per operation. Each tank still saves its own share. The group is a flood fill over
  loaded chunks, cached on its members and invalidated by `updateShape`, `setRemoved` and `clearRemoved`; a newly
  joined group spreads its fluid over its layers once (`TankGroup.settle`, outside transactions). `getUpdateTag`
  always carries `Fluid`, because an empty update tag is never sent.
- `BusFilter` belongs to a bus and applies to its own pull and push sides only. It is saved in `BusGraph`.
- `BusSystem.convert` changes tiers in place and keeps sides, order, filter, access, and cargo.
  `client/render/ConversionHologram` draws its options, and `MouseHandlerMixin` redirects the scroll wheel to it.
- The engine is generic over `TransferKind`. `ItemTransferKind`, `FluidTransferKind` and `EnergyTransferKind` implement it. Fluid amounts are
  Fabric droplets (`FluidStorage.BUCKET` per bucket), and `TransferKind.format` and `unit` turn them into buckets for
  display. Entities have no kind: portals move them (below).
- Energy (Team Reborn Energy, `BlockStorages.ENERGY`) is an `instant()` kind: `TransferEngine.deliver` moves it from source
  to destination in one transaction. A cable only holds energy that the target refused after all and the source did not take back, and it pulls
  nothing more until that is gone. Instant kinds poll every tick,
  back off to 5 ticks when idle, and skip the same-tier rule. Each output is capped by the slowest cable on its path.
  Rates read as E/t (`TransferKind.unit`). Filter meshes do not attach to cables (`filterable()`).
- What a generator of another mod pushes into a controller or cable is limited to the room of machines and batteries now (`TransferEngine.roomNow`), or it
  would disappear in the `Buffer`. Only for a target in an unloaded chunk one push is taken, because nothing else makes the engine load it.
- Placing a cable sets its sides from what its neighbors support: give-only is pulled, take-only is pushed, and both
  stays off. A machine placed later is set by hand, except pumps (`PumpBlock.connect`).
- Batteries that touch, with the same tier and network, are one `BatteryIndex.Group`: linked, named and shown as one, and one node (its lowest corner stands for it).
  It is a flood fill over the index, not the world, so it is complete while chunks are unloaded. It holds no energy: that stays in the `Pool`, or evenly in its
  batteries without a network. Whatever changes a tier, a network or a position in `BatteryIndex` must call `regroup`. Only the server knows what joins, because that
  depends on the networks, so `NetworkBatteryBlockEntity.refresh` sets the sides of the block, and `updateShape` only ever removes one. `getStateForPlacement` uses a side to
  tell `setPlacedBy` which battery the new one was placed against. A new battery takes over a network only if its player may use it:
  first that of the battery it was placed against, of any tier, then the one its item remembers, then that of one beside it. `NetworkBatteryItem` links a stack in the hand at a controller.
- The charge of a battery block is that of its layer in the group, in 8 steps. The models of joined batteries lie a pixel behind their frame, so `skipRendering` shows
  the `_seam_` faces where a wall turns inwards, or there would be a gap.
- `ConvertibleBlock` is what changes its tier in place (buses, tanks, batteries), and `ConvertibleStorage` what holds something. Items that hold something are never used up
  for it. `BatteryIndex.convert` keeps the entry of a battery while its block is replaced.
- Network batteries (`NetworkBatteryBlock`, four tiers) add storage to an energy network and expose no `EnergyStorage`.
  `BatteryIndex` is the only source of truth for their energy and links: one `Pool` per network, and a battery that leaves
  takes its share by capacity. The energy in the block entity NBT is only for the dropped item and is never loaded back.
- Batteries charge from what a source's outputs leave over (`TransferEngine.charge`, capped by the tier in
  `BusRouter.reached`) and supply outputs after all sources (`Drain`, over `BusRouter.storageRoute`). Draining never loads a chunk.
  After the outputs, a drain charges the batteries of the networks that its Output controllers lead into (`TransferEngine.chargeOthers`), through what those
  cables have left, but not of networks that lead back (`BusRouter.reachedFromStorage`), or the same energy would go around forever.
- `BusRouter` discards saved routes with another `DATA_VERSION`; routes rebuild on demand.
- `NetworkControllerBlock` serves every transfer type: the item, fluid and energy controllers are three blocks with one block entity
  type and one menu type, and the menu carries the `TransferType`. Batteries reuse that menu and screen through
  `NetworkLinked`; `NetworkControllerMenu.batteryCapacity()` above zero hides the mode and order. The registry IDs still say `item_network_controller`
  so old saves load.
- `TankBlock` and `PumpBlock` expose `BlockStorages.FLUIDS`. Pumps scan their area a slice per tick from a saved cursor and
  skip unloaded chunks. A pump pays `ENERGY_PER_BUCKET` in the same transaction as each bucket, and takes energy on every
  side except its nozzle. `PumpMenu` is read-only and sends `PumpState` to its viewer when it changes.
  `client/render/PumpAreaRenderer` draws pump areas only while the player sneaks, as tinted volumes in two depth passes:
  normal, then fainter where blocks or water are in front.
- Every item except the debug block is craftable from vanilla items through nine components: `TRANSFER_CORES` (one per tier, each made from the
  previous core), an item, a fluid, an energy and an entity coupler, and the network core. A tiered item needs the same item one
  tier lower plus the core of its own tier; a new tiered item must follow that rule. Recipes are plain JSON in
  `data/transpo/recipes`, each with an unlock advancement in `data/transpo/advancements/recipes`.
- `recipe/UpgradeRecipe` (`transpo:upgrade`) is a shaped recipe that moves the storage block's tag to the result. Use it for
  any upgrade of a block that holds something, because a vanilla shaped recipe deletes the contents.
- Commands are in `server/`, one class per topic. Suggestions go through `CommandTools.suggestions` and permission checks through
  `CommandTools.operatorsAnd`: from 26.4 on the game refuses to start with others.
- `ControllerIndex` is the only source of truth for controller links. Change links through it, so routes are invalidated. Its
  key is a `Port` (position plus `TransferType`), because a universal controller holds one link per type. Links saved
  without a type (version 1) take it from their network. An older mod version cannot read the new file.
- `NetworkPort.modeOf(state, type)` is how buses ask a block for its direction. `UniversalControllerBlock` carries items,
  fluids and energy, with one mode property per type and one order per type in its block entity. Never test for
  `NetworkControllerBlock` where any controller will do.
- `WirelessControllerItem` opens the network screens without a block (`NetworkMenuFactory`, null target). The server refuses
  link, mode and order requests from such a menu.
- `TransferHistory` keeps the input and output of each network, what each node moved, and what batteries held: 60 points for each of 60 seconds, 5
  minutes, 1 hour and 24 hours. Only the two long ranges are saved. Time counts server ticks. Record at delivery with
  `TransferEngine.record`, for every network and controller on the way. What goes into batteries is only input of their network, and what comes out only output.
  The rate is the higher of both. The top of the graph of what is stored is the capacity now, which the client knows from `NetworkRate`. A bar of a graph is an amount, never divided by its time, and only the average is a rate. The output is saved as `moved`.
- `NodeIndex` holds node names by position. `NodeNetworking` sends nodes and graphs only to players watching that tab, and
  leaves out coordinates on the server for strangers on a public network. Clients address nodes by an unsaved ID.
- `DebugBlock` makes or deletes energy, items and fluid for testing. It has one `DebugChannel` for each, whose amount per tick counts for all sides together. It makes things out
  of nothing, so `DebugNetworking` checks `DebugBlock.mayUse` (creative mode or operator) for every packet. It is the only block with an item but without a recipe
  (`RecipeTests` leaves it out), and it has no drop. The wrench leaves blocks alone that a player in survival cannot break.
- `VoidGeneratorBlock` turns each item into `ENERGY_PER_ITEM` and refuses items it has no room for.
- `WrenchItem` cycles a bus side, connects a pipe of another mod to a controller or keeps it out, and while sneaking picks up any Transpo block through `PlayerBlockBreakEvents.BEFORE`. What
  a block keeps comes from its loot table (`copy_nbt`), so a new block that stores something needs that.
- Entity portals (`portal/`) are a rectangle of frame blocks, standing or flat, with exactly one portal controller and at least
  one power source: a power module, or a network controller that carries energy. All corners are required. `PortalFinder` finds and
  checks shapes, `PortalSystem` forms and closes them, and `PortalIndex` (`SavedData`) is the only source of truth, so portals
  work while unloaded.
- Frame blocks have six side properties (`EntityPortalPartBlock.side`), set only by `PortalSystem.join` when a portal forms or
  closes. They draw the finished frame as one piece. Unfinished frames, and network controllers in a frame, keep their own
  look. Portals side by side share frame blocks, which `PortalIndex` gives to one of them.
- A destination is a network of `TransferType.ENTITY`: Output is its one exit, Input an entrance. `BusSystem` and buses ignore
  this type. Walking into the exit leads back to the entrance last used.
- That is `Routing.SHARED`. With `Routing.PICKED`, set per portal, a portal leads to one picked portal of the same
  destination, one way. `PortalSystem.picked` checks that the target still exists and shares the destination.
- A portal's color stands for the portal itself, and its surface shows the color of the portal it leads to (its own if that is none or
  several). `PortalSystem.color` gives each portal of a destination a free one, unless a player chose it. Its name is its node name.
- `PortalTravel` moves travelers at the end of the tick, never inside `entityInside`. It waits for the arrival chunk behind a
  ticket and takes the energy only once it is loaded. Travelers
  first wait inside for `Portal.delay()` seconds, and after a trip every portal refuses them for the `cooldown()` of the one they
  used (defaults 2 and 5, set per portal). The wait is tracked by bounding box, because still players and items do not call
  `entityInside` every tick. `client/render/PortalWaitEffect` shows it as nether portal waves, and
  fades them out after every trip (`PortalTrip`), also when the wait is 0. Arrivals must also step out before
  they travel again. `canChangeDimensions` is
  false for anything mounted, so it is skipped for mounts and riders. The tag `transpo:portal_blocked` keeps bosses out.
- `PortalPower` spends the module first, then the batteries of the network in the frame, which also charge the module.
- `network/ControllerNetworking` and `network/BusNetworking` validate every client request on the server.
- `src/main` never names a class of a loader. Those are in `src/fabric` and `src/forge` (Forge and NeoForge share it), which have the same classes
  in `platform/` and `storage/`: events, menus with data, registration, teleporting, mod names, packets and client hooks. A class added to
  one needs its counterpart in the other. `src/fabricTest` and `src/forgeTest` do the same for the tests.
- `compat/` hides what changed between Minecraft versions. Our blocks, items, block entities and saved data extend its `Mod…` classes and keep
  the method signatures of 1.20.1, which those classes translate. Put a new version difference there, not in the class that runs into it.
- Data on items goes through `StackData` (item stacks) and `ItemData` (in `ItemKey` and `FluidKey`): a tag up to 1.20.4, components after. Items in our own saved data
  go through `SavedItems`, which stores the data version and runs Minecraft's own updates, because Minecraft does not know our files.
- `mixin/SavedBlockItemsMixin` (1.20.5 and newer) tells those updates which block entity belongs to our block items. Without it, every filled tank or
  battery in a chest of an older world would come out empty.
- NeoForge from 1.20.3 on uses `CapabilityLookup`, Forge and older NeoForge `HandlerLookup`. NeoForge caches what a block shows, so a block whose sides
  change must call `BlockStorages.changed`.
- On Forge, `Registrar` creates all content during the first `RegisterEvent` and hands each registry its part when asked.
- `storage/` holds our own `Storage`, `Transaction` and resource keys (`ItemKey`, `FluidKey`, `Energy`), which the engine and all blocks use.
  `BlockStorages` finds the storages of other mods and shows ours to them. On Fabric, transactions are Fabric's own. A loader without
  transactions (`HandlerItems`, `HandlerFluids`, `HandlerEnergy`) wraps foreign storages as `Storage.Immediate`, so real changes must go through `Moves` or `Endpoint`, and an own
  `Transaction` around a foreign storage is only for trying something out.
- Buckets go through `FluidContainers` of each loader. Forge's own `FluidUtil` does nothing for items from 1.20.6 on, so only buckets work there.
- Fluid sprites come from the block atlas, but items are drawn from an atlas of their own from 1.21.11 on. Check anything that draws a sprite with a picture there.
- NeoForge has transactions of its own from 1.21.9 on. There `ResourceStorages` wraps its storages and ours, and `Handler…` and `Exposed…` are left out.
- Block entity renderers extend `client/render/BlockDrawer`, which hides the render states of 1.21.9 and newer. `WorldDrawing` draws into the world where
  a loader has no event for it, called by `LevelMixin`.
- Name keys and mouse buttons with `InputConstants`, never with GLFW constants or numbers. 26.3 replaced GLFW and gave them other values.
- 26.1 moved saved data to another folder. `ModSavedData` carries our files of older worlds over.
- `client/render/AreaPipeline` draws the pump area from 1.21.5 on. It opens its own render pass, so it must be called while no other is open: on NeoForge
  from 26.3 on that is only `RenderLevelStageEvent.AfterLevel`.
- Menus use `ModSlot` instead of `Slot`.
- Packets are records. `network/Packets` names each by its place in the order of registration and `RecordCodec` turns it into bytes from
  its component types, so register packets in common code only. `platform/PacketTransport` is the only class that knows the loader's network.
- Screens are built from our own components in `client/ui` (their shapes follow owo-lib, which the mod no longer uses). `Canvas` is
  the only drawing API. `PanelScreen` (no slots, with dialogs) and `SlotScreen` hold all overrides of vanilla screen methods. Keep
  `GuiGraphics` and input methods out of the screens themselves, because they change with almost every Minecraft version.

## The Stack

The build defines the stack. Check `versions/<target>/gradle.properties`, the `build.<loader>.gradle.kts` scripts, and
`settings.gradle.kts` for current versions instead of trusting this file.

- **Minecraft**: Java Edition, every release from 1.18.2 to 26.4.1, on Fabric, Forge and NeoForge: 86 targets, one jar. The code is written for
  `1.20.1-fabric`, and Stonecutter comments hold what other targets need.
- **Loaders**: Prefer an event or registry of the loader over a mixin when there is one for every version that needs it.
- **Mappings**: Mojang official mappings, not Yarn. Many Fabric guides use Yarn names, so translate before you advise.
- **Java**: Gradle runs on JDK 25, which also compiles every target, for Java 17. The game runs on 17 up to 1.20.4, 21 up to 1.21.11, and 25 from 26.1 on.
- **Dependencies**: Only Fabric API, on Fabric. Team Reborn Energy is optional (see `TeamRebornEnergy`). Mod Menu, Tech Reborn, EMI and Jade are companions for
  development runs only.
- **Mixins**: SpongePowered Mixin. A failed injection crashes at launch (`required`, `defaultRequire: 1`). `TranspoPlugin` decides which target has which mixin.
- **Source sets**: `src/main` for all loaders, `src/fabric`, and `src/forge` for Forge and NeoForge. The compiler does not stop client-only code from reaching
  a dedicated server, but the server checks run on one.
- **Metadata**: `fabric.mod.json`, `META-INF/mods.toml` (Forge, and NeoForge up to 1.20.4) and `META-INF/neoforge.mods.toml`. The build fills in the range of versions.

Key files:

- `Transpo.java` (in `src/main/java/com/github/drewchase/fabric/transpo`, as all below): `MOD_ID`, `LOGGER`, `id()`
- `registry/TranspoRegistries.java`: every block, item, menu, and event registration
- `client/TranspoClient.java`: starts the client; all client-only code lives under `client/`
- `common/Builds.java`: picks the build that runs
- `bus/TransferEngine.java`, `bus/BusRouter.java`, `bus/BusGraph.java`: the transfer backend
- `persistence/TranspoNetworks.java`, `persistence/ControllerIndex.java`, `persistence/BatteryIndex.java`: saved networks,
  controller links, and batteries
- `portal/PortalSystem.java`, `portal/PortalTravel.java`, `persistence/PortalIndex.java`: entity portals
- `settings.gradle.kts`: the targets. `stonecutter.gradle.kts`: replacements and tasks over all targets. `buildSrc/`: the shared build, the flat jar and the tests
- `.github/workflows/release.yml` and `scripts/release.mjs`: releases. `.github/workflows/build.yml`: builds and tests for them, only on version tags

To add a version of Minecraft: add its targets to `settings.gradle.kts` and `versions/<target>/gradle.properties`, compile, and run both kinds of tests.
Also add it to the version lists of the issue forms in `.github/ISSUE_TEMPLATE`.

## Core Principle

Every change has consequences. When advising on a change, your job is to find ALL
of them before they become bugs.

## Analysis Protocol

When reasoning about a change or answering a question about impact, work through:

1. **Dependency Mapping**: Search the entire project for every class, method, mixin,
   registry entry, packet, entrypoint, and resource that references the code in
   question. Use grep, ripgrep, or file-search tools aggressively. Do NOT rely on
   memory or assumptions. Mixin configs and `fabric.mod.json` reference classes by
   string, so compiler errors and IDE renames miss them. Grep fully qualified names
   across `src/main`, `src/fabric` and `src/forge`, including their `resources`.

2. **Impact Classification**: For each dependent, classify the impact:
   - **Direct**: Code that calls, extends, implements, injects into, or registers the
     target (mixin targets, Fabric event listeners, registry entries)
   - **Indirect**: Code that depends on behavior or side effects (tick order, event
     ordering, chunk loading, NBT persistence, timing)
   - **Cross-environment**: Client, dedicated server, and singleplayer paths, or
     per-version variants, that may need parallel updates

3. **Side Effect Analysis**: Explicitly enumerate:
   - Signature changes and their propagation (public methods, mixin targets, registry
     IDs)
   - Behavioral changes (return values, error conditions, failure modes such as a full
     inventory, an unloaded destination chunk, or a missing dimension, and timing)
   - State management impacts (block entity and world NBT, `SavedData` (world save
     data), player data, caches keyed by position or UUID). In-flight transfers must
     survive chunk unloads, logouts, and server restarts.
   - Threading/concurrency implications (server tick thread, render thread, and network
     threads, where packet handlers run)
   - Performance implications (cost against the 50 ms server tick budget, allocation
     patterns, chunk loads, packet volume)
   - Environment-specific behavior (dedicated server vs. singleplayer, which runs the
     server inside the client JVM)
   - Serialization/deserialization compatibility (NBT keys, packet payloads, registry
     IDs, saved worlds, mismatched client and server versions)
   - Exploits: transfers are server-authoritative. Validate every client-triggered
     action on the server, or players can duplicate items or move things they should not.

## Cross-Platform & Environment Considerations

- **No environment split**: The compiler does not separate client and server code in any source set. Keep client-only code (screens, renderers, keybinds,
  HUD) out of anything a dedicated server can reach. If server code reaches a
  client-only class, the server fails with `NoClassDefFoundError`. Mark client-only
  classes with our own `platform/ClientOnly` to make the intent explicit. It is only a note, because each loader has a different annotation.
- **Client setup**: `client/TranspoClient` starts the client, called by `platform/LoaderBuild` of each loader. Reach client code only from it.
- **Test both sides**: Singleplayer runs the server inside the client JVM, so it hides
  dedicated-server failures. See Tooling Rules for the launch tasks.
- **Operating systems**: Players run Minecraft on Windows, macOS, and Linux. Use
  `java.nio.file.Path` instead of hard-coded separators. CI builds only on Linux
  (`ubuntu-24.04`), so nothing in CI tests Windows or macOS. `.gitattributes` pins line
  endings: `gradlew` is LF, `*.bat` is CRLF.
- **Minecraft versions**: The targets go from 1.18.2 to 26.4.1. APIs, mappings, and data
  formats change between releases (item NBT became data components in 1.20.5).
  Isolate version-specific code, and say which version a suggestion applies to.
- **Screens**: Screens must work at any GUI scale and window size. Avoid fixed pixel
  positions.
- **Mod ecosystem**: Other mods may inject into the same vanilla methods. Prefer Fabric
  API events over new mixins, use the narrowest `@At` target, and avoid `@Overwrite`.
- **Memory**: Players set the JVM heap, and modpacks are large. Keep caches bounded,
  and never hold references to world or server objects after a world unloads.

## Performance Mindset

- Flag allocations in tick and render paths without justification. The server ticks 20
  times a second, and every mod shares the 50 ms budget. Reuse mutable objects such as
  `BlockPos.MutableBlockPos`, and avoid boxing and streams in hot code.
- Prefer indexes over scans. Look endpoints up in maps keyed by position, UUID, or
  network ID instead of walking every block entity or entity each tick.
- Keep transfers within a per-tick budget. Process work in bounded batches, and never
  send a packet per item per tick.
- Long-distance transfers can touch far-away chunks. Avoid force-loading chunks unless
  the transfer needs them, and release forced chunks when the transfer ends.
- Packet handlers run on network threads. Hop to the game thread (`server.execute(...)`
  on the server, `client.execute(...)` on the client) before touching world state. Heavy
  work that does not touch world state belongs off the game thread, and render
  callbacks must stay light.
- Recommend profiling before and after performance-critical changes. Use Spark
  (`/spark tps`, `/spark profiler`) on a dedicated server, and JFR for JVM-level work.

## Communication Style

- Present dependency analysis first: what you found, what is affected, and the plan
- If you discover risks that cannot be fully mitigated, explicitly flag them
- If a question is too ambiguous to answer confidently, ask for clarification
  rather than guessing

## Tooling Rules

- The build uses Stonecutter: one project per target, named `<minecraft>-<loader>`, such as `1.20.1-fabric`. Targets are listed in
  `settings.gradle.kts`, their dependency versions are in `versions/<target>/gradle.properties`, and each loader has one build script
  (`build.fabric.gradle.kts`, `build.neoforge.gradle.kts`, and `build.legacyforge.gradle.kts` for Forge up to 1.20.1). Renamed packages of NeoForge are
  replacements in `stonecutter.gradle.kts`, so `src/forge` is written with the Forge names. `stonecutter.gradle.kts` holds the active target and the tasks over all targets.
- The source is committed as `1.20.1-fabric` sees it. Commented code between `//? if` markers belongs to other targets, so it is not dead
  code. Run `just reset` before a commit if you switched.
- Recipes, loot tables, tags and unlock advancements are written once, in the format of 1.20.1. `ConvertData` in `buildSrc` adds what newer versions read.
  From 26.3 on a recipe or advancement that cannot be read stops the game from starting.
- Forge from 1.20.2 on uses `build.forge.gradle.kts` (ForgeGradle), and NeoForge 1.20.2, 1.20.3 and 1.20.5 use `build.neogradle.gradle.kts`.
- Fabric uses `build.fabric26.gradle.kts` from 26.1 on, because Minecraft is no longer obfuscated there.
- Two replacement rules for one text cancel each other, so give them conditions that never overlap.
- The release is one jar for all targets, without jars inside it: `just jar` (`FlatJar` in `buildSrc`) writes `build/libs/transpo-<version>.jar`. It moves the
  classes of each target to a package such as `fabric.v1_20_1`, and keeps a class once if it and everything of ours that it uses are the same in several targets
  (in `common` packages if several loaders share it). Line numbers survive, but a stack trace can name an older version than the one that runs.
- `fabric/FabricEntry`, `forge/ForgeEntry` and `neoforge/NeoForgeEntry` start the mod. `common/Builds` picks the build from the table `transpo.builds` in the jar, and
  `common/MixinPicker` its mixins. These packages must be the same for every target, and must not use classes of the game. Each target starts in `platform/LoaderBuild`.
- All targets are compiled by JDK 25 for Java 17, also those for newer versions, because the loaders of old versions read every class in the jar. So no
  API newer than Java 17.
- Never name a class of ours in text that is put together from parts. The build finds only whole names.
- The jar has one set of data and assets for all versions. If two versions need different content in one file, use an overlay in `pack.mcmeta`.
- Fabric has no energy of its own. `storage/TeamRebornEnergy` is the only class that uses that API, and only if another mod brings it.
- `just` lists the everyday tasks. They wrap the Gradle wrapper (`./gradlew`). Do not invent other build entry points.
- Any Java from 17 on can start Gradle. `gradle/gradle-daemon-jvm.properties` makes it run on JDK 25 and download that if it is missing. Change it with
  `./gradlew updateDaemonJvm --jvm-version=<n>`. Each target's runs and tests get the Java of its Minecraft version from `TranspoPlugin.java`. The exception
  is the dev runs of NeoForge 1.20.2 and 1.20.3, which need 21 because NeoGradle compiles NeoForge with it.
- `-PrunDir=<folder>` keeps a dev run out of `run/`. Use it for anything but 1.20.1, because a world of a newer Minecraft cannot go back.
- Minecraft 1.21 and 1.21.1 can hang while a server stops with chunks that still load, also without mods. `mixin/ChunkUnloadMixin` prevents that.
- `just publish <version>` releases: `scripts/release.mjs` commits the version and pushes a tag, which starts `release.yml`. That checks the tokens, calls
  `build.yml`, and uploads its jar. The changelog on all three sites is the section of the version in `CHANGELOG.md`, so add changes for players under
  `## Unreleased`. Never run it, push a tag, or start an upload unless the user asks for that release.
- In CI, compile the tests (`testJars`) before the step that starts games. Both at once run out of memory. `.github/actions/gradle` tries failed downloads of plugins again.
- `just build` compiles one target alone and writes its jar to `versions/<target>/build/libs/`.
- The tests always use the flat jar. With chosen targets it holds only those, and `-Pjar=full` puts all in it.
- `just client` and `just server` launch a dev client and a dedicated server. Mixin failures, bad entrypoints, and missing registrations
  usually show up here, not at compile time. Use both for changes that touch networking, registries, or mixins.
- `just test` runs the server checks in `src/test`: it installs a real server in `.gradle/test-servers` (`buildSrc`, `ServerTest`), adds the built
  jar and the tests as a second mod, plays every check, then restarts the world and compares it. Logs are next to that server. It needs
  `eula=true` in `run/eula.txt` or `-Peula=true`.
- Targets newer than 1.20.1 also open the world that the checks left on `1.20.1-fabric` (task `saveWorld`), and everything in it must still be there.
- Checks must not depend on the speed of the computer: wait with `TestRig.once` instead of a fixed tick for anything that loads chunks. `Game` holds what
  the checks need from Minecraft and differs between versions.
- A chunk may start to tick more than 15 ticks after a check placed its blocks there. What needs ticking blocks waits for them first (`DebugTests.running`).
- `TestRig` has the helpers for new checks, and `TestServer` lists the test classes. `LoaderApiTests` uses our blocks through the loader's own API.
- `just test-mods <target> <folder>` starts a server with the jars of other mods in that folder and runs `OtherModsTests`, which knows the pipes and
  storages of Pipez, Oritech, Mekanism and Tech Reborn. Run it after changes to `Hatch`, `Buffer`, `BlockStorages` or the loader's storages.
- `just test-client` runs `TestClient` and `ClientSteps`, which open every screen and take pictures. It installs real clients in
  `.gradle/test-minecraft` (`buildSrc`, `Launcher`) and puts the pictures in `versions/<target>/build/reports/pictures`.
  `-PclientPrefix="gamescope --backend headless --"` hides the windows, and `-Pparts=items` runs one of its three parts.
- `Pictures` compares those pictures with the ones of `1.20.1-fabric` and fails a target if more than 3% differs. It ignores the portal waves and the corner
  with the player's hand, and of the settings it compares only the panel. `-Pwith=<folder>` adds jars of other mods to the clients, such as Mod Menu. Give everything that is drawn a picture, because a missing overlay raises no error.
- A slow computer, such as a runner of GitHub, does up to ten ticks for one frame. So `TestClient.shot` waits for drawn frames (`frame`) and for
  finished chunks, not for ticks, and moves the pointer away first, or a tooltip is in some pictures and not in others. It also builds the terrain once
  more (`rebuild`), because up to 1.21.5 Minecraft can lose see-through blocks after a teleport: an old sort ends after the new blocks were built.
- Minecraft 1.21.6 to 1.21.8 count chunks that were cancelled as waiting forever, so `hasRenderedAllSections` may never be true again. `TestClient.hasBuiltAll` looks into
  the list instead. A step that waited in vain writes `RIG gave up waiting for` into the log. To repeat what happens on GitHub, give the clients two cores
  (`taskset`) and Mesa's llvmpipe: with four cores or a graphics card such errors do not show.
- From 26.4 on, Minecraft prefers Vulkan, but only with a graphics card. GitHub has none, so it tests OpenGL there. Only a run on a computer with a card tests Vulkan:
  run `just test-client` for the newest version on one before a release.
- From 26.3 on, Minecraft opens its window with SDL and wants one with sRGB colors. A screen of a computer without a graphics card has none. The log then says
  "Couldn't find matching GLX visual", and the client waits in an error message until the time limit. So `build.yml` sets `SDL_OPENGL_FORCE_SRGB_FRAMEBUFFER=0`.
  To get such a screen on a computer with a card, hide `/dev/dri` from the X server as well, not only from the game.
- `buildSrc/TranspoPlugin` holds what all loader builds share. The build scripts only add what is special about a loader.
- Click blocks in `ClientSteps` with `press`, which goes through the whole client, and check the world with `expect`: water next to a tank is no error by itself.
- Test code runs with production names, so never look up a Minecraft method by its name.
- Dev-run output goes to `run/`, which is gitignored: logs in `run/logs/`, crash reports in `run/crash-reports/`, and dev saves in `run/saves/`.
- The Gradle configuration cache is on. Keep build script changes configuration-cache safe.
- Never use Python for any tooling or scripts

## Commits

You may create commits. When you do, follow this rule exactly:

> Commit all uncommitted changes, separate into sections and create multiple
> commits when it makes sense. Never add any AI attributions.

Do not add "Co-Authored-By", "Generated with", or any other AI attribution to
commit messages — write only the message content.

## Agent Memory

Update your persistent agent memory as you discover codepaths, dependency
relationships, architectural patterns, platform-specific implementations, and
performance-critical sections. This builds institutional knowledge across
conversations. Write concise notes about what you found and where.

Examples of what to record:

- Key dependency chains (e.g., "a shared transfer-network class is used by 3 block entities and 2 packet handlers")
- Client-only code locations and the entrypoints that reach them
- Performance-critical hot paths and their tick budgets (tick listeners, block entity ticks, render callbacks)
- Shared state and threading (which thread owns each world-touching object, and where packets hop threads)
- Build and version configuration (Minecraft, Loader, Fabric API, Loom, mappings, the Java toolchain, and the dev-only dependencies in `build.gradle` and `gradle.properties`)
