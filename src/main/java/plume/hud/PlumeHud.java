package plume.hud;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class PlumeHud implements ClientModInitializer {
    private boolean visible = true;
    private boolean showTarget = false;
    private final Clicks left = new Clicks();
    private final Clicks right = new Clicks();

    /** Liczy kliknięcia z ostatniej sekundy. */
    private static class Clicks {
        private final ArrayDeque<Long> times = new ArrayDeque<>();
        private boolean wasDown;

        int update(boolean down) {
            long now = System.currentTimeMillis();
            if (down && !wasDown) times.add(now);
            wasDown = down;
            while (!times.isEmpty() && now - times.peekFirst() > 1000) times.removeFirst();
            return times.size();
        }
    }

    @Override
    public void onInitializeClient() {
        KeyBinding toggle = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.plumehud.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "category.plumehud"));
        KeyBinding target = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "Plume: podgląd przeciwnika", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, "category.plumehud"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggle.wasPressed()) visible = !visible;
            while (target.wasPressed()) showTarget = !showTarget;
        });
        HudRenderCallback.EVENT.register((context, tickCounter) -> render(context));
    }

    private void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!visible || mc.player == null || mc.options.hudHidden || mc.getDebugHud().shouldShowDebugHud()) return;

        int ping = 0;
        if (mc.getNetworkHandler() != null) {
            PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            if (entry != null) ping = entry.getLatency();
        }
        text(ctx, mc, "FPS: " + mc.getCurrentFps() + "  Ping: " + ping + " ms", 6, 6);
        text(ctx, mc, "XYZ: " + mc.player.getBlockX() + " " + mc.player.getBlockY() + " " + mc.player.getBlockZ(), 6, 18);

        key(ctx, mc, "W", 28, 32, 20, mc.options.forwardKey.isPressed());
        key(ctx, mc, "A", 6, 54, 20, mc.options.leftKey.isPressed());
        key(ctx, mc, "S", 28, 54, 20, mc.options.backKey.isPressed());
        key(ctx, mc, "D", 50, 54, 20, mc.options.rightKey.isPressed());
        boolean lmb = mc.options.attackKey.isPressed();
        boolean rmb = mc.options.useKey.isPressed();
        key(ctx, mc, left.update(lmb) + " CPS", 6, 76, 31, lmb);
        key(ctx, mc, right.update(rmb) + " CPS", 39, 76, 31, rmb);
        key(ctx, mc, "SPACJA", 6, 98, 64, mc.options.jumpKey.isPressed());

        // własne serca, pancerz i totemy
        text(ctx, mc, health(mc.player) + "  Pancerz: " + mc.player.getArmor()
                + "  Totemy: " + mc.player.getInventory().count(Items.TOTEM_OF_UNDYING), 6, 122);

        // set od hełmu do butów + przedmiot w ręce i w drugiej ręce
        List<ItemStack> items = armor(mc.player);
        items.add(mc.player.getMainHandStack());
        items.add(mc.player.getOffHandStack());
        int y = 136;
        for (ItemStack stack : items) {
            if (stack.isEmpty() || !stack.isDamageable()) continue;
            item(ctx, mc, stack, 6, y);
            y += 18;
        }

        // aktywne efekty z czasem
        for (StatusEffectInstance effect : mc.player.getStatusEffects()) {
            int seconds = effect.getDuration() / 20;
            String time = effect.isInfinite() ? "∞" : String.format("%d:%02d", seconds / 60, seconds % 60);
            text(ctx, mc, effect.getEffectType().value().getName().getString()
                    + " " + (effect.getAmplifier() + 1) + "  " + time, 6, y + 4);
            y += 12;
        }

        // gracz pod celownikiem (klawisz J), niewidzialnych nie pokazujemy
        if (showTarget && mc.targetedEntity instanceof PlayerEntity other && !other.isInvisible()) {
            int x = ctx.getScaledWindowWidth() / 2 - 60;
            text(ctx, mc, other.getName().getString(), x, 8);
            text(ctx, mc, health(other), x, 20);
            int column = x;
            for (ItemStack stack : armor(other)) {
                if (stack.isEmpty()) continue;
                ctx.drawItem(stack, column, 32);
                if (stack.isDamageable()) text(ctx, mc, percent(stack) + "%", column, 50);
                column += 30;
            }
        }
    }

    private static String health(LivingEntity entity) {
        // 2 punkty zdrowia = 1 serce
        String result = String.format("\u2764 %.1f/%.0f", entity.getHealth() / 2, entity.getMaxHealth() / 2);
        if (entity.getAbsorptionAmount() > 0) result += String.format(" (+%.1f)", entity.getAbsorptionAmount() / 2);
        return result;
    }

    private static List<ItemStack> armor(PlayerEntity player) {
        List<ItemStack> list = new ArrayList<>();
        player.getArmorItems().forEach(list::add);
        Collections.reverse(list); // gra podaje od butów
        return list;
    }

    private static int percent(ItemStack stack) {
        return 100 * (stack.getMaxDamage() - stack.getDamage()) / stack.getMaxDamage();
    }

    private void item(DrawContext ctx, MinecraftClient mc, ItemStack stack, int x, int y) {
        int p = percent(stack);
        int color = p > 50 ? 0xFF55FF55 : p > 20 ? 0xFFFFFF55 : 0xFFFF5555;
        ctx.drawItem(stack, x, y);
        ctx.drawTextWithShadow(mc.textRenderer,
                (stack.getMaxDamage() - stack.getDamage()) + " (" + p + "%)", x + 20, y + 4, color);
    }

    private void text(DrawContext ctx, MinecraftClient mc, String s, int x, int y) {
        ctx.drawTextWithShadow(mc.textRenderer, s, x, y, 0xFFFFFFFF);
    }

    private void key(DrawContext ctx, MinecraftClient mc, String label, int x, int y, int width, boolean down) {
        ctx.fill(x, y, x + width, y + 20, down ? 0xE07DD3FC : 0x800A0E16);
        ctx.drawCenteredTextWithShadow(mc.textRenderer, label, x + width / 2, y + 6, 0xFFFFFFFF);
    }
}
