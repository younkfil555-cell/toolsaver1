package com.toolsaver;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

public class ToolSaver implements ClientModInitializer {
    // تنشال الأداة إذا بقى لها هذا العدد من الاستخدامات أو أقل
    private static final int MIN_DURABILITY = 10;

    public static boolean enabled = true;
    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("toolsaver.txt");

    // الأدوات اللي شلناها مرة، ما نشيلها ثاني إلا بعد التصليح
    private final List<Removed> removed = new ArrayList<>();

    private static final class Removed {
        final ItemStack identity; // الأداة بدون قيمة الضرر
        int damage;

        Removed(ItemStack stack) {
            identity = withoutDamage(stack);
            damage = stack.getDamageValue();
        }

        boolean sameTool(ItemStack stack) {
            return !stack.isEmpty() && stack.is(identity.getItem())
                    && ItemStack.isSameItemSameComponents(identity, withoutDamage(stack));
        }
    }

    public static void setEnabled(boolean value) {
        enabled = value;
        try {
            Files.writeString(CONFIG, Boolean.toString(value));
        } catch (IOException e) {
            System.err.println("[ToolSaver] could not save config: " + e);
        }
    }

    @Override
    public void onInitializeClient() {
        try {
            if (Files.exists(CONFIG)) enabled = !Files.readString(CONFIG).trim().equals("false");
        } catch (IOException e) {
            System.err.println("[ToolSaver] could not read config: " + e);
        }
        ClientTickEvents.START_CLIENT_TICK.register(this::check);
    }

    private void check(Minecraft client) {
        LocalPlayer player = client.player;
        if (!enabled || player == null || client.gameMode == null || player.isSpectator()) return;
        // لا تتدخل وأنت فاتح صندوق أو غيره
        if (player.containerMenu != player.inventoryMenu) return;

        Inventory inventory = player.getInventory();
        int selected = inventory.getSelectedSlot();
        if (!removed.isEmpty() && player.inventoryMenu.getCarried().isEmpty()) updateRemoved(inventory);

        ItemStack held = inventory.getItem(selected);
        if (!isAlmostBroken(held)) return;
        // رجّعتها بنفسك بعد ما شلناها؟ خلها بيدك
        for (Removed r : removed) {
            if (r.damage == held.getDamageValue() && r.sameTool(held)) return;
        }

        int target = findTarget(inventory, selected);
        if (target == -1) {
            warn(player, "⚠ أداتك بتنكسر وما فيه مكان تنشال له!", client);
            return;
        }

        // خانات الشريط السفلي 0-8 رقمها في القائمة 36-44
        int menuSlot = target < 9 ? 36 + target : target;
        removed.add(new Removed(held)); // قبل النقل
        client.gameMode.handleContainerInput(
                player.inventoryMenu.containerId, menuSlot, selected, ContainerInput.SWAP, player);

        player.sendOverlayMessage(red("⚠ أداتك قربت تنكسر! شلتها من يدك"));
        player.playSound(SoundEvents.NOTE_BLOCK_BASS.value(), 1.0F, 0.7F);
    }

    // يتابع استهلاك الأداة، وينساها إذا تصلحت
    private void updateRemoved(Inventory inventory) {
        removed.removeIf(r -> {
            int usedDamage = -1;
            boolean repaired = false;
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                ItemStack stack = inventory.getItem(i);
                if (!r.sameTool(stack)) continue;
                int damage = stack.getDamageValue();
                if (damage == r.damage) return false; // ما تغيرت
                if (!isAlmostBroken(stack)) repaired = true;
                else if (damage > r.damage && damage - r.damage <= 5) usedDamage = damage;
            }
            if (usedDamage != -1) {
                r.damage = usedDamage; // استخدمتها بعد ما رجّعتها
                return false;
            }
            return repaired;
        });
    }

    private static ItemStack withoutDamage(ItemStack stack) {
        ItemStack copy = stack.copy();
        copy.setDamageValue(0);
        return copy;
    }

    private long lastWarning = 0;

    // تحذير بدون تكرار الصوت كل لحظة
    private void warn(LocalPlayer player, String text, Minecraft client) {
        long now = System.currentTimeMillis();
        if (now - lastWarning < 1500) return;
        lastWarning = now;
        player.sendOverlayMessage(red(text));
        player.playSound(SoundEvents.NOTE_BLOCK_BASS.value(), 1.0F, 0.5F);
    }

    private static Component red(String text) {
        return Component.literal(text).withColor(0xFF5555);
    }

    private static boolean isAlmostBroken(ItemStack stack) {
        if (stack.isEmpty() || !stack.isDamageableItem()) return false;
        boolean isTool = stack.is(ItemTags.SWORDS) || stack.is(ItemTags.SHOVELS)
                || stack.is(ItemTags.AXES) || stack.is(ItemTags.PICKAXES) || stack.is(ItemTags.HOES);
        return isTool && stack.getMaxDamage() - stack.getDamageValue() <= MIN_DURABILITY;
    }

    private static int findTarget(Inventory inventory, int selected) {
        // 1) خانة فاضية داخل الشنطة
        for (int i = 9; i < 36; i++) if (inventory.getItem(i).isEmpty()) return i;
        // 2) خانة فاضية في الشريط السفلي
        for (int i = 0; i < 9; i++) if (i != selected && inventory.getItem(i).isEmpty()) return i;
        // 3) الشنطة مليانة: بدّلها مع غرض ثاني
        for (int i = 9; i < 36; i++) if (!isAlmostBroken(inventory.getItem(i))) return i;
        return -1;
    }
}
