package com.example.itemesp;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.EnderChestBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.WorldChunk;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class ItemEspClient implements ClientModInitializer {

    // =====================  AYARLAR  =====================
    private static final double MAX_DISTANCE = 64.0;   // kac blok uzaga kadar gostersin
    private static final float BOX_HALF = 0.25f;       // kutu yaricapi
    private static final float ALPHA = 0.40f;          // kutu seffafligi (0-1)
    private static final float NAME_SCALE = 0.025f;    // yazi boyutu
    private static final float LINE_WIDTH = 2.0f;      // cizgi kalinligi

    // Degerli esyalar (buyuk kutu + turuncu renk). Istedigini ekle/cikar.
    private static final Set<Item> IMPORTANT = Set.of(
            Items.DIAMOND, Items.DIAMOND_BLOCK, Items.EMERALD, Items.EMERALD_BLOCK,
            Items.NETHERITE_INGOT, Items.NETHERITE_SCRAP, Items.NETHERITE_BLOCK, Items.ANCIENT_DEBRIS,
            Items.TOTEM_OF_UNDYING, Items.ELYTRA, Items.ENCHANTED_GOLDEN_APPLE, Items.NETHER_STAR,
            Items.ENCHANTED_BOOK, Items.TRIDENT, Items.MACE,
            Items.DIAMOND_SWORD, Items.DIAMOND_PICKAXE, Items.DIAMOND_AXE, Items.DIAMOND_SHOVEL,
            Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS,
            Items.NETHERITE_SWORD, Items.NETHERITE_PICKAXE, Items.NETHERITE_AXE, Items.NETHERITE_SHOVEL,
            Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS
    );

    // Cop esyalar ("COP GIZLE" modunda gorunmez)
    private static final Set<Item> JUNK = Set.of(
            Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, Items.DIRT, Items.GRAVEL,
            Items.ANDESITE, Items.DIORITE, Items.GRANITE, Items.TUFF,
            Items.NETHERRACK, Items.ROTTEN_FLESH, Items.STONE
    );
    // =====================================================

    private static final float[] IMPORTANT_COLOR = {1.0f, 0.5f, 0.1f};

    private static boolean enabled = true;      // Alt + *
    private static boolean showNames = true;    // Alt + Z
    private static boolean showTracers = true;  // Alt + X
    private static int filterMode = 0;          // Alt + C  (0 kapali, 1 sadece degerli, 2 cop gizle)
    private static boolean showChests = true;   // Alt + V
    private static boolean showOutline = true;  // Alt + B

    private static final String[] FILTER_NAMES = {
            "KAPALI (hepsi gorunur)", "SADECE DEGERLILER", "COP ESYALARI GIZLE"};

    private static final boolean[] keyDown = new boolean[6];

    private record Label(Text text, int color, float dx, float dy, float dz, float dist) {}

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(ItemEspClient::handleKeys);
        WorldRenderEvents.LAST.register(ItemEspClient::render);
    }

    // ---------------------------------------------------------------- TUSLAR
    private static void handleKeys(MinecraftClient client) {
        if (client.getWindow() == null) return;
        long w = client.getWindow().getHandle();

        boolean alt = InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_LEFT_ALT)
                || InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_RIGHT_ALT);
        boolean can = alt && client.currentScreen == null;

        boolean[] now = new boolean[6];
        // Turkce klavyede * = GLFW_KEY_MINUS konumundaki tus; numpad * da calisir
        now[0] = can && (InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_MINUS)
                || InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_KP_MULTIPLY));
        now[1] = can && InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_Z);
        now[2] = can && InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_X);
        now[3] = can && InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_C);
        now[4] = can && InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_V);
        now[5] = can && InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_B);

        for (int i = 0; i < now.length; i++) {
            if (now[i] && !keyDown[i]) toggle(i, client);
            keyDown[i] = now[i];
        }
    }

    private static void toggle(int i, MinecraftClient client) {
        String msg;
        switch (i) {
            case 0 -> { enabled = !enabled; msg = "Item ESP: " + onOff(enabled); }
            case 1 -> { showNames = !showNames; msg = "Isimler: " + onOff(showNames); }
            case 2 -> { showTracers = !showTracers; msg = "Tracer cizgisi: " + onOff(showTracers); }
            case 3 -> { filterMode = (filterMode + 1) % 3; msg = "Filtre: " + FILTER_NAMES[filterMode]; }
            case 4 -> { showChests = !showChests; msg = "Sandik ESP: " + onOff(showChests); }
            default -> { showOutline = !showOutline; msg = "Cerceve: " + onOff(showOutline); }
        }
        if (client.player != null) {
            client.player.sendMessage(Text.literal(msg), true);
        }
    }

    private static String onOff(boolean b) { return b ? "ACIK" : "KAPALI"; }

    // ---------------------------------------------------------------- CIZIM
    private static void render(WorldRenderContext ctx) {
        if (!enabled) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) return;

        MatrixStack matrices = ctx.matrixStack();
        if (matrices == null) return;

        float tickDelta = mc.getRenderTickCounter().getTickDelta(false);
        Camera camera = ctx.camera();
        Vec3d cam = camera.getPos();
        Matrix4f matrix = matrices.peek().getPositionMatrix();

        List<float[]> boxes = new ArrayList<>();
        List<float[]> lines = new ArrayList<>();
        List<Label> labels = new ArrayList<>();

        // tracer baslangici: ekranin tam ortasi (bakis yonunde biraz onde)
        Vec3d look = Vec3d.fromPolar(camera.getPitch(), camera.getYaw());
        float sx = (float) (look.x * 0.5);
        float sy = (float) (look.y * 0.5);
        float sz = (float) (look.z * 0.5);

        double maxSq = MAX_DISTANCE * MAX_DISTANCE;

        // ---------- ESYALAR ----------
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof ItemEntity item)) continue;
            if (item.squaredDistanceTo(mc.player) > maxSq) continue;

            ItemStack stack = item.getStack();
            Item type = stack.getItem();
            boolean important = IMPORTANT.contains(type);

            if (filterMode == 1 && !important) continue;
            if (filterMode == 2 && JUNK.contains(type)) continue;

            Vec3d p = item.getLerpedPos(tickDelta);
            float cx = (float) (p.x - cam.x);
            float cy = (float) (p.y - cam.y) + 0.25f;
            float cz = (float) (p.z - cam.z);

            float[] c = important ? IMPORTANT_COLOR : colorFor(stack.getRarity());
            float half = important ? BOX_HALF * 1.6f : BOX_HALF;
            float a = important ? ALPHA + 0.15f : ALPHA;

            boxes.add(new float[]{cx - half, cy - half, cz - half, cx + half, cy + half, cz + half,
                    c[0], c[1], c[2], a});
            if (showOutline) {
                addOutline(lines, cx - half, cy - half, cz - half, cx + half, cy + half, cz + half,
                        c[0], c[1], c[2], 1.0f);
            }
            if (showTracers) {
                lines.add(new float[]{sx, sy, sz, cx, cy, cz, c[0], c[1], c[2], 0.9f});
            }
            if (showNames) {
                String s = (important ? "[!] " : "");
                Text name = Text.literal(s).append(stack.getName());
                if (stack.getCount() > 1) name = name.copy().append(Text.literal(" x" + stack.getCount()));
                float dist = mc.player.distanceTo(item);
                name = name.copy().append(Text.literal(" [" + (int) dist + "m]"));
                int color = 0xFF000000
                        | ((int) (c[0] * 255) << 16) | ((int) (c[1] * 255) << 8) | (int) (c[2] * 255);
                labels.add(new Label(name, color, cx, cy + 0.5f, cz, dist));
            }
        }

        // ---------- SANDIKLAR ----------
        if (showChests) {
            ChunkPos cp = mc.player.getChunkPos();
            int r = (int) (MAX_DISTANCE / 16) + 1;
            double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    WorldChunk chunk = mc.world.getChunkManager().getWorldChunk(cp.x + dx, cp.z + dz);
                    if (chunk == null) continue;
                    for (BlockEntity be : chunk.getBlockEntities().values()) {
                        float[] col = chestColor(be);
                        if (col == null) continue;
                        BlockPos bp = be.getPos();
                        double ddx = bp.getX() + 0.5 - px;
                        double ddy = bp.getY() + 0.5 - py;
                        double ddz = bp.getZ() + 0.5 - pz;
                        if (ddx * ddx + ddy * ddy + ddz * ddz > maxSq) continue;

                        float x1 = (float) (bp.getX() - cam.x) + 0.04f;
                        float y1 = (float) (bp.getY() - cam.y) + 0.04f;
                        float z1 = (float) (bp.getZ() - cam.z) + 0.04f;
                        float x2 = x1 + 0.92f, y2 = y1 + 0.92f, z2 = z1 + 0.92f;
                        boxes.add(new float[]{x1, y1, z1, x2, y2, z2, col[0], col[1], col[2], 0.28f});
                        if (showOutline) {
                            addOutline(lines, x1, y1, z1, x2, y2, z2, col[0], col[1], col[2], 1.0f);
                        }
                    }
                }
            }
        }

        if (boxes.isEmpty() && lines.isEmpty() && labels.isEmpty()) return;

        // ---------- KUTULAR + CIZGILER ----------
        RenderSystem.disableDepthTest();   // duvar arkasindan gorunsun
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);

        if (!boxes.isEmpty()) {
            BufferBuilder b = Tessellator.getInstance()
                    .begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
            for (float[] f : boxes) {
                addBox(b, matrix, f[0], f[1], f[2], f[3], f[4], f[5], f[6], f[7], f[8], f[9]);
            }
            BufferRenderer.drawWithGlobalProgram(b.end());
        }

        if (!lines.isEmpty()) {
            RenderSystem.lineWidth(LINE_WIDTH);
            BufferBuilder b = Tessellator.getInstance()
                    .begin(VertexFormat.DrawMode.DEBUG_LINES, VertexFormats.POSITION_COLOR);
            for (float[] l : lines) {
                b.vertex(matrix, l[0], l[1], l[2]).color(l[6], l[7], l[8], l[9]);
                b.vertex(matrix, l[3], l[4], l[5]).color(l[6], l[7], l[8], l[9]);
            }
            BufferRenderer.drawWithGlobalProgram(b.end());
            RenderSystem.lineWidth(1.0f);
        }

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();

        // ---------- ISIMLER ----------
        if (labels.isEmpty()) return;
        VertexConsumerProvider consumers = ctx.consumers();
        if (consumers == null) return;

        TextRenderer tr = mc.textRenderer;
        for (Label lb : labels) {
            float s = NAME_SCALE * Math.max(1.0f, lb.dist() / 8.0f);
            matrices.push();
            matrices.translate(lb.dx(), lb.dy(), lb.dz());
            matrices.multiply(camera.getRotation());
            matrices.scale(-s, -s, s);
            Matrix4f tm = matrices.peek().getPositionMatrix();
            float x = -tr.getWidth(lb.text()) / 2.0f;
            tr.draw(lb.text(), x, 0, lb.color(), false, tm, consumers,
                    TextRenderer.TextLayerType.SEE_THROUGH, 0x66000000, 0xF000F0);
            matrices.pop();
        }
        if (consumers instanceof VertexConsumerProvider.Immediate imm) {
            imm.draw();
        }
    }

    // ---------------------------------------------------------------- YARDIMCILAR
    private static float[] chestColor(BlockEntity be) {
        if (be instanceof EnderChestBlockEntity) return new float[]{0.6f, 0.25f, 0.95f}; // mor
        if (be instanceof ChestBlockEntity) return new float[]{1.0f, 0.65f, 0.2f};      // turuncu
        if (be instanceof BarrelBlockEntity) return new float[]{0.75f, 0.5f, 0.25f};    // kahve
        if (be instanceof ShulkerBoxBlockEntity) return new float[]{1.0f, 0.4f, 0.8f};  // pembe
        return null;
    }

    private static float[] colorFor(Rarity rarity) {
        return switch (rarity) {
            case UNCOMMON -> new float[]{1.0f, 1.0f, 0.2f}; // sari
            case RARE     -> new float[]{0.2f, 0.9f, 1.0f}; // acik mavi
            case EPIC     -> new float[]{0.8f, 0.3f, 1.0f}; // mor
            default       -> new float[]{1.0f, 1.0f, 1.0f}; // beyaz
        };
    }

    private static void addOutline(List<float[]> out,
                                   float x1, float y1, float z1, float x2, float y2, float z2,
                                   float r, float g, float b, float a) {
        // alt 4 kenar
        out.add(new float[]{x1,y1,z1, x2,y1,z1, r,g,b,a});
        out.add(new float[]{x2,y1,z1, x2,y1,z2, r,g,b,a});
        out.add(new float[]{x2,y1,z2, x1,y1,z2, r,g,b,a});
        out.add(new float[]{x1,y1,z2, x1,y1,z1, r,g,b,a});
        // ust 4 kenar
        out.add(new float[]{x1,y2,z1, x2,y2,z1, r,g,b,a});
        out.add(new float[]{x2,y2,z1, x2,y2,z2, r,g,b,a});
        out.add(new float[]{x2,y2,z2, x1,y2,z2, r,g,b,a});
        out.add(new float[]{x1,y2,z2, x1,y2,z1, r,g,b,a});
        // 4 dikey kenar
        out.add(new float[]{x1,y1,z1, x1,y2,z1, r,g,b,a});
        out.add(new float[]{x2,y1,z1, x2,y2,z1, r,g,b,a});
        out.add(new float[]{x2,y1,z2, x2,y2,z2, r,g,b,a});
        out.add(new float[]{x1,y1,z2, x1,y2,z2, r,g,b,a});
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
