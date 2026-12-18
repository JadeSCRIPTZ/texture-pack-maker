# Texture Pack Maker

Paint Minecraft textures **inside the game**, keep your work in **profiles**, and export a ready resource pack.
For **Minecraft 26.2**, **Fabric** (client side only).

## Install
1. Fabric Loader 0.19+ and [Fabric API](https://modrinth.com/mod/fabric-api) for 26.2 (Java 25).
2. Download `texturepackmaker-*.jar` from [Releases](../../releases) and put it in `mods/`.

## Open it
- **Texture Maker** button on the title screen and pause menu, or
- press **K** (rebindable: *Open Texture Pack Maker*).

It works from the title screen, no world needed.

## Using it
| Area | What it does |
|---|---|
| **Left** | Search, filters (All, Edited, Blocks, Items, Entity, GUI, Env, Other), thumbnail grid. Orange corner = edited. **Recolour** tints the open texture with the selected colour, **Reset** restores vanilla. |
| **Centre** | Pixel canvas. Left click paints, right click picks a colour, middle drag pans, mouse wheel zooms. Tools: Pencil, Erase, Pick, Fill, brush size, opacity, grid, undo/redo. Animated textures get a frame selector. |
| **Right: Color** | Saturation/value square, hue bar, HEX and RGB boxes, swatches from the texture, recent colours and presets (dyes and materials). |
| **Right: View** | Live 3x3 tiled preview, to spot seams. |
| **Right: Pack** | Pack name, description, pack format, zip export folder, icon from the open texture. |
| **Top** | Profile switcher, **Save**, **Import**, **Export** (.zip), **Apply** (writes the pack, enables it and reloads resources). |

Shortcuts: `B` pencil, `E` eraser, `I` picker, `F` fill, `G` grid, `Ctrl+Z` undo, `Ctrl+Y` / `Ctrl+Shift+Z` redo, `Ctrl+S` save.
Drag a **.png** onto the editor to replace the open texture. Drag a **.zip** (or pick one under Import) to import it as a new profile.

## Profiles and saving
Everything lives in `config/texturepackmaker/`:
```
state.json                       active profile
profiles/<id>/profile.json       name, description, format, recent colours, brush, opacity, grid, last texture
profiles/<id>/icon.png           optional pack icon
profiles/<id>/textures/...       only the textures you changed (plus their .mcmeta)
trash/                           deleted profiles end up here, nothing is erased
```
Changes autosave 1.5 s after you stop painting, and on switching texture, switching profile, closing the screen and quitting.
If a write fails you get a red message and the work stays in memory. Create, rename, duplicate, delete and switch are all in the profile manager (click the profile name, or **Import**). Importing never overwrites a profile, it always creates a new one.

## Export
- **Apply** writes the folder pack `resourcepacks/tpm_<profile>/`, enables it on top and reloads. A folder is used because Windows keeps enabled zips locked.
- **Export** writes `<profile>.zip` to the folder set in the Pack tab (default: `resourcepacks`).
- Packs get `pack.mcmeta` with `min_format`/`max_format` (88 for 26.2). Animation and GUI-scaling `.mcmeta` files are copied along with each texture, otherwise those textures would break.
- A pack folder or zip that this mod did not create is never overwritten.

## Not included (yet)
Sounds and language tabs, layers, animation preview and 3D preview are not implemented. Only `minecraft` namespace textures are listed, not textures from other mods. The code is split so they can be added: a right sidebar tab is one class implementing `SidePanel`.

## Build
`./gradlew build` makes `build/libs/texturepackmaker-<version>.jar` and runs the core checks (profiles, editing, export).
`xvfb-run ./gradlew runClientGameTest` launches the real client, paints with mouse input, applies the pack, switches profiles and takes screenshots (CI does this on every push).
