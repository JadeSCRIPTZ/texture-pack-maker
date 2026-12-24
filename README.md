# Texture Pack Maker

Paint Minecraft textures **inside the game**, keep your work in **profiles**, and export a ready resource pack.
For **Minecraft 26.2**, **Fabric** (client side only).

## Install
1. Fabric Loader 0.19+ and [Fabric API](https://modrinth.com/mod/fabric-api) for 26.2 (Java 25).
2. Download `texturepackmaker-*.jar` from [Releases](../../releases) and put it in `mods/`.

## Open it
- **Texture Maker** button on the title screen and pause menu, or press **K** (rebindable).
- Aim at a block or mob (or hold an item) and press **J** to edit it. It opens the exact texture of the face you look at (top, side or bottom) and lists related textures in the search box so you can jump to the other faces. If no exact texture exists, the closest matches are listed.
- Both keys are in **Options > Controls > Key Binds > Texture Pack Maker**, where you can set them to anything you like.

It also works from the title screen, no world needed.

## Using it
| Area | What it does |
|---|---|
| **Top bar** | Profile switcher (dropdown), breadcrumb of the open texture, **Save**, **Import**, **Export** (.zip), **Apply** (writes the pack, enables it, reloads). `?` shows all shortcuts. |
| **Left** | Search, category chips, thumbnail grid with a hover preview card. **Tint** recolours the open texture with the selected colour, **Reset** restores vanilla (asks first). |
| **Tool rail** | Pencil, Eraser, Eyedropper, Fill, Line, Rectangle, Filled rectangle. The square at the bottom is the current colour. |
| **Canvas** | Undo/Redo, flip horizontally/vertically, rotate 90 degrees, grid, and **show original** (hold `O`). Zoom with the wheel or the pill in the corner, middle drag pans, right click picks a colour. Animated textures get a frame selector. The status bar shows the pixel under the mouse. |
| **Right: Color** | HSV picker, HEX and RGB fields, brush size and opacity, swatches from the texture, recent colours and presets (dyes and materials). |
| **Right: View** | Tiled 3x3 preview to spot seams, and original next to yours. |
| **Right: Pack** | Pack name, description, pack format, zip folder, icon from the open texture, Zip and Apply. |

Shortcuts: `B` `E` `I` `F` `L` `R` (`Shift+R` filled) tools, `H` / `V` flip, `T` rotate, `G` grid, hold `O` original, `Ctrl+Z` undo, `Ctrl+Y` redo, `Ctrl+S` save, `F1` help.
Drag a **.png** onto the editor to replace the open texture. Drag a **.zip** (or use Import) to bring it in as a new profile.

## Profiles and saving
Everything lives in `config/texturepackmaker/`:
```
state.json                       active profile
profiles/<id>/profile.json       name, description, format, recent colours, brush, opacity, grid, last texture
profiles/<id>/icon.png           optional pack icon
profiles/<id>/textures/...       only the textures you changed (plus their .mcmeta)
trash/                           deleted profiles end up here, nothing is erased
```
Changes autosave 1.5 s after you stop painting, and when you switch texture or profile, close the screen or quit.
If a write fails you get a red notification and the work stays in memory. Create, rename, duplicate, delete and switch are in the profile manager (profile dropdown, then *Manage and import*). Importing always creates a new profile and never overwrites one.

## Export
- **Apply** writes the folder pack `resourcepacks/tpm_<profile>/`, enables it on top and reloads. A folder is used because Windows keeps enabled zips locked.
- **Zip** writes `<profile>.zip` to the folder set in the Pack tab (default: `resourcepacks`).
- Packs get `pack.mcmeta` with `min_format`/`max_format` (88 for 26.2). Animation and GUI-scaling `.mcmeta` files are copied with each texture, otherwise those textures would break.
- A pack folder or zip that this mod did not create is never overwritten.

## Not included (yet)
Layers, selections, a 3D or in-world live preview, sound and language editing, and translations of the interface. Only `minecraft` namespace textures are listed. The UI is built from small parts (`Ui`, `TextField`, `SidePanel`), so a new right-sidebar tab is one class.

## Build
`./gradlew build` makes `build/libs/texturepackmaker-<version>.jar` and runs the core checks (profiles, editing tools, export, texture guessing).
`xvfb-run ./gradlew runClientGameTest` launches the real client, paints with mouse input, uses every tool, applies the pack, switches profiles and takes screenshots. CI does this on every push.
