# In-Game NBTEdit (Minecraft 26.2 / Fabric port)

An in-game editor for [NBT](https://minecraft.wiki/w/NBT_format) — for map making, debugging, or anything else.

This repository is a port of [qyl27/NBTEdit](https://github.com/qyl27/NBTEdit) to:

| Component     | Version      |
|---------------|--------------|
| Minecraft     | 26.2         |
| Fabric Loader | 0.20.1       |
| Fabric API    | 0.161.0+26.2 |
| Java          | 25+          |

The fork keeps the original GPL-3.0 license, see [LICENSE.txt](LICENSE.txt).

## Installation

- **Client: required.** The editor GUI, the key binding and the networking entrypoints are client side.
- **Server: optional.** See below for what changes when the server has the mod installed.

### Behavior matrix

| Server                  | Player          | What happens                                                                    |
|-------------------------|-----------------|---------------------------------------------------------------------------------|
| NBTEdit installed       | any             | The editor talks to the server mod, permissions are handled server side.        |
| Vanilla                 | OP (level ≥ 2)  | The client uses the vanilla `/data` and `/item` commands to read and write NBT.  |
| Vanilla                 | not OP          | Nothing is editable, the client only tells you that you need to be an operator.  |

Details of the operator fallback:

- The client asks the server for the data with `/data get block <x> <y> <z>`,
  `/data get entity <uuid>` or `/data get entity @s SelectedItem` and opens the editor with the SNBT
  the server dumps into the chat.
- Saving sends the difference back as `data remove <target> <path>` commands (for deleted keys) and a
  single `data merge <target> <snbt>` command (for added/changed keys); an item stack is written with
  `item replace entity @s weapon.mainhand with <item> <count>`.
- Vanilla refuses to modify player entities, so editing a player is read-only in this mode.
- Vanilla block entities/entities drop NBT keys they do not know about when they are loaded, so only
  keys the target actually understands survive a merge. This is a vanilla limitation, not a mod bug.
- Commands are limited to 32k characters each; a merge payload that would be longer is rejected with a
  message instead of being silently truncated.

## Usage

### Shortcuts

Press `N` (by default) to edit your target BlockEntity, Entity or ItemStack in main hand.

- `Ctrl` + `C` to Copy a node.
- `Ctrl` + `V` to Paste a node.
- `Ctrl` + `X` to Cut a node.
- `Ctrl` + `D` to Delete a node.

### Commands

These need the NBTEdit mod on the server as well.

- `/nbtedit me`
  Edit player themselves.

- `/nbtedit hand`
  Edit ItemStack in player's main hand.

- `/nbtedit <x> <y> <z>`
  Edit BlockEntity at x y z.

- `/nbtedit <entity selector>`
  Edit Entity with entity selector.

### Permissions

| Name           | Default Permission Level | Comment                                                                    |
|----------------|--------------------------|----------------------------------------------------------------------------|
| use            | 2                        | Open the editor to edit the NBT.                                           |
| read_only      | 1                        | Open the editor with view-only permission, saving is not available.        |
| edit_on_player | 4                        | Use the editor on player, some issues may be caused. USE AT YOUR OWN RISK! |

You may override the default permission levels in the config file, or with a permission manager like `LuckPerms` to
grant permission node `nbtedit.<Name>` to any player.

### Configuration

Path: `.minecraft/config/nbtedit.json`

```json5
{
  "debug": false,
  // Enable debug logs. Necessary if you are reporting bugs.
  "permissionsLevels": {
    // Override the default permission levels. Similar to vanilla, in the range of 0 ~ 4.
    "read_only": 1,
    "edit_on_player": 4,
    "use": 2
  }
}
```

## Building

Everything the build needs can live in one directory, e.g. a local `java/` folder next to your checkouts:

```sh
export JAVA_HOME=/path/to/java/jdk25
export GRADLE_USER_HOME=/path/to/java/gradle-home
./gradlew build
```

The mod jar ends up in `build/libs/nbtedit-<version>.jar`. It already bundles the optional
`fabric-permissions-api` dependency, so dropping it into `mods/` is enough.

A development server can be started with `./gradlew runServer` and a development client with
`./gradlew runClient` (both keep their worlds in `run/`).

## Origin

http://www.minecraftforum.net/forums/mapping-and-modding/minecraft-mods/1286750-in-game-nbtedit-edit-mob-spawners-attributes-in

Upstream repository: https://github.com/qyl27/NBTEdit

## Screenshots

![Screenshot #1](img/2.png)  
![Screenshot #2](img/3.png)

## Troubleshooting

- I was kicked while pressing save button, got `Payload may not be larger than 32767 bytes`:
  Minecraft have a maximum packet size limit, use
  with [Packet Fixer](https://www.curseforge.com/minecraft/mc-mods/packet-fixer)
  by [TonimatasDEV](https://github.com/TonimatasDEV)

## Bug report / Feature request

Go to the [issues page](https://github.com/AnteriorTAg127/NBTEdit/issues).

## License

GPL-3.0, see [LICENSE.txt](LICENSE.txt).
