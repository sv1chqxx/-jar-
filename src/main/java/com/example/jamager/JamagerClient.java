package com.example.jamager;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public class JamagerClient implements ClientModInitializer {
	/** Копия серверного конфига (приходит при входе и при изменениях). */
	public static JamagerConfig config = new JamagerConfig();
	private static KeyBinding toggleKey, menuKey;

	@Override
	public void onInitializeClient() {
		// Обе клавиши видны в Настройки -> Управление и переназначаются там.
		toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.jamager.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, KeyBinding.Category.MISC));
		menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.jamager.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, KeyBinding.Category.MISC));

		ClientPlayNetworking.registerGlobalReceiver(ConfigPayload.ID,
				(payload, ctx) -> config = JamagerConfig.fromJson(payload.json()));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (toggleKey.wasPressed()) {
				if (client.player != null) ClientPlayNetworking.send(new ToggleC2S());
			}
			while (menuKey.wasPressed()) {
				if (client.player != null && client.currentScreen == null) client.setScreen(new JamagerScreen());
			}
		});
	}
}
