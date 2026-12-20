package com.example.itemesp;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class ItemEspClient implements ClientModInitializer {

    // ---------- AYARLAR ----------
    private static final double MAX_DISTANCE = 64.0;   // kac blok uzaga kadar gostersin
    private static final float BOX_HALF = 0.25f;       // kutu yaricapi
    private static final float ALPHA = 0.45f;          // kutu seffafligi (0-1)
    private static final boolean SHOW_NAMES = true;    // esya isimlerini goster
    private static final float NAME_SCALE = 0.025f;    // yazi boyutu (buyutmek icin artir)
    // -----------------------------

    private static boolean enabled = true;
    private static boolean comboWasDown = false;

    @Override
    public void onInitializeClient() {
        // Alt + * ile ac/kapat
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.getWindow() == null) return;
            long w = client.getWindow().getHandle();

            boolean alt = InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_LEFT_ALT)
                    || InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_RIGHT_ALT);
            // Turkce klavyede * tusu = GLFW_KEY_MINUS konumundaki tus; numpad * da calisir
            boolean star = InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_MINUS)
                    || InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_KP_MULTIPLY);

            boolean combo = alt && star && client.currentScreen == null;
            if (combo && !comboWasDown) {
                enabled = !enabled;
                if (client.player != null) {
                    client.player.sendMessage(
                            Text.literal("Item ESP: " + (enabled ? "ACIK" : "KAPALI")), true);
                }
            }
            comboWasDown = combo;
        });

        WorldRenderEvents.LAST.register(ItemEspClient::render);
    }

    private static void render(WorldRenderContext ctx) {
        if (!enabled) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) return;

        MatrixStack matrices = ctx.matrixStack();
        if (matrices == null) return;

        float tickDelta = mc.getRenderTickCounter().getTickDelta(false);
        Vec3d cam = ctx.camera().getPos();
        Matrix4f matrix = matrices.peek().getPositionMatrix();

        // Gorunecek esyalari topla
        List<ItemEntity> items = new ArrayList<>();
        for (Entity e : mc.world.getEntities()) {
            if (e instanceof ItemEntity item
                    && item.squaredDistanceTo(mc.player) <= MAX_DISTANCE * MAX_DISTANCE) {
                items.add(item);
            }
        }
        if (items.isEmpty()) return;

        // ---------- KUTULAR ----------
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);

        BufferBuilder buf = Tessellator.getInstance()
                .begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        for (ItemEntity item : items) {
            Vec3d p = item.getLerpedPos(tickDelta);
            float cx = (float) (p.x - cam.x);
            float cy = (float) (p.y - cam.y) + 0.25f;
            float cz = (float) (p.z - cam.z);

            float[] c = colorFor(item.getStack().getRarity());
            addBox(buf, matrix,
                    cx - BOX_HALF, cy - BOX_HALF, cz - BOX_HALF,
                    cx + BOX_HALF, cy + BOX_HALF, cz + BOX_HALF,
                    c[0], c[1], c[2], ALPHA);
        }
        BufferRenderer.drawWithGlobalProgram(buf.end());

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();

        // ---------- ISIMLER ----------
        if (!SHOW_NAMES) return;
        VertexConsumerProvider consumers = ctx.consumers();
        if (consumers == null) return;

        TextRenderer tr = mc.textRenderer;
        for (ItemEntity item : items) {
            Vec3d p = item.getLerpedPos(tickDelta);
            double dx = p.x - cam.x, dy = p.y - cam.y, dz = p.z - cam.z;
            float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

            ItemStack stack = item.getStack();
            Text label = stack.getCount() > 1
                    ? stack.getName().copy().append(Text.literal(" x" + stack.getCount()))
                    : stack.getName();

            float[] c = colorFor(stack.getRarity());
            int color = 0xFF000000
                    | ((int) (c[0] * 255) << 16)
                    | ((int) (c[1] * 255) << 8)
                    | (int) (c[2] * 255);

            // uzaklastikca yazi okunur kalsin diye biraz buyut
            float s = NAME_SCALE * Math.max(1.0f, dist / 8.0f);

            matrices.push();
            matrices.translate(dx, dy + 0.75, dz);
            matrices.multiply(ctx.camera().getRotation());
            matrices.scale(-s, -s, s);

            Matrix4f tm = matrices.peek().getPositionMatrix();
            float x = -tr.getWidth(label) / 2.0f;
            tr.draw(label, x, 0, color, false, tm, consumers,
                    TextRenderer.TextLayerType.SEE_THROUGH, 0x66000000, 0xF000F0);
            matrices.pop();
        }

        if (consumers instanceof VertexConsumerProvider.Immediate imm) {
            imm.draw();
        }
    }

    private static float[] colorFor(Rarity rarity) {
        return switch (rarity) {
            case UNCOMMON -> new float[]{1.0f, 1.0f, 0.2f}; // sari
            case RARE     -> new float[]{0.2f, 0.9f, 1.0f}; // acik mavi
            case EPIC     -> new float[]{0.8f, 0.3f, 1.0f}; // mor
            default       -> new float[]{1.0f, 1.0f, 1.0f}; // beyaz
        };
    }

    private static void addBox(BufferBuilder b, Matrix4f m,
                               float x1, float y1, float z1,
                               float x2, float y2, float z2,
                               float r, float g, float bl, float a) {
        quad(b, m, x1,y1,z1, x2,y1,z1, x2,y1,z2, x1,y1,z2, r,g,bl,a); // alt
        quad(b, m, x1,y2,z1, x1,y2,z2, x2,y2,z2, x2,y2,z1, r,g,bl,a); // ust
        quad(b, m, x1,y1,z1, x1,y2,z1, x2,y2,z1, x2,y1,z1, r,g,bl,a); // kuzey
        quad(b, m, x1,y1,z2, x2,y1,z2, x2,y2,z2, x1,y2,z2, r,g,bl,a); // guney
        quad(b, m, x1,y1,z1, x1,y1,z2, x1,y2,z2, x1,y2,z1, r,g,bl,a); // bati
        quad(b, m, x2,y1,z1, x2,y2,z1, x2,y2,z2, x2,y1,z2, r,g,bl,a); // dogu
    }

    private static void quad(BufferBuilder b, Matrix4f m,
                             float ax, float ay, float az,
                             float bx, float by, float bz,
                             float cx, float cy, float cz,
                             float dx, float dy, float dz,
                             float r, float g, float bl, float a) {
        b.vertex(m, ax, ay, az).color(r, g, bl, a);
        b.vertex(m, bx, by, bz).color(r, g, bl, a);
        b.vertex(m, cx, cy, cz).color(r, g, bl, a);
        b.vertex(m, dx, dy, dz).color(r, g, bl, a);
    }
}
