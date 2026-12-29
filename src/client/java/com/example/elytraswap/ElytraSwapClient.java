package com.example.elytraswap;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.phys.EntityHitResult;

public class ElytraSwapClient implements ClientModInitializer {
	// Slot number of the chest armor slot on the player's inventory screen
	private static final int CHEST_MENU_SLOT = 6;

	// Two space bar taps within this many ticks count as a double tap (20 ticks = 1 second)
	private static final int DOUBLE_TAP_TICKS = 8;

	private boolean jumpWasDown;
	private int tapTimer;         // time left to make the second tap
	private int launchTick = -1;  // -1 means no launch is running
	private int restoreSlot = -1; // hotbar slot to go back to after the rocket
	private boolean enabled = true; // master on/off switch

	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(
				Identifier.fromNamespaceAndPath("elytraswap", "main"));
		KeyMapping swapKey = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.elytraswap.swap", InputConstants.KEY_3, category));
		KeyMapping toggleKey = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.elytraswap.toggle", InputConstants.KEY_V, category));

		// Runs just before a left click attacks
		ClientPreAttackCallback.EVENT.register((client, player, clickCount) -> {
			if (enabled && clickCount > 0) prepareSmash(client, player);
			return false; // false lets the attack carry on
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (toggleKey.consumeClick()) {
				enabled = !enabled;
				launchTick = -1;
				tapTimer = 0;
				if (!enabled && restoreSlot >= 0 && client.player != null) {
					client.player.getInventory().setSelectedSlot(restoreSlot);
				}
				restoreSlot = -1;
				if (client.player != null) {
					client.player.sendOverlayMessage(Component.literal(
							"ElytraSwap " + (enabled ? "ON" : "OFF")));
				}
			}

			if (!enabled) {
				jumpWasDown = client.options.keyJump.isDown();
				return;
			}

			while (swapKey.consumeClick()) {
				launchTick = -1;
				swap(client);
			}
			tickMace(client);
		});
	}

	/** On an entity attack: equip chestplate if wearing Elytra, then select the hotbar mace. */
	private void prepareSmash(Minecraft client, LocalPlayer player) {
		if (!(client.hitResult instanceof EntityHitResult hit)
				|| !(hit.getEntity() instanceof LivingEntity)) return;

		int mace = -1;
		for (int i = 0; i < 9; i++) {
			if (player.getInventory().getItem(i).is(Items.MACE)) {
				mace = i;
				break;
			}
		}
		if (mace < 0) return; // no mace in the hotbar, so attack as normal

		launchTick = -1;
		restoreSlot = -1;
		if (player.getItemBySlot(EquipmentSlot.CHEST).has(DataComponents.GLIDER)) {
			swap(client);
		}
		player.getInventory().setSelectedSlot(mace);
	}

	private void tickMace(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null || client.gameMode == null) {
			launchTick = -1;
			restoreSlot = -1;
			return;
		}
		if (restoreSlot >= 0) {
			player.getInventory().setSelectedSlot(restoreSlot);
			restoreSlot = -1;
		}
		if (tapTimer > 0) tapTimer--;

		boolean jumpDown = client.options.keyJump.isDown();
		// Skipped when you can fly anyway (Creative), where double tapping space already means fly
		if (jumpDown && !jumpWasDown && !player.getAbilities().mayfly
				&& player.getMainHandItem().is(Items.MACE)) {
			if (tapTimer > 0) {
				tapTimer = 0;
				doubleTap(client, player);
			} else {
				tapTimer = DOUBLE_TAP_TICKS;
			}
		}
		jumpWasDown = jumpDown;

		if (launchTick >= 0) continueLaunch(client, player);
	}

	private void doubleTap(Minecraft client, LocalPlayer player) {
		if (player.containerMenu != player.inventoryMenu) return;
		boolean wearingElytra = player.getItemBySlot(EquipmentSlot.CHEST).has(DataComponents.GLIDER);

		int rocketSlot = hotbarRocket(player);
		if (rocketSlot < 0) {
			player.sendOverlayMessage(Component.literal("Put firework rockets in your hotbar"));
			return;
		}

		// Select the rocket immediately so it is visibly in the main hand for takeoff.
		player.getInventory().setSelectedSlot(rocketSlot);
		if (!wearingElytra) {
			swap(client);
			if (!player.getItemBySlot(EquipmentSlot.CHEST).has(DataComponents.GLIDER)) return;
		}
		if (player.onGround()) player.jumpFromGround();
		launchTick = 0;
	}

	/** Waits to be airborne, starts gliding, then fires the selected hotbar rocket from the main hand. */
	private void continueLaunch(Minecraft client, LocalPlayer player) {
		launchTick++;
		if (launchTick > 20) { // something blocked the take-off, such as a low ceiling
			launchTick = -1;
			return;
		}
		if (launchTick < 2) return;

		if (!player.isFallFlying()) {
			if (player.tryToStartFallFlying()) {
				client.getConnection().send(new ServerboundPlayerCommandPacket(
						player, ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
			}
			return; // rocket goes on the next tick
		}

		launchTick = -1;
		int rocket = hotbarRocket(player);
		if (rocket < 0) {
			player.sendOverlayMessage(Component.literal("No firework rocket in hotbar"));
			return;
		}
		// Keep the rocket selected in the main hand after use, as requested.
		player.getInventory().setSelectedSlot(rocket);
		client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
	}

	private static int hotbarRocket(LocalPlayer player) {
		for (int i = 0; i < 9; i++) {
			if (player.getInventory().getItem(i).is(Items.FIREWORK_ROCKET)) return i;
		}
		return -1;
	}

	private static void swap(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null || client.gameMode == null) return;
		// Do nothing while a chest or other container is open
		if (player.containerMenu != player.inventoryMenu) return;

		boolean wearingElytra = player.getItemBySlot(EquipmentSlot.CHEST).has(DataComponents.GLIDER);

		int best = -1;
		int bestScore = -1;
		for (int i = 0; i < 36; i++) { // 0-8 hotbar, 9-35 main inventory
			ItemStack stack = player.getInventory().getItem(i);
			int score = wearingElytra ? chestplateScore(stack) : elytraScore(stack);
			if (score > bestScore) {
				best = i;
				bestScore = score;
			}
		}

		if (best < 0) {
			player.sendOverlayMessage(Component.literal(
					wearingElytra ? "No chestplate in inventory" : "No usable elytra in inventory"));
			return;
		}

		if (best < 9) {
			click(client, player, CHEST_MENU_SLOT, best);
		} else {
			// Bring it through a hotbar slot, equip it, then put the hotbar item back
			int hotbar = player.getInventory().getSelectedSlot();
			click(client, player, best, hotbar);
			click(client, player, CHEST_MENU_SLOT, hotbar);
			click(client, player, best, hotbar);
		}
	}

	private static void click(Minecraft client, LocalPlayer player, int menuSlot, int hotbarSlot) {
		client.gameMode.handleContainerInput(
				player.inventoryMenu.containerId, menuSlot, hotbarSlot, ContainerInput.SWAP, player);
	}

	/** The elytra with the most durability left; broken ones are skipped. */
	private static int elytraScore(ItemStack stack) {
		if (!stack.has(DataComponents.GLIDER)) return -1;
		int left = stack.getMaxDamage() - stack.getDamageValue();
		return left > 1 ? left : -1;
	}

	/** Better material wins; -1 means it is not a chestplate. */
	private static int chestplateScore(ItemStack stack) {
		Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
		if (equippable == null || equippable.slot() != EquipmentSlot.CHEST
				|| stack.has(DataComponents.GLIDER)) return -1;
		if (stack.is(Items.NETHERITE_CHESTPLATE)) return 7;
		if (stack.is(Items.DIAMOND_CHESTPLATE)) return 6;
		if (stack.is(Items.IRON_CHESTPLATE)) return 5;
		if (stack.is(Items.CHAINMAIL_CHESTPLATE)) return 4;
		if (stack.is(Items.COPPER_CHESTPLATE)) return 3;
		if (stack.is(Items.GOLDEN_CHESTPLATE)) return 2;
		return 1;
	}
}
