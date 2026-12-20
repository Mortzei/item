package com.example.itemesp;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.EnderChestBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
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
    private static boolean showEnchants = true; // menuden acilir/kapanir
    private static int maxDistance = 64;        // Alt + Yukari/Asagi ok
    private static int boxAlpha = 18;           // kutu dolgu yogunlugu % (Alt + Sol/Sag ok)

    private static final String[] FILTER_NAMES = {
            "KAPALI (hepsi gorunur)", "SADECE DEGERLILER", "COP ESYALARI GIZLE"};

    // ---- TUS ATAMALARI (hepsi Alt + tus). -1 = atanmamis. Menuden degistirilir.
    private static final String[] KEY_IDS = {
            "toggle", "names", "tracers", "filter", "chests", "outline",
            "rangeUp", "rangeDown", "reload", "alphaDown", "alphaUp"};
    private static final String[] ACTION_NAMES = {
            "Ac/Kapat", "Isimler", "Tracer", "Filtre", "Sandik", "Cerceve",
            "Menzil +", "Menzil -", "Yenile", "Yogunluk -", "Yogunluk +"};
    // Turkce klavyede "-" tusu GLFW_KEY_SLASH konumundadir
    private static final int[] KEY_DEFAULT = {
            GLFW.GLFW_KEY_SLASH, GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_C,
            GLFW.GLFW_KEY_V, GLFW.GLFW_KEY_B, GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN,
            GLFW.GLFW_KEY_R, GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT};
    private static final int[] keyCodes = KEY_DEFAULT.clone();

    private static final boolean[] keyDown = new boolean[11];
    private static KeyBinding menuKey;   // mod menusunu acar (Sag Shift, Kontroller menusunden degisir)

    private static final int ENCH_COLOR = 0xFFD28CFF; // buyu yazisi rengi

    private record Label(Text text, List<Text> extra, int color, float dx, float dy, float dz, float dist) {}

    @Override
    public void onInitializeClient() {
        loadConfig();
        loadItems();
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.itemesp.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "category.itemesp"));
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
        showEnchants = Boolean.parseBoolean(p.getProperty("showEnchants", "true"));
        filterMode = clamp(parseInt(p.getProperty("filterMode"), 0), 0, 2);
        maxDistance = clamp(parseInt(p.getProperty("maxDistance"), 64), 16, 128);
        boxAlpha = clamp(parseInt(p.getProperty("boxAlpha"), 18), 0, 100);
        for (int i = 0; i < COLOR_KEYS.length; i++) {
            colors[i] = parseHex(p.getProperty("color." + COLOR_KEYS[i]), COLOR_DEFAULT[i]);
        }
        for (int i = 0; i < KEY_IDS.length; i++) {
            keyCodes[i] = parseInt(p.getProperty("key." + KEY_IDS[i]), KEY_DEFAULT[i]);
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
        p.setProperty("showEnchants", String.valueOf(showEnchants));
        p.setProperty("filterMode", String.valueOf(filterMode));
        p.setProperty("maxDistance", String.valueOf(maxDistance));
        p.setProperty("boxAlpha", String.valueOf(boxAlpha));
        for (int i = 0; i < COLOR_KEYS.length; i++) {
            p.setProperty("color." + COLOR_KEYS[i], String.format("%06X", colors[i] & 0xFFFFFF));
        }
        for (int i = 0; i < KEY_IDS.length; i++) {
            p.setProperty("key." + KEY_IDS[i], String.valueOf(keyCodes[i]));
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
        while (menuKey.wasPressed()) {
            if (client.currentScreen == null) client.setScreen(new EspScreen());
        }
        long w = client.getWindow().getHandle();

        boolean alt = InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_LEFT_ALT)
                || InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_RIGHT_ALT);
        boolean can = alt && client.currentScreen == null;

        boolean[] now = new boolean[11];
        for (int i = 0; i < now.length; i++) {
            now[i] = can && keyCodes[i] > 0 && InputUtil.isKeyPressed(w, keyCodes[i]);
        }
        // Ac/Kapat varsayilan tuştayken ingilizce klavye "-" ve numpad "-" de calissin
        if (can && keyCodes[0] == KEY_DEFAULT[0]) {
            now[0] = now[0] || InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_MINUS)
                    || InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_KP_SUBTRACT);
        }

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
                List<Text> extra = showEnchants ? enchantLines(stack) : List.of();
                name = name.copy().append(Text.literal(" [" + (int) dist + "m]"));
                int color = 0xFF000000
                        | ((int) (c[0] * 255) << 16) | ((int) (c[1] * 255) << 8) | (int) (c[2] * 255);
                labels.add(new Label(name, extra, color, cx, cy + 0.5f, cz, dist));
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
                        if (showNames) {
                            float cd = (float) Math.sqrt(ddx * ddx + ddy * ddy + ddz * ddz);
                            Text cn = Text.literal(be.getCachedState().getBlock().getName().getString()
                                    + " [" + (int) cd + "m]");
                            int cc = 0xFF000000 | ((int) (col[0] * 255) << 16)
                                    | ((int) (col[1] * 255) << 8) | (int) (col[2] * 255);
                            labels.add(new Label(cn, List.of(), cc,
                                    (float) (bp.getX() + 0.5 - cam.x), (float) (bp.getY() + 1.3 - cam.y),
                                    (float) (bp.getZ() + 0.5 - cam.z), cd));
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
            int total = lb.extra().size();
            float x = -tr.getWidth(lb.text()) / 2.0f;
            tr.draw(lb.text(), x, -10f * total, lb.color(), false, tm, consumers,
                    TextRenderer.TextLayerType.SEE_THROUGH, 0x66000000, 0xF000F0);
            for (int k = 0; k < total; k++) {
                Text line = lb.extra().get(k);
                float ex = -tr.getWidth(line) / 2.0f;
                tr.draw(line, ex, -10f * (total - 1 - k), ENCH_COLOR, false, tm, consumers,
                        TextRenderer.TextLayerType.SEE_THROUGH, 0x66000000, 0xF000F0);
            }
            matrices.pop();
        }
        if (consumers instanceof VertexConsumerProvider.Immediate imm) {
            imm.draw();
        }
    }

    // ---------------------------------------------------------------- YARDIMCILAR
    private static List<Text> enchantLines(ItemStack stack) {
        List<Text> out = new ArrayList<>();
        addEnchants(out, stack.get(DataComponentTypes.ENCHANTMENTS));
        addEnchants(out, stack.get(DataComponentTypes.STORED_ENCHANTMENTS)); // buyulu kitaplar
        return out;
    }

    private static void addEnchants(List<Text> out, ItemEnchantmentsComponent comp) {
        if (comp == null || comp.isEmpty()) return;
        for (Object2IntMap.Entry<RegistryEntry<Enchantment>> e : comp.getEnchantmentEntries()) {
            out.add(Text.literal(Enchantment.getName(e.getKey(), e.getIntValue()).getString()));
        }
    }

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

    // ---------------------------------------------------------------- MOD MENUSU (ADIM 1)
    private static class EspScreen extends Screen {
        private static final int BW = 150, BH = 20, GAP = 24;

        EspScreen() {
            super(Text.literal("Item ESP Ayarlari"));
        }

        @Override
        protected void init() {
            int left = this.width / 2 - BW - 4;
            int right = this.width / 2 + 4;
            int y = this.height / 2 - 80;

            // sol sutun: ac/kapat dugmeleri
            addToggle(left, y,           "Item ESP",    () -> enabled,      () -> enabled = !enabled);
            addToggle(left, y + GAP,     "Isimler",     () -> showNames,    () -> showNames = !showNames);
            addToggle(left, y + GAP * 2, "Tracer",      () -> showTracers,  () -> showTracers = !showTracers);
            addToggle(left, y + GAP * 3, "Sandik ESP",  () -> showChests,   () -> showChests = !showChests);
            addToggle(left, y + GAP * 4, "Cerceve",     () -> showOutline,  () -> showOutline = !showOutline);
            addToggle(left, y + GAP * 5, "Buyuler",     () -> showEnchants, () -> showEnchants = !showEnchants);

            // sag sutun: filtre + kaydiricilar
            this.addDrawableChild(ButtonWidget.builder(
                    Text.literal("Filtre: " + FILTER_NAMES[filterMode]), b -> {
                        filterMode = (filterMode + 1) % 3;
                        b.setMessage(Text.literal("Filtre: " + FILTER_NAMES[filterMode]));
                    }).dimensions(right, y, BW, BH).build());

            this.addDrawableChild(new SliderWidget(right, y + GAP, BW, BH,
                    Text.literal("Menzil: " + maxDistance + " blok"), (maxDistance - 16) / 112.0) {
                @Override
                protected void updateMessage() {
                    setMessage(Text.literal("Menzil: " + maxDistance + " blok"));
                }

                @Override
                protected void applyValue() {
                    maxDistance = clamp(16 + (int) Math.round(this.value * 112), 16, 128);
                }
            });

            this.addDrawableChild(new SliderWidget(right, y + GAP * 2, BW, BH,
                    Text.literal("Kutu yogunlugu: %" + boxAlpha), boxAlpha / 100.0) {
                @Override
                protected void updateMessage() {
                    setMessage(Text.literal("Kutu yogunlugu: %" + boxAlpha));
                }

                @Override
                protected void applyValue() {
                    boxAlpha = clamp((int) Math.round(this.value * 100), 0, 100);
                }
            });

            this.addDrawableChild(ButtonWidget.builder(Text.literal("Ayarlari yeniden yukle"), b -> {
                loadConfig();
                loadItems();
                this.clearAndInit();
            }).dimensions(right, y + GAP * 3, BW, BH).build());

            this.addDrawableChild(ButtonWidget.builder(Text.literal("Tus Atamalari..."), b ->
                    this.client.setScreen(new KeysScreen(this))
            ).dimensions(right, y + GAP * 4, BW, BH).build());

            this.addDrawableChild(ButtonWidget.builder(Text.literal("Renk Ayarlari..."), b ->
                    this.client.setScreen(new ColorsScreen(this))
            ).dimensions(right, y + GAP * 5, BW, BH).build());

            this.addDrawableChild(ButtonWidget.builder(Text.literal("Kapat"), b -> this.close())
                    .dimensions(this.width / 2 - 75, y + GAP * 6, 150, BH).build());
        }

        private void addToggle(int x, int y, String label,
                               java.util.function.BooleanSupplier get, Runnable flip) {
            this.addDrawableChild(ButtonWidget.builder(Text.literal(label + ": " + onOff(get.getAsBoolean())), b -> {
                flip.run();
                b.setMessage(Text.literal(label + ": " + onOff(get.getAsBoolean())));
            }).dimensions(x, y, BW, BH).build());
        }

        @Override
        public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
            super.render(ctx, mouseX, mouseY, delta);
            ctx.drawCenteredTextWithShadow(this.textRenderer, this.title,
                    this.width / 2, this.height / 2 - 105, 0xFFFFFF);
        }

        @Override
        public void removed() {
            saveConfig(); // menuden cikinca ayarlar dosyaya yazilir
        }

        @Override
        public boolean shouldPause() {
            return false;
        }
    }

    // ---------------------------------------------------------------- TUS ATAMA EKRANI (ADIM 2)
    private static class KeysScreen extends Screen {
        private static final int BW = 160, BH = 20, GAP = 24;
        private final Screen parent;
        private int listening = -1;
        private final ButtonWidget[] btns = new ButtonWidget[KEY_IDS.length];

        KeysScreen(Screen parent) {
            super(Text.literal("Tus Atamalari"));
            this.parent = parent;
        }

        private static String keyText(int code) {
            if (code <= 0) return "YOK";
            return "Alt + " + InputUtil.Type.KEYSYM.createFromCode(code).getLocalizedText().getString();
        }

        private Text label(int i) {
            return Text.literal(ACTION_NAMES[i] + ": " + (listening == i ? "> tusa bas <" : keyText(keyCodes[i])));
        }

        private void refresh() {
            for (int i = 0; i < btns.length; i++) btns[i].setMessage(label(i));
        }

        @Override
        protected void init() {
            int left = this.width / 2 - BW - 4;
            int right = this.width / 2 + 4;
            int top = this.height / 2 - 80;
            for (int i = 0; i < btns.length; i++) {
                final int idx = i;
                int x = (i % 2 == 0) ? left : right;
                int y = top + (i / 2) * GAP;
                btns[i] = ButtonWidget.builder(label(i), b -> {
                    listening = idx;
                    refresh();
                }).dimensions(x, y, BW, BH).build();
                this.addDrawableChild(btns[i]);
            }
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Geri"), b -> this.close())
                    .dimensions(this.width / 2 - 75, top + GAP * 6 + 6, 150, BH).build());
        }

        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if (listening >= 0) {
                if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                    listening = -1;                       // iptal
                } else if (keyCode == GLFW.GLFW_KEY_DELETE) {
                    keyCodes[listening] = -1;             // atamayi sil
                    listening = -1;
                } else if (keyCode == GLFW.GLFW_KEY_LEFT_ALT || keyCode == GLFW.GLFW_KEY_RIGHT_ALT) {
                    return true;                          // Alt zaten sabit tus, yoksay
                } else {
                    for (int j = 0; j < keyCodes.length; j++) {
                        if (j != listening && keyCodes[j] == keyCode) keyCodes[j] = -1; // cakisma
                    }
                    keyCodes[listening] = keyCode;
                    listening = -1;
                }
                refresh();
                return true;
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }

        @Override
        public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
            super.render(ctx, mouseX, mouseY, delta);
            ctx.drawCenteredTextWithShadow(this.textRenderer, this.title,
                    this.width / 2, this.height / 2 - 105, 0xFFFFFF);
            ctx.drawCenteredTextWithShadow(this.textRenderer,
                    Text.literal("Dugmeye tikla, sonra tusa bas  |  ESC: iptal  |  DELETE: atamayi sil"),
                    this.width / 2, this.height / 2 - 93, 0xAAAAAA);
        }

        @Override
        public void close() {
            this.client.setScreen(parent);
        }

        @Override
        public void removed() {
            saveConfig();
        }
    }

    // ---------------------------------------------------------------- RENK AYAR EKRANI (ADIM 3)
    private static class ColorsScreen extends Screen {
        private static final String[] NAMES = {
                "Degerli esya", "Siradan esya", "Uncommon", "Rare", "Epic",
                "Sandik", "Ender sandik", "Varil", "Shulker"};
        private static final int LW = 140, RW = 150, BH = 20, ROW = 20;
        private final Screen parent;
        private int sel = 0;

        ColorsScreen(Screen parent) {
            super(Text.literal("Renk Ayarlari"));
            this.parent = parent;
        }

        private int left() { return this.width / 2 - LW - 10; }
        private int right() { return this.width / 2 + 10; }
        private int top() { return this.height / 2 - 85; }

        private SliderWidget channelSlider(int x, int y, String name, int shift) {
            int val = (colors[sel] >> shift) & 0xFF;
            return new SliderWidget(x, y, RW, BH, Text.literal(name + ": " + val), val / 255.0) {
                @Override
                protected void updateMessage() {
                    setMessage(Text.literal(name + ": " + ((colors[sel] >> shift) & 0xFF)));
                }

                @Override
                protected void applyValue() {
                    int v = clamp((int) Math.round(this.value * 255), 0, 255);
                    colors[sel] = (colors[sel] & ~(0xFF << shift)) | (v << shift);
                }
            };
        }

        @Override
        protected void init() {
            int top = top();
            for (int i = 0; i < NAMES.length; i++) {
                final int idx = i;
                String label = (i == sel ? "> " : "") + NAMES[i];
                this.addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> {
                    sel = idx;
                    this.clearAndInit();
                }).dimensions(left(), top + i * ROW, LW, 18).build());
            }

            int x = right();
            this.addDrawableChild(channelSlider(x, top, "Kirmizi", 16));
            this.addDrawableChild(channelSlider(x, top + 22, "Yesil", 8));
            this.addDrawableChild(channelSlider(x, top + 44, "Mavi", 0));

            this.addDrawableChild(ButtonWidget.builder(Text.literal("Varsayilana don"), b -> {
                colors[sel] = COLOR_DEFAULT[sel];
                this.clearAndInit();
            }).dimensions(x, top + 128, RW, BH).build());

            this.addDrawableChild(ButtonWidget.builder(Text.literal("Geri"), b -> this.close())
                    .dimensions(x, top + 152, RW, BH).build());
        }

        @Override
        public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
            super.render(ctx, mouseX, mouseY, delta);
            int top = top();
            ctx.drawCenteredTextWithShadow(this.textRenderer, this.title,
                    this.width / 2, top - 22, 0xFFFFFF);

            // sol listede her rengin yanina kucuk renk karesi
            for (int i = 0; i < NAMES.length; i++) {
                int bx = left() + 4, by = top + i * ROW + 3;
                ctx.fill(bx, by, bx + 12, by + 12, 0xFF000000 | colors[i]);
            }

            // sagda buyuk onizleme + hex kodu
            int x = right();
            int py = top + 70;
            ctx.fill(x - 1, py - 1, x + RW + 1, py + 31, 0xFFFFFFFF);
            ctx.fill(x, py, x + RW, py + 30, 0xFF000000 | colors[sel]);
            ctx.drawCenteredTextWithShadow(this.textRenderer,
                    Text.literal(String.format("#%06X", colors[sel] & 0xFFFFFF)),
                    x + RW / 2, py + 40, 0xFFFFFF);
            ctx.drawCenteredTextWithShadow(this.textRenderer, Text.literal(NAMES[sel]),
                    x + RW / 2, py + 52, 0xAAAAAA);
        }

        @Override
        public void close() {
            this.client.setScreen(parent);
        }

        @Override
        public void removed() {
            saveConfig();
        }
    }
}
