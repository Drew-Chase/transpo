# UI textures

Texture shells and sprites for the Transpo screens, built to match the mockups in
`src/main/resources/references/` exactly.

All textures are drawn at **1 texture pixel = 1 GUI pixel**. Minecraft scales them by the
player's GUI scale with nearest-neighbor filtering, so at GUI scale 3 they line up pixel for
pixel with the reference PNGs.

No Mojang assets are copied into these files. Everything is drawn from flat colors. Vanilla
pieces (buttons, text boxes, fonts, item icons, player and mob faces) come from the game at
runtime, see [Drawn by the game, not by these textures](#drawn-by-the-game-not-by-these-textures).

## Files

All paths are under `src/main/resources/assets/transpo/textures/gui/`. In owo-ui XML, refer to
them as `transpo:textures/gui/<file>`.

| File | Screen | Size |
|---|---|---|
| `item_network_controller.png` | Item Network Controller | 320 x 208 |
| `fluid_network_controller.png` | Fluid Network Controller | 320 x 208 |
| `energy_network_controller.png` | Energy Network Controller | 320 x 208 |
| `entity_portal.png` | Entity Portal | 320 x 234 |
| `universal_controller.png` | Universal Controller | 340 x 206 |
| `dialog/create_network.png` | Create Network (item, fluid, energy) | 224 x 182 |
| `dialog/create_network_typed.png` | Create Network with a Type row (universal) | 224 x 216 |
| `dialog/new_destination.png` | New Destination (portal) | 224 x 196 |
| `dialog/icon_picker.png` | Choose Icon | 224 x 184 |
| `dialog/allowed_entity_types.png` | Allowed Entity Types (portal) | 224 x 148 |
| `widgets.png` | Sprite sheet shared by every screen (see [Sprites](#sprites-widgetspng)) | 256 x 303 |

Each shell file is exactly the size of its screen, so on a shell `<texture>` the `region-width` /
`region-height` and `texture-width` / `texture-height` are the same numbers.

The three network controller shells are currently identical. They are separate files so each
block can change on its own later.

A **shell** holds only what never changes on that screen: the panel frame, dividers, list and
slot insets, control tracks, and gauge troughs. Anything that changes with state (rows, the
active toggle segment, chips, gauge fills, selection frames) is a sprite in `widgets.png`,
drawn on top.

## Using a shell in owo-ui XML

Checked against owo-lib 0.11.2 for 1.20:

- `<texture>` takes `texture`, `u`, `v`, `region-width`, `region-height`, `texture-width`, and
  `texture-height` as **attributes**.
- Component properties such as `<sizing>`, `<positioning>`, and `<surface>` are **child
  elements**.
- `<positioning type="absolute">x,y</positioning>` places a child at a pixel offset inside its
  parent.
- `<sizing>` holds `<horizontal method="fixed">N</horizontal>` and
  `<vertical method="fixed">N</vertical>` (methods: `fixed`, `content`, `fill`).

Pattern: a fixed-size `stack-layout` with the shell texture as its first child, then every
other component absolutely positioned on top using the coordinates in
[Screen layouts](#screen-layouts).

```xml
<stack-layout id="panel">
    <sizing>
        <horizontal method="fixed">320</horizontal>
        <vertical method="fixed">208</vertical>
    </sizing>
    <children>
        <texture texture="transpo:textures/gui/item_network_controller.png"
                 u="0" v="0" region-width="320" region-height="208"
                 texture-width="320" texture-height="208"/>

        <!-- sprite from the sheet: "Input" segment of the mode toggle, shown when Input is active -->
        <texture id="mode-input-active" texture="transpo:textures/gui/widgets.png"
                 u="0" v="218" region-width="52" region-height="16"
                 texture-width="256" texture-height="303">
            <positioning type="absolute">209,6</positioning>
        </texture>

        <label id="title">
            <text>Item Network Controller</text>
            <positioning type="absolute">8,9</positioning>
        </label>
    </children>
</stack-layout>
```

The `u`/`v` values come from the [Sprites](#sprites-widgetspng) table (`mode_input_active`).
Center the panel by setting the root layout's alignment to center. Check the exact label color and shadow syntax against the owo-ui schema linked in the
XML header; those were not verified here.

## Drawn by the game, not by these textures

These parts have no texture here because the game or owo already draws them exactly:

- **Buttons** (`Link`, `Edit`, `+`, `Cancel`, the transfer order button frame): owo `button`.
  Put the order icon sprite on top of the button.
- **Text boxes** (search fields, name field): owo `text-box`.
- **Text:** owo `label`. All text uses the vanilla font.
- **Item icons and spawn eggs:** owo `item`.
- **Tooltips:** vanilla tooltips through owo's tooltip support.
- **Player and pig faces** (portal Allowed filter): a `<texture>` pointing at the vanilla
  entity textures, for example `minecraft:textures/entity/player/wide/steve.png` with
  `u="8" v="8" region-width="8" region-height="8" texture-width="64" texture-height="64"`,
  plus the hat layer at `u="40"`. Draw `face_dim` over the face when its segment is inactive.
- **Fluid in gauges:** needs Java. Render the fluid's own sprite into the gauge trough with
  Fabric's `FluidVariantRendering`, because owo cannot draw fluid textures from XML.
- **Scrollbars:** the dialog shells include their scrollbar track. The screen shells (network
  controllers, Entity Portal, Universal Controller) do not, because their empty state has no
  scrollbar. When a list has rows, draw the track as a filled owo `box` in #6E6E6E at the
  position in the layout table, then the thumb on top. Draw the thumb with `scroll_thumb_6`
  (lists) or `scroll_thumb_8` (dialog grids), stretching its middle rows, or use owo's scroll
  container and accept its own thumb style.

## Screen layouts

All coordinates are in GUI pixels relative to the shell's top-left corner. `w x h` is the size
of the component to place. "Right edge" means right-align text to that x.

### Network controller (item, fluid, energy) - 320 x 208

| Element | Position | Size | Notes |
|---|---|---|---|
| Title label | 8,9 | | color #404040, no shadow |
| Transfer order button | 186,5 | 18 x 18 | order icon sprite centered on it |
| Mode toggle track | 208,5 | 104 x 18 | in shell |
| Mode toggle, active segment | 209,6 or 259,6 | 52 x 16 | `mode_input_active` / `mode_output_active` |
| Mode toggle labels | centered in 210..260 and 260..310, y 10 | | arrow sprite + label, 3 px gap |
| Mode line arrow | 8,28 | 5 x 7 | `arrow_in_text` / `arrow_out_text` |
| Mode line label | 17,28 | | mode text color |
| Divider | 8,39 | 304 x 2 | in shell |
| Search box | 8,44 | 162 x 18 | owo `text-box`; `search` icon at 12,49 when empty |
| New network button (+) | 172,44 | 20 x 18 | |
| Network list inset | 8,66 | 184 x 118 | in shell |
| List content area | 11,69 | 170 x 112 | rows and group headers, see below |
| Scrollbar track | 184,68 | 6 x 114 | not in shell; `box` #6E6E6E, only when the list has rows |
| Column divider | 199,44 | 2 x 140 | in shell |
| Detail icon slot | 205,44 | 36 x 36 | `slot_36`; item at 207,46 drawn 32 x 32 |
| Detail status labels | 246,48 and 246,59 | | "Linked" / "Public"; `lock_detail` at 246,59 then text at 253,59 |
| Network name | 205,85 | | |
| Owner label | 205,95 | | color #6B6B6B |
| Detail divider | 205,107 | 107 x 2 | `detail_divider_107` |
| Stat rows | label 205, value right edge 312; y 112, 123, 134, 145 | | item: World, Inputs, Outputs, Rate. fluid/energy: 3 rows |
| Gauge trough (fluid/energy) | 205,146 | 107 x 13 | `fluid_trough_107x13` / `energy_trough_107x13` |
| Gauge fill (energy) | 206,147 | up to 105 x 11 | `energy_fill_105x11`, crop `region-width` |
| Gauge text | centered at 258, y 148 | | white with shadow |
| Link / Unlink button | 205,164 | 51 x 20 | |
| Edit button | 260,164 | 52 x 20 | |
| Footer divider | 8,189 | 304 x 2 | in shell |
| Footer labels | 8,195 / right edge 312, y 195 | | |
| Empty state slot | 91,92 | 18 x 18 | `slot_18`, item at 92,93 |
| Empty state text | centered at 100, y 118, 130, 140 | | white / #E0E0E0, shadow |
| Create Network button | 55,156 | 90 x 18 | |
| "No network selected" | centered at 258, y 96 and 106 | | color #6B6B6B |

**List rows and headers** (x = 11, width 170; first item at y = 69):

| Element | Offset from item origin | Size | Notes |
|---|---|---|---|
| Group header | step 13 | 170 x 12 | text on the list background, no sprite |
| Header chevron | 2,4 (open) / 3,3 (closed) | | `chevron_open` / `chevron_closed` |
| Header color swatch | 10,2 | 8 x 8 | `swatch_<dye>` |
| Header name | 22,2 | | white with shadow |
| Header count | right edge 166, y 2 | | #E0E0E0 with shadow |
| Header linked dot | after name + 4, y 4 | 4 x 4 | only when collapsed and holding the linked network |
| Network row | step 23 | 170 x 22 | `row_170` / `row_170_hover` |
| Selected row | -1,-1 | 172 x 24 | `row_170_selected` |
| Row icon | 3,3 | 16 x 16 | owo `item` |
| Row name | 22,3 | | #404040 |
| Row lock | after name + 3, y 4 | 5 x 6 | `lock` |
| Row subtitle | 22,12 | | #6B6B6B |
| Row rate | right edge 165, y 3 | | #6B6B6B |
| Row chip | right edge 166, y 3 | 38 x 10 | `chip_linked_input` / `chip_linked_output`; text at chip x+4, y+1 |

### Entity Portal - 320 x 234

Rows, headers, and the detail column work as above, but everything below the Allowed row is
26 px lower. Row rate is the trip cost; the chip is `chip_linked_input` or `chip_exit`.

| Element | Position | Size | Notes |
|---|---|---|---|
| Title label | 8,9 | | |
| Energy icon | 173,10 | 5 x 7 | `energy_zap` / `energy_zap_low` |
| Energy gauge trough | 182,6 | 130 x 14 | in shell |
| Energy gauge fill | 183,7 | up to 128 x 12 | `energy_fill_128x12`, crop `region-width` |
| Energy gauge text | centered at 247, y 9 | | white with shadow |
| Status icon | 8,28 | | `arrow_in_text`, `arrow_out_text`, or `warning` (7 x 7) |
| Status label | 17,28 (19,28 after `warning`) | | |
| Status right label | right edge 312, y 28 | | |
| Divider | 8,39 | | in shell |
| "Allowed" label | 8,49 | | #6B6B6B |
| Allowed track | 52,44 | 184 x 18 | in shell |
| Allowed active segment | 53,45 / 113,45 / 173,45 | 62 x 16 | `allowed_active` |
| Allowed faces | 3 px below segment top, centered with label | 8 x 8 | vanilla face texture + `face_dim` when inactive |
| Edit Types button | 240,44 | 72 x 18 | disabled when Players only |
| Divider | 8,65 | | in shell |
| Search box | 8,70 | 162 x 18 | |
| + button | 172,70 | 20 x 18 | |
| Destination list inset | 8,92 | 184 x 118 | in shell; content at 11,95, 170 x 112 |
| Scrollbar track | 184,94 | 6 x 114 | not in shell; `box` #6E6E6E, only when the list has rows |
| Column divider | 199,70 | 2 x 140 | in shell |
| Detail icon slot | 205,70 | 36 x 36 | `slot_36` |
| Detail status labels | 246,74 and 246,85 | | "Linked" / "Exit" / "Not linked" |
| Name, owner | 205,111 and 205,121 | | |
| Detail divider | 205,133 | 107 x 2 | `detail_divider_107` |
| Stat rows | y 138, 149, 160, 171 | | World, Exit, Entrances, Cost |
| Link / Unlink / Remove button | 205,190 | 51 x 20 | |
| Edit button | 260,190 | 52 x 20 | |
| Footer divider | 8,215 | | in shell |
| Footer labels | 8,221 / right edge 312 | | |
| Empty state | slot 91,118; text centered at 100, y 144, 156, 166; button 52,182, 96 x 18 | | |

### Universal Controller - 340 x 206

| Element | Position | Size | Notes |
|---|---|---|---|
| Title label | 8,9 | | |
| Channel count | right edge 332, y 9 | | #6B6B6B |
| Divider | 8,22 | 324 x 2 | in shell |
| Filter: All | 8,27 | 24 x 18 | owo `button`; selected: `chip_filter_selected_wide` at 7,26 |
| Filter: Items, Fluids, Energy | 35,27 / 58,27 / 81,27 | 20 x 18 | item icon at +2,+1; selected: `chip_filter_selected` at x-1,y-1 |
| Search box | 104,27 | 82 x 18 | |
| + button | 188,27 | 20 x 18 | |
| List inset | 8,49 | 200 x 130 | in shell; content at 11,52, 186 x 124 |
| Scrollbar track | 200,51 | 6 x 126 | not in shell; `box` #6E6E6E, only when the list has rows |
| "Channels" label | 214,31 | | #6B6B6B |
| Channel cards | 214,42 / 214,91 / 214,140 | 118 x 46 | in shell; hovered: `channel_card_hover` at x-1,y-1 |
| Footer divider | 8,187 | | in shell |
| Footer label | 8,193 | | |

**Inside each channel card** (offsets from the card's top-left):

| Element | Offset | Size | Notes |
|---|---|---|---|
| Resource icon | 3,3 | 16 x 16 | owo `item` |
| Channel label | 22,3 | | |
| Rate | right edge 114, y 3 | | |
| Network name | 22,12 | | mode text color, or "Not linked" in #6B6B6B |
| In/Out track | 3,25 | 52 x 16 | in shell |
| Active In / Out segment | 4,26 / 28,26 | 26 x 14 | `mini_input_active` / `mini_output_active` |
| Mini gauge trough | 58,29 | 36 x 8 | `mini_trough_36x8` (fluid/energy, linked only) |
| Mini gauge fill | 59,30 | up to 34 x 6 | `energy_fill_34x6`, or the fluid sprite in Java |
| Transfer order button | 98,24 | 18 x 18 | |

Rows in the unified list use `row_186*` sprites and add a color swatch (`swatch_small_<dye>`)
3 px after the name (and after the lock, if any), at y 4. Group headers show a half-size resource
icon (8 x 8) at 10,2 instead of a color swatch.

### Create Network dialog - 224 x 182

`create_network_typed.png` (universal) adds a Type row; everything from "Name" down moves 34 px
lower and the dialog is 216 tall. `new_destination.png` (portal) is 196 tall with a hint line.

| Element | Position | Size | Notes |
|---|---|---|---|
| Title label | 8,9 | | |
| Divider | 8,20 | 208 x 2 | in shell |
| Type label (typed only) | 8,26 | | |
| Type track (typed only) | 8,36 | 208 x 18 | in shell |
| Type active segment (typed only) | 9,37 / 77,37 / 145,37 | 70 x 16 | `type_active`; half-size icon + label |
| "Name" label | 8,26 | | |
| Name text box | 8,36 | 208 x 18 | |
| "Icon" label | 8,60 | | |
| Icon slots | 8 + i*19, 70 (i = 0..9) | 18 x 18 | in shell; item at +1,+1 |
| Selected icon frame | slot x-1, 69 | 20 x 20 | `slot_selected_frame` |
| Browse all items button | 198,70 | 18 x 18 | `search_button_idle` / `search_button` at 203,74 |
| "Color" label | 8,94 | | |
| Color swatches | 8 + i*13, 104 (dye order) | 11 x 11 | in shell |
| Selected color frame | swatch x-2, 102 | 15 x 15 | `swatch_selected_frame` |
| "Access" label | 8,124 | | |
| Access track | 8,134 | 124 x 18 | in shell |
| Access active segment | 9,135 (Public) / 70,135 (Private) | 61 x 16 | `access_active` |
| Access hint | 138,135 and 138,144 | | #6B6B6B |
| Hint line (new destination only) | arrow 8,159, text 17,159 | | `arrow_out_text`, output text color |
| Cancel button | 8,158 (new destination: 8,172) | 102 x 20 | |
| Create button | 114,158 (new destination: 114,172) | 102 x 20 | |

### Choose Icon dialog - 224 x 184

| Element | Position | Size | Notes |
|---|---|---|---|
| Title / "All items" | 8,9 / right edge 216, y 9 | | |
| Search box | 8,26 | 208 x 18 | |
| Item grid | 8,48, 11 x 5 cells | 18 x 18 cells | in shell; item at +1,+1 |
| Selected item frame | cell x-1, y-1 | 20 x 20 | `slot_selected_frame` |
| Hovered item | cell x+1, y+1 | 16 x 16 | `slot_hover` |
| Scrollbar track | 208,48 | 8 x 90 | in shell; thumb `scroll_thumb_8` |
| Match count | 8,143 | | |
| Back / confirm buttons | 8,158 / 114,158 | 102 x 20 | |

### Allowed Entity Types dialog - 224 x 148

| Element | Position | Size | Notes |
|---|---|---|---|
| Title | 8,9 | | |
| Search box | 8,26 | 208 x 18 | |
| Entity grid | 8,48, 11 x 3 cells | 18 x 18 cells | in shell; spawn egg / item at +1,+1 |
| Blocked type | cell +1,+1 and cell +11,+11 | | `slot_blocked`, then `cross_blocked` |
| Hovered type | cell +1,+1 | 16 x 16 | `slot_hover` |
| Scrollbar track | 208,48 | 8 x 54 | in shell |
| Allowed count | 8,107 | | |
| Allow All / Block All / Done | 8,120 / 78,120 / 148,120 | 66, 66, 68 x 20 | |

## Sprites (`widgets.png`)

Texture size 256 x 303. Use `texture-width="256" texture-height="303"` with the `u`, `v`,
and size below as `region-width` / `region-height`. Gauge fills are cropped by setting
`region-width` to the filled width.

| Sprite | u | v | Width | Height | Use |
|---|---|---|---|---|---|
| `access_active` | 156 | 198 | 61 | 16 | create dialog Public/Private segment |
| `allowed_active` | 92 | 198 | 62 | 16 | portal Allowed segment |
| `arrow_in_inactive` | 33 | 287 | 5 | 7 | Input arrow, inactive |
| `arrow_in_text` | 47 | 287 | 5 | 7 | Input arrow in the mode/status line |
| `arrow_in_white` | 250 | 277 | 6 | 8 | Input arrow on active toggle |
| `arrow_out_inactive` | 40 | 287 | 5 | 7 | Output arrow, inactive |
| `arrow_out_text` | 54 | 287 | 5 | 7 | Output arrow in the mode/status line |
| `arrow_out_white` | 0 | 287 | 6 | 8 | Output arrow on active toggle |
| `channel_card_hover` | 0 | 0 | 120 | 48 | hovered channel card; draw at card x-1,y-1 |
| `chevron_closed` | 21 | 297 | 3 | 5 | collapsed group |
| `chevron_open` | 46 | 297 | 5 | 3 | expanded group |
| `chip_exit` | 80 | 265 | 25 | 10 | "Exit" tag (portal) |
| `chip_filter_selected` | 200 | 174 | 22 | 20 | selected resource filter frame |
| `chip_filter_selected_wide` | 172 | 174 | 26 | 20 | selected "All" filter frame |
| `chip_linked_input` | 0 | 265 | 38 | 10 | "Linked" tag, Input mode (text drawn by a label) |
| `chip_linked_output` | 40 | 265 | 38 | 10 | "Linked" tag, Output mode |
| `cross_blocked` | 118 | 287 | 6 | 6 | blocked entity type cross; draw at slot x+11,y+11 |
| `detail_divider_107` | 53 | 297 | 107 | 2 | detail pane divider |
| `dot_linked_input` | 34 | 297 | 4 | 4 | collapsed group holds the linked network (Input) |
| `dot_linked_output` | 40 | 297 | 4 | 4 | collapsed group holds the linked network (Output) |
| `dropdown_chevron` | 26 | 297 | 6 | 4 | dropdown arrow on buttons |
| `energy_fill_105x11` | 130 | 251 | 105 | 11 | detail pane gauge fill (energy controller) |
| `energy_fill_128x12` | 0 | 251 | 128 | 12 | portal header gauge fill; crop width = 128 * stored / capacity |
| `energy_fill_34x6` | 82 | 287 | 34 | 6 | universal channel mini gauge fill |
| `energy_trough_107x13` | 0 | 236 | 107 | 13 | detail pane gauge trough (energy) |
| `energy_zap` | 68 | 287 | 5 | 7 | portal energy icon |
| `energy_zap_low` | 75 | 287 | 5 | 7 | portal energy icon, not enough energy |
| `face_dim` | 80 | 277 | 8 | 8 | drawn over inactive Allowed faces |
| `fluid_trough_107x13` | 109 | 236 | 107 | 13 | detail pane gauge trough (fluid); fluid sprite drawn in code |
| `lock` | 0 | 297 | 5 | 6 | private network, list row |
| `lock_detail` | 7 | 297 | 5 | 6 | private network, detail pane |
| `lock_inactive` | 14 | 297 | 5 | 6 | Private segment, inactive |
| `mini_input_active` | 187 | 218 | 26 | 14 | channel In segment |
| `mini_output_active` | 215 | 218 | 26 | 14 | channel Out segment |
| `mini_trough_36x8` | 0 | 277 | 36 | 8 | universal channel mini gauge trough |
| `mode_input_active` | 0 | 218 | 52 | 16 | mode toggle Input segment |
| `mode_output_active` | 54 | 218 | 52 | 16 | mode toggle Output segment |
| `order_fill_first` | 38 | 277 | 12 | 8 | transfer order icon |
| `order_fill_first_disabled` | 66 | 277 | 12 | 8 | transfer order icon, disabled |
| `order_fill_first_hover` | 52 | 277 | 12 | 8 | transfer order icon, hovered |
| `order_nearest_first` | 107 | 265 | 12 | 10 | transfer order icon |
| `order_nearest_first_disabled` | 135 | 265 | 12 | 10 | transfer order icon, disabled |
| `order_nearest_first_hover` | 121 | 265 | 12 | 10 | transfer order icon, hovered |
| `order_random` | 149 | 265 | 10 | 10 | transfer order icon |
| `order_random_disabled` | 173 | 265 | 10 | 10 | transfer order icon, disabled |
| `order_random_hover` | 161 | 265 | 10 | 10 | transfer order icon, hovered |
| `order_round_robin` | 185 | 265 | 12 | 9 | transfer order icon |
| `order_round_robin_disabled` | 213 | 265 | 12 | 9 | transfer order icon, disabled |
| `order_round_robin_hover` | 199 | 265 | 12 | 9 | transfer order icon, hovered |
| `row_170` | 0 | 150 | 170 | 22 | network row, controllers and portal |
| `row_170_hover` | 0 | 174 | 170 | 22 | hovered row, controllers and portal |
| `row_170_selected` | 0 | 76 | 172 | 24 | selected row with white frame, controllers and portal; draw at row x-1,y-1 |
| `row_186` | 0 | 102 | 186 | 22 | network row, universal list |
| `row_186_hover` | 0 | 126 | 186 | 22 | hovered row, universal list |
| `row_186_selected` | 0 | 50 | 188 | 24 | selected row with white frame, universal list; draw at row x-1,y-1 |
| `scroll_thumb_6` | 154 | 218 | 6 | 16 | list scrollbar thumb; stretch middle rows |
| `scroll_thumb_6_full` | 162 | 218 | 6 | 16 | scrollbar thumb when nothing scrolls |
| `scroll_thumb_8` | 144 | 218 | 8 | 16 | dialog grid scrollbar thumb |
| `search` | 61 | 287 | 5 | 7 | search box placeholder icon |
| `search_button` | 8 | 287 | 6 | 8 | browse-all-items button icon (hovered) |
| `search_button_idle` | 16 | 287 | 6 | 8 | browse-all-items button icon |
| `slot_18` | 0 | 198 | 18 | 18 | item slot |
| `slot_36` | 122 | 0 | 36 | 36 | detail icon slot (item drawn at 2x) |
| `slot_blocked` | 126 | 218 | 16 | 16 | blocked entity type dim |
| `slot_hover` | 108 | 218 | 16 | 16 | hovered slot highlight |
| `slot_selected_frame` | 224 | 174 | 20 | 20 | white frame around a selected slot; draw at slot x-1,y-1 |
| `swatch_black` | 240 | 277 | 8 | 8 | group header color |
| `swatch_blue` | 200 | 277 | 8 | 8 | group header color |
| `swatch_brown` | 210 | 277 | 8 | 8 | group header color |
| `swatch_cyan` | 180 | 277 | 8 | 8 | group header color |
| `swatch_gray` | 160 | 277 | 8 | 8 | group header color |
| `swatch_green` | 220 | 277 | 8 | 8 | group header color |
| `swatch_light_blue` | 120 | 277 | 8 | 8 | group header color |
| `swatch_light_gray` | 170 | 277 | 8 | 8 | group header color |
| `swatch_lime` | 140 | 277 | 8 | 8 | group header color |
| `swatch_magenta` | 110 | 277 | 8 | 8 | group header color |
| `swatch_orange` | 100 | 277 | 8 | 8 | group header color |
| `swatch_pink` | 150 | 277 | 8 | 8 | group header color |
| `swatch_purple` | 190 | 277 | 8 | 8 | group header color |
| `swatch_red` | 230 | 277 | 8 | 8 | group header color |
| `swatch_selected_frame` | 170 | 218 | 15 | 15 | selected color frame; draw at swatch x-2,y-2 |
| `swatch_small_black` | 246 | 287 | 6 | 6 | row color (universal list) |
| `swatch_small_blue` | 214 | 287 | 6 | 6 | row color (universal list) |
| `swatch_small_brown` | 222 | 287 | 6 | 6 | row color (universal list) |
| `swatch_small_cyan` | 198 | 287 | 6 | 6 | row color (universal list) |
| `swatch_small_gray` | 182 | 287 | 6 | 6 | row color (universal list) |
| `swatch_small_green` | 230 | 287 | 6 | 6 | row color (universal list) |
| `swatch_small_light_blue` | 150 | 287 | 6 | 6 | row color (universal list) |
| `swatch_small_light_gray` | 190 | 287 | 6 | 6 | row color (universal list) |
| `swatch_small_lime` | 166 | 287 | 6 | 6 | row color (universal list) |
| `swatch_small_magenta` | 142 | 287 | 6 | 6 | row color (universal list) |
| `swatch_small_orange` | 134 | 287 | 6 | 6 | row color (universal list) |
| `swatch_small_pink` | 174 | 287 | 6 | 6 | row color (universal list) |
| `swatch_small_purple` | 206 | 287 | 6 | 6 | row color (universal list) |
| `swatch_small_red` | 238 | 287 | 6 | 6 | row color (universal list) |
| `swatch_small_white` | 126 | 287 | 6 | 6 | row color (universal list) |
| `swatch_small_yellow` | 158 | 287 | 6 | 6 | row color (universal list) |
| `swatch_white` | 90 | 277 | 8 | 8 | group header color |
| `swatch_yellow` | 130 | 277 | 8 | 8 | group header color |
| `type_active` | 20 | 198 | 70 | 16 | create dialog Type segment (universal) |
| `warning` | 24 | 287 | 7 | 7 | not enough energy warning |
