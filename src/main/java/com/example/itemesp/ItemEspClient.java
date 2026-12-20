package com.example.itemesp;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.EnderChestBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.option.KeyBinding;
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
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.WorldChunk;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;

public class ItemEspClient implements ClientModInitializer {

    // =====================  SABIT AYARLAR  =====================
    private static final float BOX_HALF = 0.25f;       // kutu yaricapi
    private static final float NAME_SCALE = 0.025f;    // yazi boyutu
    private static final float LINE_WIDTH = 2.0f;      // cizgi kalinligi
    // ===========================================================

    // Ayar dosyalari: .minecraft/config/itemesp.properties  ve  itemesp-items.txt
    private static final String[] DEFAULT_IMPORTANT = {
            "diamond", "diamond_block", "emerald", "emerald_block",
            "netherite_ingot", "netherite_scrap", "netherite_block", "ancient_debris",
            "totem_of_undying", "elytra", "enchanted_golden_apple", "nether_star",
            "enchanted_book", "trident", "mace",
            "diamond_sword", "diamond_pickaxe", "diamond_axe", "diamond_shovel",
            "diamond_helmet", "diamond_chestplate", "diamond_leggings", "diamond_boots",
            "netherite_sword", "netherite_pickaxe", "netherite_axe", "netherite_shovel",
            "netherite_helmet", "netherite_chestplate", "netherite_leggings", "netherite_boots"
    };
    private static final String[] DEFAULT_JUNK = {
            "cobblestone", "cobbled_deepslate", "dirt", "gravel", "andesite", "diorite",
            "granite", "tuff", "netherrack", "rotten_flesh", "stone"
    };

    // Renk sirasi: 0 degerli, 1 siradan, 2 uncommon, 3 rare, 4 epic, 5 sandik, 6 ender, 7 varil, 8 shulker
    private static final String[] COLOR_KEYS = {
            "important", "common", "uncommon", "rare", "epic", "chest", "enderchest", "barrel", "shulker"};
    private static final int[] COLOR_DEFAULT = {
            0xFF7700, 0xAAAAAA, 0x55FF55, 0x4D94FF, 0xCC4DFF, 0xFFA633, 0x9940F2, 0xBF8040, 0xFF66CC};
    private static final int[] colors = COLOR_DEFAULT.clone();

    private static Set<Item> importantItems = new HashSet<>();
    private static Set<Item> junkItems = new HashSet<>();

    private static boolean enabled = true;      // Alt + *
    private static boolean showNames = true;    // Alt + Z
    private static boolean showTracers = true;  // Alt + X
    private static int filterMode = 0;          // Alt + C
    private static boolean showChests = true;   // Alt + V
    private static boolean showOutline = true;  // Alt + B
    private static int maxDistance = 64;        // Alt + Yukari/Asagi ok
    private static int boxAlpha = 18;           // kutu dolgu yogunlugu % (Alt + Sol/Sag ok)

    private static final String[] FILTER_NAMES = {
            "KAPALI (hepsi gorunur)", "SADECE DEGERLILER", "COP ESYALARI GIZLE"};

    private static final boolean[] keyDown = new boolean[11];
    private static KeyBinding toggleKey; // yedek aç/kapat tusu (F8, Kontroller menusunden degisir)

    private record Label(Text text, int color, float dx, float dy, float dz, float dist) {}

    @Override
    public void onInitializeClient() {
        loadConfig();
        loadItems();
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.itemesp.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F8, "category.itemesp"));
        ClientTickEvents.END_CLIENT_TICK.register(ItemEspClient::handleKeys);
        WorldRenderEvents.LAST.register(ItemEspClient::render);
    }

    // ---------------------------------------------------------------- AYAR DOSYALARI
    private static Path configFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("itemesp.properties");
    }

    private static Path itemsFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("itemesp-items.txt");
    }

    private static void loadConfig() {
        Properties p = new Properties();
        Path f = configFile();
        if (Files.exists(f)) {
            try (Reader r = Files.newBufferedReader(f)) {
                p.load(r);
            } catch (Exception ignored) {
            }
        }
        enabled = Boolean.parseBoolean(p.getProperty("enabled", "true"));
        showNames = Boolean.parseBoolean(p.getProperty("showNames", "true"));
        showTracers = Boolean.parseBoolean(p.getProperty("showTracers", "true"));
        showChests = Boolean.parseBoolean(p.getProperty("showChests", "true"));
        showOutline = Boolean.parseBoolean(p.getProperty("showOutline", "true"));
        filterMode = clamp(parseInt(p.getProperty("filterMode"), 0), 0, 2);
        maxDistance = clamp(parseInt(p.getProperty("maxDistance"), 64), 16, 128);
        boxAlpha = clamp(parseInt(p.getProperty("boxAlpha"), 18), 0, 100);
        for (int i = 0; i < COLOR_KEYS.length; i++) {
            colors[i] = parseHex(p.getProperty("color." + COLOR_KEYS[i]), COLOR_DEFAULT[i]);
        }
        saveConfig(); // eksik anahtarlar dosyaya yazilsin
    }

    private static void saveConfig() {
        Properties p = new Properties();
        p.setProperty("enabled", String.valueOf(enabled));
        p.setProperty("showNames", String.valueOf(showNames));
        p.setProperty("showTracers", String.valueOf(showTracers));
        p.setProperty("showChests", String.valueOf(showChests));
        p.setProperty("showOutline", String.valueOf(showOutline));
        p.setProperty("filterMode", String.valueOf(filterMode));
        p.setProperty("maxDistance", String.valueOf(maxDistance));
        p.setProperty("boxAlpha", String.valueOf(boxAlpha));
        for (int i = 0; i < COLOR_KEYS.length; i++) {
            p.setProperty("color." + COLOR_KEYS[i], String.format("%06X", colors[i] & 0xFFFFFF));
        }
        try (Writer w = Files.newBufferedWriter(configFile())) {
            p.store(w, "Item ESP ayarlari. Renkler RRGGBB hex (ornek FF8019). Oyunda Alt+R ile yeniden yuklenir.");
        } catch (Exception ignored) {
        }
    }

    /** itemesp-items.txt dosyasini okur. Geriye bilgi mesaji doner. */
    private static String loadItems() {
        Path f = itemsFile();
        if (!Files.exists(f)) writeDefaultItems(f);

        Set<Item> imp = new HashSet<>();
        Set<Item> jnk = new HashSet<>();
        Set<Item> current = null;
        int bad = 0;
        try {
            for (String raw : Files.readAllLines(f)) {
                String line = raw.replace("\uFEFF", "").trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                if (line.equalsIgnoreCase("[important]")) { current = imp; continue; }
                if (line.equalsIgnoreCase("[junk]")) { current = jnk; continue; }
                if (current == null) continue;

                Identifier id = Identifier.tryParse(line.toLowerCase());
                Optional<Item> item = id == null ? Optional.empty() : Registries.ITEM.getOrEmpty(id);
                if (item.isPresent()) current.add(item.get()); else bad++;
            }
        } catch (IOException e) {
            return "Esya listesi okunamadi";
        }
        importantItems = imp;
        junkItems = jnk;
        return imp.size() + " degerli, " + jnk.size() + " cop esya" + (bad > 0 ? " (" + bad + " taninmayan satir)" : "");
    }

    private static void writeDefaultItems(Path f) {
        StringBuilder sb = new StringBuilder();
        sb.append("# Item ESP esya listesi. Her satira bir esya yaz (ornek: diamond veya minecraft:diamond).\n");
        sb.append("# '#' ile baslayan satirlar yorumdur. Degistirince oyunda Alt + R'ye bas.\n\n");
        sb.append("[important]\n");
        for (String s : DEFAULT_IMPORTANT) sb.append(s).append('\n');
        sb.append("\n[junk]\n");
        for (String s : DEFAULT_JUNK) sb.append(s).append('\n');
        try {
            Files.writeString(f, sb.toString());
        } catch (IOException ignored) {
        }
    }

    private static int parseInt(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; }
    }

    private static int parseHex(String s, int def) {
        try { return Integer.parseInt(s.trim().replace("#", ""), 16) & 0xFFFFFF; } catch (Exception e) { return def; }
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    private static float[] rgb(int idx) {
        int c = colors[idx];
        return new float[]{((c >> 16) & 0xFF) / 255f, ((c >> 8) & 0xFF) / 255f, (c & 0xFF) / 255f};
    }

    // ---------------------------------------------------------------- TUSLAR
    private static void handleKeys(MinecraftClient client) {
        if (client.getWindow() == null) return;
        while (toggleKey.wasPressed()) toggle(0, client);
        long w = client.getWindow().getHandle();

        boolean alt = InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_LEFT_ALT)
                || InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_RIGHT_ALT);
        boolean can = alt && client.currentScreen == null;

        boolean[] now = new boolean[11];
        // Turkce klavyede * = GLFW_KEY_MINUS konumundaki tus; numpad * da calisir
        now[0] = can && (InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_MINUS)
                || InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_KP_MULTIPLY));
        now[1] = can && InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_Z);
        now[2] = can && InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_X);
        now[3] = can && InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_C);
        now[4] = can && InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_V);
        now[5] = can && InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_B);
        now[6] = can && InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_UP);
        now[7] = can && InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_DOWN);
        now[8] = can && InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_R);
        now[9] = can && InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_LEFT);
        now[10] = can && InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_RIGHT);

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
            case 5 -> { showOutline = !showOutline; msg = "Cerceve: " + onOff(showOutline); }
            case 6 -> { maxDistance = clamp(maxDistance + 8, 16, 128); msg = "Menzil: " + maxDistance + " blok"; }
            case 7 -> { maxDistance = clamp(maxDistance - 8, 16, 128); msg = "Menzil: " + maxDistance + " blok"; }
            case 9 -> { boxAlpha = clamp(boxAlpha - 5, 0, 100); msg = "Kutu yogunlugu: %" + boxAlpha; }
            case 10 -> { boxAlpha = clamp(boxAlpha + 5, 0, 100); msg = "Kutu yogunlugu: %" + boxAlpha; }
            default -> {
                loadConfig();
                msg = "Ayarlar yuklendi: " + loadItems();
            }
        }
        saveConfig();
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

        double maxSq = (double) maxDistance * maxDistance;
        float[] importantColor = rgb(0);

        // ---------- ESYALAR ----------
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof ItemEntity item)) continue;
            if (item.squaredDistanceTo(mc.player) > maxSq) continue;

            ItemStack stack = item.getStack();
            Item type = stack.getItem();
            boolean important = importantItems.contains(type);

            if (filterMode == 1 && !important) continue;
            if (filterMode == 2 && junkItems.contains(type)) continue;

            Vec3d p = item.getLerpedPos(tickDelta);
            float cx = (float) (p.x - cam.x);
            float cy = (float) (p.y - cam.y) + 0.25f;
            float cz = (float) (p.z - cam.z);

            float[] c = important ? importantColor : colorFor(stack.getRarity());
            float half = important ? BOX_HALF * 1.6f : BOX_HALF;
            float fill = boxAlpha / 100f;
            float a = important ? Math.min(1.0f, fill + 0.12f) : fill;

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
                Text name = Text.literal(important ? "[!] " : "").append(stack.getName());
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
            int r = maxDistance / 16 + 1;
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
                        boxes.add(new float[]{x1, y1, z1, x2, y2, z2, col[0], col[1], col[2], boxAlpha / 100f});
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
        if (be instanceof EnderChestBlockEntity) return rgb(6);
        if (be instanceof ChestBlockEntity) return rgb(5);
        if (be instanceof BarrelBlockEntity) return rgb(7);
        if (be instanceof ShulkerBoxBlockEntity) return rgb(8);
        return null;
    }

    private static float[] colorFor(Rarity rarity) {
        return switch (rarity) {
            case UNCOMMON -> rgb(2);
            case RARE     -> rgb(3);
            case EPIC     -> rgb(4);
            default       -> rgb(1);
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
