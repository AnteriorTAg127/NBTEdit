package cx.rain.mc.nbtedit.utility.client;

import cx.rain.mc.nbtedit.gui.EditorScreen;
import cx.rain.mc.nbtedit.utility.ModConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.UUID;

/**
 * Client-only fallback: when the server does not have NBTEdit installed, an operator can still edit
 * NBT by using the vanilla {@code /data} command (and {@code /item} for the held item stack) and
 * listening for the data the server dumps back into the chat.
 */
public final class VanillaCommandBackend {
    /**
     * How long (in client ticks) we wait for the server to dump the requested data.
     */
    private static final int REQUEST_TIMEOUT = 100;

    private enum Kind {
        BLOCK,
        ENTITY,
        ITEM
    }

    private static final class Pending {
        private final Kind kind;
        private final @Nullable BlockPos pos;
        private final @Nullable UUID uuid;
        private final boolean readOnly;
        private int age;

        private Pending(Kind kind, @Nullable BlockPos pos, @Nullable UUID uuid, boolean readOnly) {
            this.kind = kind;
            this.pos = pos;
            this.uuid = uuid;
            this.readOnly = readOnly;
        }
    }

    private static @Nullable Pending pending;

    private VanillaCommandBackend() {
    }

    public static boolean isAvailable() {
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        if (player == null || minecraft.level == null || minecraft.getConnection() == null) {
            return false;
        }

        return player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
    }

    public static void tick() {
        if (pending != null && ++pending.age > REQUEST_TIMEOUT) {
            pending = null;
        }
    }

    public static void requestEdit() {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }

        if (!isAvailable()) {
            message(ModConstants.MESSAGE_VANILLA_NEED_OPERATOR, ChatFormatting.RED);
            return;
        }

        var target = RayTraceHelper.pickTarget();
        if (target == null) {
            return;
        }

        if (target.getType() == HitResult.Type.MISS) {
            // Looking at nothing: same behaviour as the packet path, edit the item in the main hand.
            requestItem();
            return;
        }

        if (target instanceof BlockHitResult blockHit) {
            requestBlock(blockHit.getBlockPos());
        } else if (target instanceof EntityHitResult entityHit) {
            requestEntity(entityHit.getEntity());
        } else {
            requestItem();
        }
    }

    private static void requestBlock(BlockPos pos) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }

        if (level.getBlockEntity(pos) == null) {
            message(ModConstants.MESSAGE_TARGET_IS_NOT_BLOCK_ENTITY, ChatFormatting.RED);
            return;
        }

        pending = new Pending(Kind.BLOCK, pos, null, false);
        sendCommand("data get block " + pos.getX() + " " + pos.getY() + " " + pos.getZ());
    }

    private static void requestEntity(Entity entity) {
        // The vanilla /data command refuses to modify player entities, so the editor has to be read only.
        pending = new Pending(Kind.ENTITY, null, entity.getUUID(), entity instanceof Player);
        sendCommand("data get entity " + entity.getUUID());
    }

    private static void requestItem() {
        var player = Minecraft.getInstance().player;
        if (player == null || player.getMainHandItem().isEmpty()) {
            message(ModConstants.MESSAGE_NOTHING_TO_EDIT, ChatFormatting.RED);
            return;
        }

        pending = new Pending(Kind.ITEM, null, null, false);
        sendCommand("data get entity @s SelectedItem");
    }

    /**
     * @return whether the message should be shown in the chat.
     */
    public static boolean allowGameMessage(Component message, boolean overlay) {
        if (overlay || !(message.getContents() instanceof TranslatableContents translatable)) {
            return true;
        }

        var key = translatable.getKey();
        if (!key.equals("commands.data.block.query") && !key.equals("commands.data.entity.query")) {
            return true;
        }

        var request = pending;
        if (request == null) {
            return true;
        }

        var args = translatable.getArgs();
        if (args.length == 0 || !(args[args.length - 1] instanceof Component data)) {
            return true;
        }

        pending = null;
        var snbt = data.getString();
        Minecraft.getInstance().execute(() -> openEditor(request, snbt));
        // The raw chat line is only our own request output, do not show it.
        return false;
    }

    private static void openEditor(Pending request, String snbt) {
        CompoundTag tag;
        try {
            tag = TagParser.parseCompoundFully(snbt);
        } catch (Exception e) {
            message(ModConstants.MESSAGE_VANILLA_DATA_UNREADABLE, ChatFormatting.RED);
            return;
        }

        var minecraft = Minecraft.getInstance();
        switch (request.kind) {
            case BLOCK -> {
                var pos = request.pos;
                if (pos == null) {
                    return;
                }

                minecraft.gui.setScreen(new EditorScreen(tag,
                    Component.translatable(ModConstants.GUI_TITLE_EDITOR_BLOCK_ENTITY, pos.getX(), pos.getY(), pos.getZ()),
                    edited -> applyTargetDiff("block " + pos.getX() + " " + pos.getY() + " " + pos.getZ(), tag, edited),
                    false));
            }
            case ENTITY -> {
                var uuid = request.uuid;
                if (uuid == null) {
                    return;
                }

                minecraft.gui.setScreen(new EditorScreen(tag,
                    Component.translatable(ModConstants.GUI_TITLE_EDITOR_ENTITY, uuid.toString()),
                    edited -> applyTargetDiff("entity " + uuid, tag, edited),
                    request.readOnly));
            }
            case ITEM -> minecraft.gui.setScreen(new EditorScreen(tag,
                Component.translatable(ModConstants.GUI_TITLE_EDITOR_ITEM_STACK, getItemId(tag)),
                VanillaCommandBackend::applyItem,
                false));
        }
    }

    private static String getItemId(CompoundTag tag) {
        var id = tag.getStringOr("id", "");
        return id.isEmpty() ? "minecraft:air" : id;
    }

    /**
     * Sends the commands that turn the displayed data into the edited data.
     */
    private static void applyTargetDiff(String target, CompoundTag original, CompoundTag edited) {
        var commands = VanillaCommandBuilder.buildDiffCommands(target, original, edited);
        if (commands == null) {
            message(ModConstants.MESSAGE_VANILLA_DATA_UNREADABLE, ChatFormatting.RED);
            return;
        }

        commands.forEach(VanillaCommandBackend::sendCommand);
    }

    private static void applyItem(CompoundTag edited) {
        var command = VanillaCommandBuilder.buildItemCommand(edited);
        if (command == null) {
            message(ModConstants.MESSAGE_VANILLA_DATA_UNREADABLE, ChatFormatting.RED);
            return;
        }

        sendCommand(command);

        var ignored = new ArrayList<String>();
        for (var key : edited.keySet()) {
            if (!key.equals("id") && !key.equals("count") && !key.equals("components")) {
                ignored.add(key);
            }
        }

        if (!ignored.isEmpty()) {
            message(Component.translatable(ModConstants.MESSAGE_VANILLA_ITEM_KEYS_IGNORED,
                String.join(", ", ignored)), ChatFormatting.YELLOW);
        }
    }

    private static void sendCommand(String command) {
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null) {
            return;
        }

        connection.sendCommand(command);
    }

    private static void message(String key, ChatFormatting color) {
        message(Component.translatable(key), color);
    }

    private static void message(Component message, ChatFormatting color) {
        var player = Minecraft.getInstance().player;
        if (player != null) {
            player.sendSystemMessage(message.copy().withStyle(color));
        }
    }
}
