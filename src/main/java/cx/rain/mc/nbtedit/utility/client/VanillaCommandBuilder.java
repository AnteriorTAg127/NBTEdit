package cx.rain.mc.nbtedit.utility.client;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns the difference between the NBT that was displayed and the NBT the user edited into vanilla
 * commands. The output is intentionally free of client-only classes so the command generation can be
 * verified against a real server.
 */
public final class VanillaCommandBuilder {
    /**
     * Upper bound of a single serverbound command packet, see {@code FriendlyByteBuf#writeUtf}.
     */
    public static final int MAX_COMMAND_LENGTH = 32000;

    private VanillaCommandBuilder() {
    }

    /**
     * @param target a {@code /data} target, for example {@code block 1 2 3} or {@code entity <uuid>}.
     * @return the commands that turn {@code original} into {@code edited}, in the order they have to be sent,
     * or {@code null} if the resulting merge command would be too long for a single command packet.
     */
    public static @Nullable List<String> buildDiffCommands(String target, CompoundTag original, CompoundTag edited) {
        var commands = new ArrayList<String>();
        for (var path : collectRemovals(original, edited)) {
            commands.add("data remove " + target + ' ' + path);
        }

        if (!edited.isEmpty() && needsMerge(original, edited)) {
            var snbt = edited.toString();
            if (snbt.length() > MAX_COMMAND_LENGTH) {
                return null;
            }

            commands.add("data merge " + target + ' ' + snbt);
        }

        return commands;
    }

    /**
     * @return the command that replaces the main hand item, or {@code null} if the tag has no usable item id.
     */
    public static @Nullable String buildItemCommand(CompoundTag itemTag) {
        var id = itemTag.getStringOr("id", "");
        if (id.isEmpty() || Identifier.tryParse(id) == null) {
            return null;
        }

        var count = Mth.clamp(itemTag.getIntOr("count", 1), 1, 99);
        var item = new StringBuilder(id);
        var assignments = new ArrayList<String>();

        // A removed component is stored as a "!<component>" key holding an empty value, see DataComponentPatch.
        var components = itemTag.getCompoundOrEmpty("components");
        for (var key : components.keySet()) {
            if (key.startsWith("!")) {
                assignments.add(key);
                continue;
            }

            var value = components.get(key);
            if (value != null) {
                assignments.add(key + '=' + value.toString());
            }
        }

        if (!assignments.isEmpty()) {
            item.append('[').append(String.join(",", assignments)).append(']');
        }

        return "item replace entity @s weapon.mainhand with " + item + ' ' + count;
    }

    /**
     * @return whether the merge command has anything to write, so that a no-op merge cannot spam the chat.
     */
    static boolean needsMerge(CompoundTag original, CompoundTag edited) {
        for (var key : edited.keySet()) {
            var editedChild = edited.get(key);
            if (editedChild == null) {
                continue;
            }

            var originalChild = original.get(key);
            if (originalChild == null) {
                return true;
            }

            if (editedChild instanceof CompoundTag editedCompound && originalChild instanceof CompoundTag originalCompound) {
                if (needsMerge(originalCompound, editedCompound)) {
                    return true;
                }
            } else if (!editedChild.equals(originalChild)) {
                return true;
            }
        }

        return false;
    }

    /**
     * @return the paths of the keys that exist in the original data but not in the edited data anymore.
     */
    static List<String> collectRemovals(CompoundTag original, CompoundTag edited) {
        var out = new ArrayList<String>();
        collectRemovals("", original, edited, out);
        return out;
    }

    private static void collectRemovals(String prefix, CompoundTag original, CompoundTag edited, List<String> out) {
        for (var key : original.keySet()) {
            var child = original.get(key);
            if (child == null) {
                continue;
            }

            var path = prefix.isEmpty() ? quoteKey(key) : prefix + '.' + quoteKey(key);
            var editedChild = edited.get(key);
            if (editedChild == null) {
                out.add(path);
                continue;
            }

            if (child instanceof CompoundTag originalCompound && editedChild instanceof CompoundTag editedCompound) {
                collectRemovals(path, originalCompound, editedCompound, out);
            }
        }
    }

    /**
     * Quotes an NBT path segment if it contains characters that are not allowed in an unquoted name,
     * see {@code NbtPathArgument#isAllowedInUnquotedName}.
     */
    static String quoteKey(String key) {
        var quote = key.isEmpty();
        for (var i = 0; i < key.length() && !quote; i++) {
            quote = switch (key.charAt(i)) {
                case ' ', '"', '\'', '[', ']', '.', '{', '}' -> true;
                default -> false;
            };
        }

        if (!quote) {
            return key;
        }

        return '"' + key.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }
}
