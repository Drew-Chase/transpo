# Changelog

Write what changes under a `## Unreleased` heading at the top. `just publish <version>` gives that heading the version, and uses the
text below it on CurseForge, Modrinth, and GitHub.

## 0.1.0

The first release. Transpo moves items, fluids, energy, players, and entities over long distances and between dimensions.

One jar runs on every supported loader:

- **Fabric:** Minecraft 1.18.2 to 26.4.1 (needs Fabric Loader 0.20.1 or newer and Fabric API)
- **Forge:** Minecraft 1.18.2 to 26.4.1, except 1.20.5 and 1.21.2
- **NeoForge:** Minecraft 1.20.2 to 26.4.1

In multiplayer, install it on the server and on every client.

### Added

#### Pipes and cables

- Item Transfer Buses, Fluid Transfer Buses, and Energy Cables in four tiers
- Pull, push, or off for every side that touches a storage block or machine
- Four transfer orders: Round Robin, Fill First, Nearest First, and Random
- Filter Meshes that allow or block items and fluids
- Changing the tier of one bus or a whole line in place
- Waterlogging, and pipes that flowing water and lava do not wash away
- Lines that keep working through unloaded chunks, as long as the source is loaded

#### Networks

- Item, Fluid, and Energy Network Controllers that link any two places, even across dimensions
- The Universal Controller, which handles all three at once
- Wireless Controllers to manage networks from anywhere
- Public networks, and private ones with a player list
- Names for every node, and graphs for the last 60 seconds, 5 minutes, 1 hour, and 24 hours

#### Entity portals

- Portals of any size up to 21 × 21, standing or lying flat
- N:1 mode, where many entrances share one exit that leads back to where you came from
- 1:1 mode, where you pick the portal to go to from a list
- Names and 16 colors, with each portal showing the color of the place it leads to
- Settings per portal for the wait, the cooldown, and who may travel
- Energy use of 800 E plus 1 E per block, up to 4,000 E per trip

#### Storage, power, and tools

- Fluid Tanks in four tiers that join into one large tank
- Fluid Pumps in four tiers that clear areas up to 129 blocks wide
- Network Batteries in four tiers that hold up to 1 billion E
- The Void Generator, which turns any item into 1 E
- The Wrench, which changes pipe sides and picks up Transpo blocks with their contents
- Survival recipes for everything, starting from vanilla items

#### Compatibility

- Works with items, fluids, and energy from other mods through the APIs of each loader
- 1 E is 1 FE on Forge and NeoForge
- On Fabric, energy from other mods needs a mod that includes Team Reborn Energy, such as Tech Reborn

### Known problems

- On Minecraft 1.21.1, a server can hang while it stops if chunks are still loading. This is a bug in Minecraft and also happens without Transpo.
- A little energy can be lost if a machine from another mod takes less than it promised and the source does not take the rest back.
