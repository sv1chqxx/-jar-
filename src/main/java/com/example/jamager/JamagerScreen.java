package com.example.jamager;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

/** Меню настроек: слева вкладки «Мобы» / «Параметры», справа живой предпросмотр «коробки». */
public class JamagerScreen extends Screen {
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
		put("zombified_piglin", Items.ZOMBIFIED_PIGLIN_SPAWN_EGG, "Зомби-пиглин");
	}

	private static void put(String id, Item item, String name) {
		ICONS.put("minecraft:" + id, item);
		NAMES.put("minecraft:" + id, name);
	}

	private static Identifier tex(String name) {
		return Identifier.of("minecraft", "textures/block/" + name + ".png");
	}

	private static final Identifier T_FURNACE = tex("furnace_front");
	private static final Identifier T_LOADER = tex("structure_block_load");
	private static final Identifier T_DAMAGER = tex("structure_block_save");
	private static final Identifier T_WALL = tex("stone_bricks");

	private final JamagerConfig cfg = JamagerClient.config.copy();
	private int tab = 0;
	private int left, top;
	private final List<ButtonWidget> mobButtons = new ArrayList<>();
	private final List<String> mobIds = new ArrayList<>();

	public JamagerScreen() {
		super(Text.translatable("jamager.menu.title"));
	}

	@Override
	protected void init() {
		mobButtons.clear();
		mobIds.clear();
		left = Math.max(4, (width - 464) / 2);
		top = 30;

		addDrawableChild(ButtonWidget.builder(tabLabel(0), b -> { tab = 0; clearAndInit(); })
				.dimensions(left, top, 124, 20).build());
		addDrawableChild(ButtonWidget.builder(tabLabel(1), b -> { tab = 1; clearAndInit(); })
				.dimensions(left + 128, top, 124, 20).build());

		int y0 = top + 28;
		if (tab == 0) {
			int i = 0;
			for (String id : NAMES.keySet()) {
				int x = left + (i % 3) * 84, y = y0 + (i / 3) * 22;
				ButtonWidget bw = ButtonWidget.builder(mobLabel(id), b -> {
					if (cfg.mobs.contains(id)) cfg.mobs.remove(id); else cfg.mobs.add(id);
					b.setMessage(mobLabel(id));
				}).dimensions(x, y, 80, 20).build();
				addDrawableChild(bw);
				mobButtons.add(bw);
				mobIds.add(id);
				i++;
			}
		} else {
			addDrawableChild(ButtonWidget.builder(onOff("jamager.menu.enabled", cfg.enabled), b -> {
				cfg.enabled = !cfg.enabled;
				b.setMessage(onOff("jamager.menu.enabled", cfg.enabled));
			}).dimensions(left, y0, 252, 20).build());
			addDrawableChild(ButtonWidget.builder(onOff("jamager.menu.bot", cfg.playerBot), b -> {
				cfg.playerBot = !cfg.playerBot;
				b.setMessage(onOff("jamager.menu.bot", cfg.playerBot));
			}).dimensions(left, y0 + 24, 252, 20).build());
			addDrawableChild(new IntSlider(left, y0 + 48, "jamager.menu.delay", 2, 120, cfg.spawnDelay, v -> cfg.spawnDelay = v));
			addDrawableChild(new IntSlider(left, y0 + 72, "jamager.menu.max", 1, 30, cfg.maxNearby, v -> cfg.maxNearby = v));
			addDrawableChild(new IntSlider(left, y0 + 96, "jamager.menu.radius", 1, 8, cfg.spawnRadius, v -> cfg.spawnRadius = v));
			addDrawableChild(new IntSlider(left, y0 + 120, "jamager.menu.range", 4, 64, cfg.playerRange, v -> cfg.playerRange = v));
			addDrawableChild(new IntSlider(left, y0 + 144, "jamager.menu.damage", 1, 40, cfg.damage, v -> cfg.damage = v));
		}

		addDrawableChild(ButtonWidget.builder(Text.translatable("gui.done"), b -> close())
				.dimensions(left, height - 28, 252, 20).build());
	}

	private Text tabLabel(int t) {
		Text base = Text.translatable(t == 0 ? "jamager.menu.tab.mobs" : "jamager.menu.tab.params");
		return t == tab ? base.copy().formatted(Formatting.YELLOW, Formatting.UNDERLINE) : base;
	}

	private Text mobLabel(String id) {
		boolean on = cfg.mobs.contains(id);
		return Text.literal(NAMES.get(id)).formatted(on ? Formatting.GREEN : Formatting.GRAY);
	}

	private Text onOff(String key, boolean v) {
		return Text.translatable(key).append(": ").append(Text.translatable(v ? "options.on" : "options.off")
				.formatted(v ? Formatting.GREEN : Formatting.RED));
	}

	@Override
	public void removed() {
		cfg.sanitize();
		if (ClientPlayNetworking.canSend(ConfigPayload.ID)) {
			ClientPlayNetworking.send(new ConfigPayload(cfg.toJson()));
		}
	}

	@Override
	public void render(DrawContext ctx, int mx, int my, float delta) {
		super.render(ctx, mx, my, delta);
		ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, 10, 0xFFFFFFFF);
		if (tab == 0) {
			for (int i = 0; i < mobButtons.size(); i++) {
				ButtonWidget b = mobButtons.get(i);
				boolean on = cfg.mobs.contains(mobIds.get(i));
				ctx.drawItem(new ItemStack(ICONS.get(mobIds.get(i))), b.getX() + 2, b.getY() + 2);
				if (!on) ctx.fill(b.getX() + 2, b.getY() + 2, b.getX() + 18, b.getY() + 18, 0xA0000000);
			}
		}
		drawPreview(ctx);
	}

	private void block(DrawContext ctx, Identifier t, int x, int y, int s) {
		ctx.drawTexture(RenderPipelines.GUI_TEXTURED, t, x, y, 0f, 0f, s, s, 16, 16, 16, 16);
	}

	private void drawPreview(DrawContext ctx) {
		int px = left + 264, py = top, pw = 200, ph = 206;
		ctx.fill(px, py, px + pw, py + ph, 0xD0101018);
		ctx.fill(px, py, px + pw, py + 1, 0xFF8888AA);
		ctx.fill(px, py + ph - 1, px + pw, py + ph, 0xFF8888AA);
		ctx.fill(px, py, px + 1, py + ph, 0xFF8888AA);
		ctx.fill(px + pw - 1, py, px + pw, py + ph, 0xFF8888AA);
		ctx.drawCenteredTextWithShadow(textRenderer, Text.translatable("jamager.preview"), px + pw / 2, py + 6, 0xFFFFFFFF);

		int c = 44;
		int bx = px + (pw - c * 3) / 2, by = py + 22;
		long t = System.currentTimeMillis();
		double pulse = (Math.sin(t / 250.0) + 1) / 2;

		// стенки коробки по углам
		block(ctx, T_WALL, bx, by, c);
		block(ctx, T_WALL, bx + 2 * c, by, c);
		block(ctx, T_WALL, bx, by + 2 * c, c);
		block(ctx, T_WALL, bx + 2 * c, by + 2 * c, c);
		// сверху — печь-спавнер
		block(ctx, T_FURNACE, bx + c, by, c);
		// по бокам — прогрузчики (пульсация)
		block(ctx, T_LOADER, bx, by + c, c);
		block(ctx, T_LOADER, bx + 2 * c, by + c, c);
		int a = (int) (30 + pulse * 90);
		ctx.fill(bx, by + c, bx + c, by + 2 * c, (a << 24) | 0x3090FF);
		ctx.fill(bx + 2 * c, by + c, bx + 3 * c, by + 2 * c, (a << 24) | 0x3090FF);
		// снизу — дамагер
		block(ctx, T_DAMAGER, bx + c, by + 2 * c, c);
		boolean hit = (t / 300) % 2 == 0;
		if (hit) ctx.fill(bx + c, by + 2 * c, bx + 2 * c, by + 3 * c, 0x60FF2020);

		// внутри коробки — мобы
		int ix = bx + c, iy = by + c;
		ctx.fill(ix, iy, ix + c, iy + c, 0xFF0A0A12);
		List<String> sel = cfg.mobs;
		if (!sel.isEmpty()) {
			int idx = (int) ((t / 900) % sel.size());
			Item icon = ICONS.getOrDefault(sel.get(idx), Items.CREEPER_SPAWN_EGG);
			int bob = (int) (Math.sin(t / 200.0) * 3);
			ctx.drawItem(new ItemStack(icon), ix + c / 2 - 8, iy + c / 2 - 8 + bob);
		} else {
			ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("—"), ix + c / 2, iy + c / 2 - 4, 0xFF888888);
		}
		ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("↓"), ix + c / 2, iy + 2, 0xFFFFD060);
		if (hit) ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("↑"), ix + c / 2, iy + c - 10, 0xFFFF5050);

		// подписи
		int ly = by + 3 * c + 6;
		ctx.drawTextWithShadow(textRenderer, Text.translatable("jamager.preview.spawner", cfg.spawnDelay), px + 6, ly, 0xFFFFD060);
		ctx.drawTextWithShadow(textRenderer, Text.translatable("jamager.preview.loader"), px + 6, ly + 11, 0xFF60A8FF);
		ctx.drawTextWithShadow(textRenderer, Text.translatable("jamager.preview.damager", cfg.damage), px + 6, ly + 22, 0xFFFF6060);
	}

	private static class IntSlider extends SliderWidget {
		private final String key;
		private final int min, max;
		private final IntConsumer onChange;

		IntSlider(int x, int y, String key, int min, int max, int val, IntConsumer onChange) {
			super(x, y, 252, 20, Text.empty(), (val - min) / (double) (max - min));
			this.key = key;
			this.min = min;
			this.max = max;
			this.onChange = onChange;
			updateMessage();
		}

		private int current() {
			return min + (int) Math.round(value * (max - min));
		}

		@Override
		protected void updateMessage() {
			setMessage(Text.translatable(key, current()));
		}

		@Override
		protected void applyValue() {
			onChange.accept(current());
		}
	}
}
