package com.example.jamager;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/** Меню настроек в тёмном «карточном» стиле, справа живой предпросмотр коробки. */
public class JamagerScreen extends Screen {
	// палитра
	private static final int BG_TOP = 0xF00E1322, BG_BOT = 0xF0060810;
	private static final int PANEL = 0xFF121828, CARD = 0xFF1B2236, CARD_HOVER = 0xFF263050, BORDER = 0xFF354068;
	private static final int ACCENT = 0xFF4DD0E1, ON = 0xFF3DDC84, OFF = 0xFFE05A5A, GOLD = 0xFFFFC857;
	private static final int TEXT = 0xFFE8ECF5, DIM = 0xFF8A94B0;

	private static final Map<String, Item> ICONS = new LinkedHashMap<>();
	private static final Map<String, String> NAMES = new LinkedHashMap<>();

	static {
		put("creeper", Items.CREEPER_SPAWN_EGG, "Крипер");
		put("zombie", Items.ZOMBIE_SPAWN_EGG, "Зомби");
		put("skeleton", Items.SKELETON_SPAWN_EGG, "Скелет");
		put("spider", Items.SPIDER_SPAWN_EGG, "Паук");
		put("cave_spider", Items.CAVE_SPIDER_SPAWN_EGG, "Пещ. паук");
		put("enderman", Items.ENDERMAN_SPAWN_EGG, "Эндермен");
		put("witch", Items.WITCH_SPAWN_EGG, "Ведьма");
		put("slime", Items.SLIME_SPAWN_EGG, "Слизень");
		put("husk", Items.HUSK_SPAWN_EGG, "Хаск");
		put("stray", Items.STRAY_SPAWN_EGG, "Странник");
		put("blaze", Items.BLAZE_SPAWN_EGG, "Блейз");
		put("zombified_piglin", Items.ZOMBIFIED_PIGLIN_SPAWN_EGG, "З. пиглин");
	}

	private static void put(String id, Item item, String name) {
		ICONS.put("minecraft:" + id, item);
		NAMES.put("minecraft:" + id, name);
	}

	private static Identifier mc(String name) {
		return Identifier.of("minecraft", "textures/block/" + name + ".png");
	}

	private static Identifier mod(String name) {
		return Identifier.of(Jamager.MOD_ID, "textures/block/" + name + ".png");
	}

	private static final Identifier T_WALL = mc("stone_bricks");

	private final JamagerConfig cfg = JamagerClient.config.copy();
	private int tab = 0;
	private int left, top;

	private ButtonWidget tab0, tab1, done;
	private final List<ButtonWidget> mobButtons = new ArrayList<>();
	private final List<String> mobIds = new ArrayList<>();
	private final List<ButtonWidget> toggleButtons = new ArrayList<>();
	private final List<String> toggleKeys = new ArrayList<>();
	private final List<BooleanSupplier> toggleVals = new ArrayList<>();
	private final List<IntSlider> sliders = new ArrayList<>();

	public JamagerScreen() {
		super(Text.translatable("jamager.menu.title"));
	}

	private <T extends ClickableWidget> T hidden(T w) {
		w.setAlpha(0f); // рисуем сами, виджет нужен только для кликов/перетаскивания
		return addDrawableChild(w);
	}

	@Override
	protected void init() {
		mobButtons.clear();
		mobIds.clear();
		toggleButtons.clear();
		toggleKeys.clear();
		toggleVals.clear();
		sliders.clear();
		left = Math.max(16, (width - 464) / 2);
		top = 44;

		tab0 = hidden(ButtonWidget.builder(Text.empty(), b -> { tab = 0; clearAndInit(); })
				.dimensions(left, top, 124, 22).build());
		tab1 = hidden(ButtonWidget.builder(Text.empty(), b -> { tab = 1; clearAndInit(); })
				.dimensions(left + 128, top, 124, 22).build());

		int y0 = top + 46;
		if (tab == 0) {
			int i = 0;
			for (String id : NAMES.keySet()) {
				int x = left + (i % 3) * 84, y = y0 + (i / 3) * 24;
				ButtonWidget bw = hidden(ButtonWidget.builder(Text.empty(), b -> {
					if (cfg.mobs.contains(id)) cfg.mobs.remove(id); else cfg.mobs.add(id);
				}).dimensions(x, y, 80, 20).build());
				mobButtons.add(bw);
				mobIds.add(id);
				i++;
			}
		} else {
			addToggle("jamager.menu.enabled", y0, () -> cfg.enabled, () -> cfg.enabled = !cfg.enabled);
			addToggle("jamager.menu.bot", y0 + 24, () -> cfg.playerBot, () -> cfg.playerBot = !cfg.playerBot);
			addSlider(y0 + 54, "jamager.menu.delay", 2, 120, cfg.spawnDelay, v -> cfg.spawnDelay = v);
			addSlider(y0 + 78, "jamager.menu.max", 1, 30, cfg.maxNearby, v -> cfg.maxNearby = v);
			addSlider(y0 + 102, "jamager.menu.radius", 1, 8, cfg.spawnRadius, v -> cfg.spawnRadius = v);
			addSlider(y0 + 126, "jamager.menu.range", 4, 64, cfg.playerRange, v -> cfg.playerRange = v);
			addSlider(y0 + 150, "jamager.menu.damage", 1, 40, cfg.damage, v -> cfg.damage = v);
		}

		done = hidden(ButtonWidget.builder(Text.empty(), b -> close())
				.dimensions(left, Math.max(top + 46 + 180, height - 34), 252, 22).build());
	}

	private void addToggle(String key, int y, BooleanSupplier val, Runnable flip) {
		toggleButtons.add(hidden(ButtonWidget.builder(Text.empty(), b -> flip.run())
				.dimensions(left, y, 252, 20).build()));
		toggleKeys.add(key);
		toggleVals.add(val);
	}

	private void addSlider(int y, String key, int min, int max, int val, IntConsumer on) {
		sliders.add(hidden(new IntSlider(left, y, key, min, max, val, on)));
	}

	@Override
	public void removed() {
		cfg.sanitize();
		if (ClientPlayNetworking.canSend(ConfigPayload.ID)) {
			ClientPlayNetworking.send(new ConfigPayload(cfg.toJson()));
		}
	}

	@Override
	public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
		ctx.fillGradient(0, 0, width, height, BG_TOP, BG_BOT);
	}

	// ---------- рисование ----------

	private static boolean over(ClickableWidget w, int mx, int my) {
		return mx >= w.getX() && mx < w.getX() + w.getWidth() && my >= w.getY() && my < w.getY() + w.getHeight();
	}

	private static void round(DrawContext c, int x, int y, int w, int h, int col) {
		c.fill(x + 1, y, x + w - 1, y + h, col);
		c.fill(x, y + 1, x + w, y + h - 1, col);
	}

	private static void card(DrawContext c, int x, int y, int w, int h, int fill, int border) {
		round(c, x, y, w, h, border);
		round(c, x + 1, y + 1, w - 2, h - 2, fill);
	}

	@Override
	public void render(DrawContext ctx, int mx, int my, float delta) {
		super.render(ctx, mx, my, delta);
		long t = System.currentTimeMillis();

		// общая панель и заголовок
		int pl = left - 14, pr = left + 264 + 200 + 14, pt = 8, pb = height - 8;
		card(ctx, pl, pt, pr - pl, pb - pt, PANEL, BORDER);
		ctx.drawCenteredTextWithShadow(textRenderer, title, (pl + pr) / 2, 18, GOLD);
		ctx.fill(pl + 40, 31, pr - 40, 32, 0x80FFC857);
		Text hint = Text.translatable(tab == 0 ? "jamager.menu.hint.mobs" : "jamager.menu.hint.params");
		ctx.drawCenteredTextWithShadow(textRenderer, hint, left + 126, top - 9, DIM);

		// вкладки
		drawTab(ctx, tab0, "jamager.menu.tab.mobs", tab == 0, mx, my);
		drawTab(ctx, tab1, "jamager.menu.tab.params", tab == 1, mx, my);

		if (tab == 0) {
			for (int i = 0; i < mobButtons.size(); i++) drawMob(ctx, mobButtons.get(i), mobIds.get(i), mx, my);
			int ly = top + 46 + 4 * 24 + 4;
			ctx.drawTextWithShadow(textRenderer, Text.translatable("jamager.menu.selected", cfg.mobs.size()), left + 2, ly, ACCENT);
		} else {
			for (int i = 0; i < toggleButtons.size(); i++) {
				drawToggle(ctx, toggleButtons.get(i), toggleKeys.get(i), toggleVals.get(i).getAsBoolean(), mx, my);
			}
			for (IntSlider s : sliders) drawSlider(ctx, s, mx, my);
		}

		// кнопка «Готово»
		boolean h = over(done, mx, my);
		card(ctx, done.getX(), done.getY(), done.getWidth(), done.getHeight(), h ? 0xFF2E8FA0 : 0xFF1F6B78, ACCENT);
		ctx.drawCenteredTextWithShadow(textRenderer, Text.translatable("gui.done"), done.getX() + done.getWidth() / 2, done.getY() + 7, 0xFFFFFFFF);

		drawPreview(ctx, left + 264, top - 16, 200, height - top - 8 + 8 - 16, t);
	}

	private void drawTab(DrawContext ctx, ButtonWidget b, String key, boolean sel, int mx, int my) {
		boolean h = over(b, mx, my);
		card(ctx, b.getX(), b.getY(), b.getWidth(), b.getHeight(), sel ? 0xFF1D3A44 : h ? CARD_HOVER : CARD, sel ? ACCENT : BORDER);
		ctx.drawCenteredTextWithShadow(textRenderer, Text.translatable(key), b.getX() + b.getWidth() / 2, b.getY() + 7, sel ? 0xFFFFFFFF : DIM);
		if (sel) ctx.fill(b.getX() + 8, b.getY() + b.getHeight() - 2, b.getX() + b.getWidth() - 8, b.getY() + b.getHeight(), ACCENT);
	}

	private void drawMob(DrawContext ctx, ButtonWidget b, String id, int mx, int my) {
		boolean sel = cfg.mobs.contains(id), h = over(b, mx, my);
		card(ctx, b.getX(), b.getY(), b.getWidth(), b.getHeight(), sel ? 0xFF16392E : h ? CARD_HOVER : CARD, sel ? ON : BORDER);
		ctx.drawItem(new ItemStack(ICONS.get(id)), b.getX() + 3, b.getY() + 2);
		if (!sel) ctx.fill(b.getX() + 3, b.getY() + 2, b.getX() + 19, b.getY() + 18, 0x90121828);
		ctx.drawTextWithShadow(textRenderer, Text.literal(NAMES.get(id)), b.getX() + 22, b.getY() + 6, sel ? TEXT : DIM);
		if (sel) ctx.drawTextWithShadow(textRenderer, Text.literal("✔"), b.getX() + b.getWidth() - 10, b.getY() + 6, ON);
	}

	private void drawToggle(DrawContext ctx, ButtonWidget b, String key, boolean v, int mx, int my) {
		card(ctx, b.getX(), b.getY(), b.getWidth(), b.getHeight(), over(b, mx, my) ? CARD_HOVER : CARD, BORDER);
		ctx.drawTextWithShadow(textRenderer, Text.translatable(key), b.getX() + 8, b.getY() + 6, TEXT);
		int sx = b.getX() + b.getWidth() - 34, sy = b.getY() + 4;
		round(ctx, sx, sy, 26, 12, v ? ON : 0xFF4A3038);
		int kx = v ? sx + 16 : sx + 2;
		round(ctx, kx, sy + 2, 8, 8, 0xFFFFFFFF);
	}

	private void drawSlider(DrawContext ctx, IntSlider s, int mx, int my) {
		card(ctx, s.getX(), s.getY(), s.getWidth(), s.getHeight(), over(s, mx, my) ? CARD_HOVER : CARD, BORDER);
		ctx.drawTextWithShadow(textRenderer, Text.translatable(s.key, s.current()), s.getX() + 8, s.getY() + 3, TEXT);
		int tx = s.getX() + 8, tw = s.getWidth() - 16, ty = s.getY() + s.getHeight() - 5;
		ctx.fill(tx, ty, tx + tw, ty + 2, 0xFF3A4366);
		int fw = (int) (tw * s.fraction());
		ctx.fill(tx, ty, tx + fw, ty + 2, ACCENT);
		round(ctx, tx + fw - 2, ty - 3, 5, 8, 0xFFFFFFFF);
	}

	private void block(DrawContext ctx, Identifier t, int x, int y, int s) {
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, t, x, y, 0f, 0f, s, s, 16, 16, 16, 16);
	}

	private void drawPreview(DrawContext ctx, int px, int py, int pw, int ph, long t) {
		py = top - 16;
		ph = 208;
		card(ctx, px, py, pw, ph, 0xFF0C101C, BORDER);
		ctx.drawCenteredTextWithShadow(textRenderer, Text.translatable("jamager.preview"), px + pw / 2, py + 7, TEXT);

		boolean on = cfg.enabled;
		// бейдж ВКЛ/ВЫКЛ
		Text badge = Text.translatable(on ? "jamager.preview.on" : "jamager.preview.off");
		int bw = textRenderer.getWidth(badge) + 10;
		card(ctx, px + pw - bw - 6, py + 5, bw, 12, on ? 0xFF16392E : 0xFF3A1E24, on ? ON : OFF);
		ctx.drawTextWithShadow(textRenderer, badge, px + pw - bw - 1, py + 7, on ? ON : OFF);

		int c = 44;
		int bx = px + (pw - c * 3) / 2, by = py + 24;
		double pulse = (Math.sin(t / 250.0) + 1) / 2;

		// облик блоков зависит от состояния мода
		Identifier tSpawner = on ? mc("spawner") : mod("chest_front");
		Identifier tLoader = on ? mc("structure_block_load") : mc("crafting_table_front");
		Identifier tDamager = on ? mc("structure_block_save") : mc("furnace_front");

		block(ctx, T_WALL, bx, by, c);
		block(ctx, T_WALL, bx + 2 * c, by, c);
		block(ctx, T_WALL, bx, by + 2 * c, c);
		block(ctx, T_WALL, bx + 2 * c, by + 2 * c, c);
		if (on) ctx.fill(bx + c, by, bx + 2 * c, by + c, 0xFF101018);
		block(ctx, tSpawner, bx + c, by, c);
		block(ctx, tLoader, bx, by + c, c);
		block(ctx, tLoader, bx + 2 * c, by + c, c);
		block(ctx, tDamager, bx + c, by + 2 * c, c);

		int ix = bx + c, iy = by + c;
		ctx.fill(ix, iy, ix + c, iy + c, 0xFF0A0A12);
		if (on) {
			int a = (int) (30 + pulse * 90);
			ctx.fill(bx, by + c, bx + c, by + 2 * c, (a << 24) | 0x3090FF);
			ctx.fill(bx + 2 * c, by + c, bx + 3 * c, by + 2 * c, (a << 24) | 0x3090FF);
			boolean hit = (t / 300) % 2 == 0;
			if (hit) ctx.fill(bx + c, by + 2 * c, bx + 2 * c, by + 3 * c, 0x60FF2020);
			List<String> sel = cfg.mobs;
			if (!sel.isEmpty()) {
				int idx = (int) ((t / 900) % sel.size());
				Item icon = ICONS.getOrDefault(sel.get(idx), Items.CREEPER_SPAWN_EGG);
				int bob = (int) (Math.sin(t / 200.0) * 3);
				ctx.drawItem(new ItemStack(icon), ix + c / 2 - 8, iy + c / 2 - 8 + bob);
			}
			ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("↓"), ix + c / 2, iy + 2, GOLD);
			if (hit) ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("↑"), ix + c / 2, iy + c - 10, OFF);
		} else {
			ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("zZ"), ix + c / 2, iy + c / 2 - 4, 0xFF4A5070);
		}

		int ly = by + 3 * c + 8;
		ctx.drawTextWithShadow(textRenderer, Text.translatable("jamager.preview.spawner", cfg.spawnDelay), px + 8, ly, GOLD);
		ctx.drawTextWithShadow(textRenderer, Text.translatable("jamager.preview.loader"), px + 8, ly + 12, 0xFF60A8FF);
		ctx.drawTextWithShadow(textRenderer, Text.translatable("jamager.preview.damager", cfg.damage), px + 8, ly + 24, 0xFFFF6060);
	}

	static class IntSlider extends SliderWidget {
		final String key;
		private final int min, max;
		private final IntConsumer onChange;

		IntSlider(int x, int y, String key, int min, int max, int val, IntConsumer onChange) {
			super(x, y, 252, 24, Text.empty(), (val - min) / (double) (max - min));
			this.key = key;
			this.min = min;
			this.max = max;
			this.onChange = onChange;
		}

		int current() {
			return min + (int) Math.round(value * (max - min));
		}

		double fraction() {
			return (current() - min) / (double) (max - min);
		}

		@Override
		protected void updateMessage() {
			setMessage(Text.empty());
		}

		@Override
		protected void applyValue() {
			onChange.accept(current());
		}
	}
}
