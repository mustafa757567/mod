package dono;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayDeque;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DonoMod implements ClientModInitializer {
    /** Bu miktar ve ustu animasyon gosterir. */
    static final double MIN = 10_000_000;
    static final FontDescription FONT = new FontDescription.Resource(
            Identifier.fromNamespaceAndPath("donutdono", "big"));

    // Satir basindan eslesir: oyuncularin chat'e yazdigi sahte mesajlar tetiklemez.
    static final Pattern PAY = Pattern.compile(
            "^\\s*(\\.?\\w{1,16}) paid you \\$\\s*([\\d.,]+)\\s*([KMBT]?)\\.?\\s*$",
            Pattern.CASE_INSENSITIVE);

    record Dono(String name, double amount) {}

    private final ArrayDeque<Dono> queue = new ArrayDeque<>();
    private Dono current;
    private long start;
    private String lastMsg = "";
    private long lastAt;

    @Override
    public void onInitializeClient() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> onMessage(message.getString()));

        // Test: /dono 10m  /dono 50m  /dono 100m  (sunucuya gonderilmez)
        ClientSendMessageEvents.ALLOW_COMMAND.register(command -> {
            if (!command.startsWith("dono ")) return true;
            Matcher m = PAY.matcher("TestOyuncu paid you $" + command.substring(5).trim());
            if (m.matches()) add(m);
            return false;
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("donutdono", "alert"), this::render);
    }

    private void onMessage(String raw) {
        String text = raw.replaceAll("§.", "");
        Matcher m = PAY.matcher(text);
        if (!m.matches()) return;
        // Ayni mesaj hem chat'e hem action bar'a gelirse bir kez say.
        long now = System.currentTimeMillis();
        if (text.equals(lastMsg) && now - lastAt < 500) return;
        lastMsg = text;
        lastAt = now;
        add(m);
    }

    private void add(Matcher m) {
        double value;
        try {
            value = Double.parseDouble(m.group(2).replace(",", ""));
        } catch (NumberFormatException e) {
            return;
        }
        value *= switch (m.group(3).toUpperCase(Locale.ROOT)) {
            case "K" -> 1e3;
            case "M" -> 1e6;
            case "B" -> 1e9;
            case "T" -> 1e12;
            default -> 1;
        };
        if (value >= MIN) queue.add(new Dono(m.group(1), value));
    }

    private static String format(double v) {
        String[] units = {"M", "B", "T"};
        double n = v / 1e6;
        int i = 0;
        while (n >= 1000 && i < 2) { n /= 1000; i++; }
        return "$" + String.format(Locale.ROOT, "%.1f", n).replace(".0", "") + units[i];
    }

    // Seviyeler: 0 = altin (10M), 1 = aurora (50M), 2 = buz (100M), 3 = elmas (1B)
    private static final int[] MAIN = {0xFFD84A, 0x5CFFD0, 0xE6FBFF, 0xF4F8FF};
    private static final int[] ALT  = {0xFF9A00, 0xE944E0, 0x35B8FF, 0x7B8CFF};
    private static final int[] DEEP = {0x5A2E00, 0x2A0A55, 0x06355F, 0x0A0C2E};
    private static final String[] TITLE = {"ALTIN YAGMURU", "AURORA", "BUZ GIBI PARA", "GERCEKLIK KIRILDI"};

    private static int tier(double a) { return a >= 1e9 ? 3 : a >= 1e8 ? 2 : a >= 5e7 ? 1 : 0; }
    private static long duration(double a) { return 5000 + tier(a) * 900L; }

    private static int argb(float a, int rgb) {
        return (int) (255 * clamp(a)) << 24 | (rgb & 0xFFFFFF);
    }
    private static float clamp(float v) { return Math.max(0, Math.min(1, v)); }
    private static int mix(int a, int b, float t) {
        t = clamp(t);
        int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int gr = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | gr << 8 | bl;
    }
    /** Hedefi biraz asip geri oturan yumusatma. */
    private static float back(float p) {
        p = clamp(p) - 1;
        return 1 + 2.7f * p * p * p + 1.7f * p * p;
    }
    private static float rnd(int i) {
        double v = Math.sin(i * 12.9898) * 43758.5453;
        return (float) (v - Math.floor(v));
    }

    /** Disbukey cokgeni satir satir doldurur. */
    private static void poly(GuiGraphicsExtractor g, float[] xs, float[] ys, int color, int step) {
        if ((color >>> 24) < 8) return;
        float top = ys[0], bottom = ys[0];
        for (float y : ys) { top = Math.min(top, y); bottom = Math.max(bottom, y); }
        top = Math.max(top, -20);
        bottom = Math.min(bottom, g.guiHeight() * 2 + 20);
        for (int y = (int) top; y < bottom; y += step) {
            float cy = y + step / 2f, l = 1e9f, r = -1e9f;
            for (int i = 0; i < xs.length; i++) {
                int j = (i + 1) % xs.length;
                if ((ys[i] <= cy) == (ys[j] <= cy)) continue;
                float x = xs[i] + (cy - ys[i]) / (ys[j] - ys[i]) * (xs[j] - xs[i]);
                l = Math.min(l, x);
                r = Math.max(r, x);
            }
            if (r > l) g.fill(Math.round(l), y, Math.round(r), y + step, color);
        }
    }

    private static final float[][] CUBE = {
            {-1,-1,-1},{1,-1,-1},{1,1,-1},{-1,1,-1},{-1,-1,1},{1,-1,1},{1,1,1},{-1,1,1}};
    private static final int[][] CUBE_F = {
            {0,1,2,3},{5,4,7,6},{4,0,3,7},{1,5,6,2},{4,5,1,0},{3,2,6,7}};
    private static final float[][] GEM = {
            {0,-1.3f,0},{1,0,0},{0,0,1},{-1,0,0},{0,0,-1},{0,1.5f,0}};
    private static final int[][] GEM_F = {
            {0,1,2},{0,2,3},{0,3,4},{0,4,1},{5,2,1},{5,3,2},{5,4,3},{5,1,4}};

    /** Gercek 3D: donen kup veya elmas. */
    private static void solid(GuiGraphicsExtractor g, float[][] v, int[][] faces, float cx, float cy,
                              float size, float ry, float rx, int dark, int light, float a) {
        float[][] p = new float[v.length][3];
        for (int i = 0; i < v.length; i++) {
            float x = (float) (v[i][0] * Math.cos(ry) + v[i][2] * Math.sin(ry));
            float z = (float) (-v[i][0] * Math.sin(ry) + v[i][2] * Math.cos(ry));
            float y = (float) (v[i][1] * Math.cos(rx) - z * Math.sin(rx));
            z = (float) (v[i][1] * Math.sin(rx) + z * Math.cos(rx));
            float persp = 4 / (4 + z);
            p[i] = new float[]{cx + x * size * persp, cy + y * size * persp, z};
        }
        Integer[] order = new Integer[faces.length];
        for (int i = 0; i < order.length; i++) order[i] = i;
        java.util.Arrays.sort(order, (m, n) -> Float.compare(depth(p, faces[n]), depth(p, faces[m])));
        for (int k : order) {
            int[] f = faces[k];
            float[] xs = new float[f.length], ys = new float[f.length];
            for (int i = 0; i < f.length; i++) { xs[i] = p[f[i]][0]; ys[i] = p[f[i]][1]; }
            float shade = clamp(0.5f - depth(p, f) * 0.55f + (k % 3) * 0.12f);
            poly(g, xs, ys, argb(a, mix(dark, light, shade)), 1);
        }
    }
    private static float depth(float[][] p, int[] f) {
        float d = 0;
        for (int i : f) d += p[i][2];
        return d / f.length;
    }

    private static Component styled(String s) {
        return Component.literal(s).withStyle(Style.EMPTY.withFont(FONT));
    }

    /** Ortali, golgeli, puruzsuz yazi. */
    private static void label(GuiGraphicsExtractor g, String s, float cx, float cy, float scale,
                              int rgb, int edge, float a) {
        if (a < 0.04f || scale < 0.05f) return;
        Font font = Minecraft.getInstance().font;
        Component c = styled(s);
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(scale, scale);
        int x = -font.width(c) / 2;
        for (int d = 3; d >= 1; d--) {
            g.pose().pushMatrix();
            g.pose().translate(d * 0.25f, d * 0.3f);
            g.text(font, c, x, -4, argb(a, edge), false);
            g.pose().popMatrix();
        }
        g.text(font, c, x, -4, argb(a, rgb), false);
        g.pose().popMatrix();
    }

    /** Harf harf donerek dusen, kalinligi olan 3D miktar yazisi. */
    private void amount(GuiGraphicsExtractor g, String s, float cx, float cy, float scale,
                        int tier, long t, float a) {
        Font font = Minecraft.getInstance().font;
        float total = font.width(styled(s)) * scale;
        float x = cx - total / 2;
        for (int i = 0; i < s.length(); i++) {
            Component c = styled(String.valueOf(s.charAt(i)));
            float cw = font.width(c) * scale;
            float p = clamp((t - 150 - i * 110) / 550f);
            if (p > 0) {
                float e = back(p);
                float flip = (float) Math.cos((1 - p) * Math.PI * 2);       // Y ekseninde takla
                float idle = (float) Math.sin(t / 420.0 + i * 0.7);
                float sx = scale * (Math.abs(flip) < 0.08f ? 0.08f : flip);
                float sy = scale * (1 + 0.035f * idle);
                float px = x + cw / 2;
                float py = cy - (1 - e) * g.guiHeight() * 0.45f + idle * 2;

                // Kalinlik katmanlari
                for (int d = 14; d >= 1; d--)
                    glyph(g, c, px + d * scale * 0.09f, py + d * scale * 0.11f, sx, sy,
                            argb(a, mix(ALT[tier], DEEP[tier], d / 12f)));
                // Koyu kenar
                for (int k = 0; k < 8; k++)
                    glyph(g, c, px + (float) Math.cos(k * 0.785) * scale * 0.32f,
                            py + (float) Math.sin(k * 0.785) * scale * 0.32f, sx, sy, argb(a, DEEP[tier]));
                // On yuz: yukaridan asagiya renk gecisi
                int top = (int) (py - 7 * scale), bottom = (int) (py + 7 * scale);
                int bands = 9;
                for (int b = 0; b < bands; b++) {
                    int y0 = top + (bottom - top) * b / bands, y1 = top + (bottom - top) * (b + 1) / bands;
                    float f = b / (bands - 1f);
                    int col = f < 0.5f ? mix(0xFFFFFF, MAIN[tier], f * 2) : mix(MAIN[tier], ALT[tier], f * 2 - 1);
                    g.enableScissor((int) (px - cw), y0, (int) (px + cw), y1);
                    glyph(g, c, px, py, sx, sy, argb(a, col));
                    g.disableScissor();
                }
                // Uzerinden gecen parlama
                float shine = cx - total + ((t % 1800) / 900f) * total * 2;
                if (Math.abs(shine - px) < cw) {
                    g.enableScissor((int) (shine - scale), top, (int) (shine + scale), bottom);
                    glyph(g, c, px, py, sx, sy, argb(a, 0xFFFFFF));
                    g.disableScissor();
                }
            }
            x += cw;
        }
    }

    private static void glyph(GuiGraphicsExtractor g, Component c, float x, float y,
                              float sx, float sy, int color) {
        if ((color >>> 24) < 8) return;
        Font font = Minecraft.getInstance().font;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(sx, sy);
        g.text(font, c, -font.width(c) / 2, -4, color, false);
        g.pose().popMatrix();
    }

    private void render(GuiGraphicsExtractor g) {
        long now = System.currentTimeMillis();
        if (current != null && now - start > duration(current.amount())) current = null;
        if (current == null) {
            current = queue.poll();
            if (current == null) return;
            start = now;
            play(SoundEvents.PLAYER_LEVELUP, tier(current.amount()) >= 2 ? 0.7f : 1.0f);
        }

        long t = now - start;
        long len = duration(current.amount());
        int tier = tier(current.amount());
        float a = clamp(Math.min(t / 200f, (len - t) / 600f));
        if (a < 0.04f) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float unit = h / 270f;

        g.pose().pushMatrix();
        // Carpma anında ekran sarsintisi
        float shake = clamp(1 - Math.abs(t - 700) / 350f) * (2 + tier * 2) * unit;
        g.pose().translate((float) Math.sin(t / 17.0) * shake, (float) Math.cos(t / 13.0) * shake);

        // Arka plan karartma
        float dim = tier >= 2 ? 0.82f : 0.45f;
        g.fillGradient(-20, -20, w + 20, h + 20, argb(a * dim, DEEP[tier]), argb(a * dim * 0.6f, 0x000000));

        // Ince detaylar icin iki kat cozunurluk
        g.pose().pushMatrix();
        g.pose().scale(0.5f, 0.5f);
        float cx = w, cy = h * 0.72f;

        // Donen isik huzmeleri
        for (int i = 0; i < 12; i++) {
            double an = i * Math.PI / 6 + t / 2600.0;
            float r = w * 2.2f;
            poly(g, new float[]{cx, cx + (float) Math.cos(an - 0.09) * r, cx + (float) Math.cos(an + 0.09) * r},
                    new float[]{cy, cy + (float) Math.sin(an - 0.09) * r, cy + (float) Math.sin(an + 0.09) * r},
                    argb(a * 0.13f, MAIN[tier]), 3);
        }

        // Sok dalgasi
        float wave = (t - 650) / 700f;
        if (wave > 0 && wave < 1) {
            for (int i = 0; i < 160; i++) {
                double an = i * Math.PI / 80;
                int x = (int) (cx + Math.cos(an) * wave * w * 1.2);
                int y = (int) (cy + Math.sin(an) * wave * w * 0.55);
                g.fill(x - 3, y - 3, x + 3, y + 3, argb(a * (1 - wave), MAIN[tier]));
            }
        }

        // Havada donen 3D objeler
        for (int i = 0; i < 10 + tier * 4; i++) {
            float side = i % 2 == 0 ? rnd(i) * 0.3f : 1 - rnd(i) * 0.3f;
            float y = (rnd(i + 40) * 1.2f + t / 1000f * (0.05f + rnd(i + 7) * 0.12f)) % 1.2f - 0.1f;
            float size = (6 + rnd(i + 3) * 12) * unit;
            float spin = t / (300f + rnd(i) * 500) + i;
            if (tier == 0) {        // donen altin paralar
                float squash = (float) Math.abs(Math.cos(spin));
                float[] xs = new float[14], ys = new float[14];
                for (int layer = 1; layer >= 0; layer--) {
                    for (int k = 0; k < 14; k++) {
                        xs[k] = side * w * 2 + (float) Math.cos(k * 0.4488) * size * (0.15f + squash)
                                + layer * size * 0.25f;
                        ys[k] = y * h * 2 + (float) Math.sin(k * 0.4488) * size;
                    }
                    poly(g, xs, ys, argb(a, layer == 1 ? ALT[0] : MAIN[0]), 1);
                }
            } else {
                solid(g, tier == 3 ? GEM : CUBE, tier == 3 ? GEM_F : CUBE_F, side * w * 2, y * h * 2,
                        size, spin, spin * 0.6f, ALT[tier], MAIN[tier], a * 0.85f);
            }
        }

        // Ustte dev donen obje
        float grow = back((t - 300) / 700f);
        if (grow > 0) {
            solid(g, tier >= 2 ? GEM : CUBE, tier >= 2 ? GEM_F : CUBE_F, w, h * 0.34f,
                    (20 + tier * 5) * unit * grow, t / 650f, 0.45f, mix(DEEP[tier], ALT[tier], 0.5f),
                    MAIN[tier], a);
        }

        // 1B: kirilan cam parcalari
        if (tier == 3 && t < 1800) {
            float p = t / 1800f;
            for (int i = 0; i < 60; i++) {
                double an = rnd(i) * Math.PI * 2;
                float d = (0.1f + rnd(i + 9)) * p * w * 2.4f;
                float sx = cx + (float) Math.cos(an) * d, sy = h + (float) Math.sin(an) * d;
                float size = (10 + rnd(i + 5) * 45) * unit * (0.5f + p);
                double r = t / 200.0 + i;
                float[] xs = new float[3], ys = new float[3];
                for (int k = 0; k < 3; k++) {
                    xs[k] = sx + (float) Math.cos(r + k * 2.1 + rnd(i + k)) * size;
                    ys[k] = sy + (float) Math.sin(r + k * 2.1) * size;
                }
                poly(g, xs, ys, argb(a * (1 - p) * 0.85f, i % 3 == 0 ? ALT[3] : MAIN[3]), 1);
            }
        }
        g.pose().popMatrix();

        String text = format(current.amount());
        float scale = Math.min(6.5f * unit,
                w * 0.72f / Minecraft.getInstance().font.width(styled(text)));
        amount(g, text, w / 2f, h * 0.47f, scale, tier, t, a);

        float pn = back((t - 900) / 450f);
        if (t > 900) label(g, current.name(), w / 2f, h * 0.66f, 2.6f * unit * pn, 0xFFFFFF, DEEP[tier], a);
        if (t > 1300) label(g, TITLE[tier], w / 2f, h * 0.74f, 1.3f * unit * back((t - 1300) / 400f),
                MAIN[tier], DEEP[tier], a);

        g.pose().popMatrix();

        // Acilis flasi
        if (t < 350) g.fill(0, 0, w, h, argb((1 - t / 350f) * (0.25f + tier * 0.2f), 0xFFFFFF));
    }

    private static void play(net.minecraft.sounds.SoundEvent sound, float pitch) {
        Minecraft.getInstance().getSoundManager().play(
                SimpleSoundInstance.forUI(Holder.direct(sound), pitch, 1.0f));
    }
}
