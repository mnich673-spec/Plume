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
import net.minecraft.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;

public class PlumeHud implements ClientModInitializer {
    private boolean visible = true;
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
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggle.wasPressed()) visible = !visible;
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

        int y = 122;
        for (ItemStack stack : mc.player.getArmorItems()) {
            // kolejność w grze to buty → hełm, więc rysujemy od dołu
            if (!stack.isEmpty()) {
                int row = y + 54;
                ctx.drawItem(stack, 6, row);
                if (stack.isDamageable()) text(ctx, mc, String.valueOf(stack.getMaxDamage() - stack.getDamage()), 26, row + 4);
            }
            y -= 18;
        }
    }

    private void text(DrawContext ctx, MinecraftClient mc, String s, int x, int y) {
        ctx.drawTextWithShadow(mc.textRenderer, s, x, y, 0xFFFFFFFF);
    }

    private void key(DrawContext ctx, MinecraftClient mc, String label, int x, int y, int width, boolean down) {
        ctx.fill(x, y, x + width, y + 20, down ? 0xE07DD3FC : 0x800A0E16);
        ctx.drawCenteredTextWithShadow(mc.textRenderer, label, x + width / 2, y + 6, 0xFFFFFFFF);
    }
}
