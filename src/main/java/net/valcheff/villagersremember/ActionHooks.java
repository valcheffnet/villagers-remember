package net.valcheff.villagersremember;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Translates game events (from the loader's events and the mixins) into {@link Actions#record} calls. */
public final class ActionHooks {
	private static final int VISIT_INTERVAL = 40;

	/** {@code ItemStack.onCraftedBy}: which kind of making it was depends on the open screen. */
	public static void crafted(ServerPlayer player, ItemStack stack, int amount) {
		if (stack.isEmpty()) return;
		AbstractContainerMenu menu = player.containerMenu;
		Objective.Type type;
		if (menu instanceof InventoryMenu || menu instanceof CraftingMenu) type = Objective.Type.CRAFT;
		else if (menu instanceof AbstractFurnaceMenu) type = Objective.Type.SMELT;
		else if (menu instanceof StonecutterMenu || menu instanceof SmithingMenu || menu instanceof CartographyTableMenu) type = Objective.Type.STATION;
		else return;
		int count = Math.max(amount, 1);
		Actions.record(player, type, count, o -> o.matchesItem(stack));
	}

	/** The level shown on the enchanting option a player picked this tick (cleared in {@link #afterUse}). */
	private static final Map<ServerPlayer, Integer> ENCHANT_LEVELS = new HashMap<>();

	public static void enchantChosen(ServerPlayer player, int level) {
		ENCHANT_LEVELS.put(player, level);
	}

	/** The chosen option's level for the enchant just made; {@code levels} (what it cost) if none was noted. */
	public static int enchantLevel(ServerPlayer player, int levels) {
		Integer level = ENCHANT_LEVELS.remove(player);
		return level != null ? level : levels;
	}

	/**
	 * A harvest counts what it gave: "harvest 18 carrots" means 18 carrots, not 18 plants that drop two or three each.
	 * While a block is broken or a right-click is handled, the items dropped are kept by position ({@link #dropped}),
	 * and the crop's produce among them is counted (wheat, not its seeds). Nothing seen dropped counts as one.
	 */
	private static final Map<BlockPos, List<ItemStack>> DROPS = new HashMap<>();
	private static int collecting;
	private static final ArrayDeque<BlockState> BREAKING = new ArrayDeque<>();

	/** {@code Block.popResource}: an item dropped at a block, kept while a break or a right-click is handled. */
	public static void dropped(Level level, BlockPos pos, ItemStack stack) {
		if (collecting <= 0 || level.isClientSide() || stack.isEmpty()) return;
		DROPS.computeIfAbsent(pos.immutable(), p -> new ArrayList<>()).add(stack.copy());
	}

	/** {@code ServerPlayerGameMode.destroyBlock} starts: the block before it is gone. */
	public static void breaking(BlockState state) {
		BREAKING.push(state);
		collecting++;
	}

	/**
	 * The break is done and its items dropped: a fully grown crop is a harvest of what it gave, and a block mined
	 * without Silk Touch counts what it dropped ("mine 15 coal" is 15 coal, Fortune helps).
	 */
	public static void broken(ServerPlayer player, BlockPos pos, boolean destroyed) {
		BlockState state = BREAKING.isEmpty() ? null : BREAKING.pop();
		collecting = Math.max(0, collecting - 1);
		List<ItemStack> drops = DROPS.remove(pos);
		if (state == null || !destroyed) return;
		if (mature(state)) {
			int n = produce(state, drops);
			if (n > 0) Actions.record(player, Objective.Type.HARVEST, n, o -> o.matchesBlock(state));
		}
		if (!silkTouch(player.level(), player.getMainHandItem())) {
			int n = drops == null ? 1 : drops.stream().mapToInt(ItemStack::getCount).sum();
			if (n > 0) Actions.record(player, Objective.Type.MINE, n, o -> o.matchesBlock(state));
		}
	}

	/** What the crop is grown for; its seeds are left out unless they are the produce (carrots, potatoes). */
	private static int produce(BlockState state, List<ItemStack> drops) {
		if (drops == null) return 1;
		Item crop = PRODUCE.get(state.getBlock());
		int n = 0;
		for (ItemStack stack : drops) {
			boolean counts = crop != null ? stack.is(crop)
				: !BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("_seeds");
			if (counts) n += stack.getCount();
		}
		return n;
	}

	private static final Map<Block, Item> PRODUCE = Map.of(
		Blocks.WHEAT, Items.WHEAT,
		Blocks.CARROTS, Items.CARROT,
		Blocks.POTATOES, Items.POTATO,
		Blocks.BEETROOTS, Items.BEETROOT,
		Blocks.NETHER_WART, Items.NETHER_WART,
		Blocks.COCOA, Items.COCOA_BEANS,
		Blocks.TORCHFLOWER_CROP, Items.TORCHFLOWER);

	/**
	 * Mods like RightClickHarvest pick a crop with a right-click and replant it without breaking the block. A
	 * right-click remembers the mature crops around the spot (radius 2, for harvesting with a hoe's reach) and keeps
	 * what drops while it is handled; at the end of the tick each one that is the same crop but young again counts
	 * as a harvest of what it dropped (less the seed replanted). A broken crop is gone by then and was counted by the break.
	 */
	private static final Map<ServerPlayer, Map<BlockPos, BlockState>> CLICKED = new HashMap<>();
	private static final int CLICK_RADIUS = 2;

	public static void beforeUse(ServerPlayer player, BlockPos pos) {
		collecting++;
		Level level = player.level();
		Map<BlockPos, BlockState> crops = null;
		for (BlockPos at : BlockPos.betweenClosed(pos.offset(-CLICK_RADIUS, -1, -CLICK_RADIUS), pos.offset(CLICK_RADIUS, 1, CLICK_RADIUS))) {
			BlockState state = level.getBlockState(at);
			if (!mature(state)) continue;
			if (crops == null) crops = CLICKED.computeIfAbsent(player, p -> new HashMap<>());
			crops.putIfAbsent(at.immutable(), state);
		}
	}

	/** The right-click is handled. */
	public static void used() {
		collecting = Math.max(0, collecting - 1);
	}

	/** End of the server tick: crops right-clicked this tick that are young again were harvested. */
	public static void afterUse(MinecraftServer server) {
		collecting = 0;
		BREAKING.clear();
		if (CLICKED.isEmpty()) {
			DROPS.clear();
			return;
		}
		for (Map.Entry<ServerPlayer, Map<BlockPos, BlockState>> e : CLICKED.entrySet()) {
			ServerPlayer player = e.getKey();
			if (player.isRemoved()) continue;
			for (Map.Entry<BlockPos, BlockState> crop : e.getValue().entrySet()) {
				BlockState now = player.level().getBlockState(crop.getKey());
				if (now.getBlock() != crop.getValue().getBlock() || mature(now)) continue;
				BlockState before = crop.getValue();
				int n = produce(before, DROPS.get(crop.getKey()));
				if (n > 0) Actions.record(player, Objective.Type.HARVEST, n, o -> o.matchesBlock(before));
			}
		}
		CLICKED.clear();
		DROPS.clear();
		ENCHANT_LEVELS.clear();
	}

	private static boolean mature(BlockState state) {
		if (state.getBlock() instanceof CropBlock crop) return crop.isMaxAge(state);
		if (state.getBlock() instanceof NetherWartBlock) return state.getValue(NetherWartBlock.AGE) >= NetherWartBlock.MAX_AGE;
		if (state.getBlock() instanceof CocoaBlock) return state.getValue(CocoaBlock.AGE) >= CocoaBlock.MAX_AGE;
		return false;
	}

	private static boolean silkTouch(Level level, ItemStack tool) {
		Holder<Enchantment> silk = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH);
		return EnchantmentHelper.getItemEnchantmentLevel(silk, tool) > 0;
	}

	/** The first time a player stands in a village: a title, and the village joins the treasury list and the book. */
	private static void discover(MinecraftServer server, ServerPlayer player, ErrandsData.PlayerState state) {
		var village = VillageRegistry.get(server).villageAt(player.level().dimension(), player.blockPosition());
		if (village.isEmpty()) return;
		String key = ErrandsData.villageKey(village.get().center);
		if (state.discovered.containsKey(key)) return;
		long day = ErrandGenerator.day((ServerLevel) player.level());
		state.discovered.put(key, day);
		state.paidUntil.putIfAbsent(key, day);
		ErrandsData.get(server).setDirty();
		Hud.title(player, Lang.tr(player, "discover.title").withStyle(ChatFormatting.GOLD),
			Component.literal(ErrandText.villageName(player, village.get().center)).withStyle(ChatFormatting.WHITE));
		player.sendSystemMessage(Lang.tr(player, "discover.chat", ErrandText.villageName(player, village.get().center))
			.withStyle(ChatFormatting.GRAY));
		Fame.add(player, Fame.DISCOVER);
		Milestones.check(player);
	}

	/**
	 * Every two seconds: villages found, the trust circle of the village each player stands in, and whether a player is
	 * inside a structure or biome an accepted errand asks to visit.
	 */
	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % VISIT_INTERVAL != 0) return;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (VillagersRemember.disabledIn(player.level())) continue;
			ErrandsData.PlayerState state = ErrandService.state(player);
			discover(server, player, state);
			if (Trust.enabled()) {
				VillageRegistry.get(server).villageAt(player.level().dimension(), player.blockPosition())
					.ifPresent(v -> Trust.circle(server, state, v));
			}
			boolean wants = state.active.stream().anyMatch(a -> a.errand.objectives().stream()
				.anyMatch(o -> o.type() == Objective.Type.VISIT_STRUCTURE || o.type() == Objective.Type.VISIT_BIOME));
			if (!wants) continue;
			ServerLevel level = (ServerLevel) player.level();
			BlockPos pos = player.blockPosition();
			Actions.record(player, Objective.Type.VISIT_STRUCTURE, 1, o -> inStructure(level, pos, o));
			Holder<Biome> biome = level.getBiome(pos);
			Actions.record(player, Objective.Type.VISIT_BIOME, 1, o -> o.tag()
				? biome.is(TagKey.create(Registries.BIOME, Identifier.parse(o.target())))
				: biome.is(Identifier.parse(o.target())));
		}
	}

	private static boolean inStructure(ServerLevel level, BlockPos pos, Objective o) {
		if (o.target().isEmpty()) return false;
		Identifier id = Identifier.parse(o.target());
		if (o.tag()) {
			return level.structureManager().getStructureWithPieceAt(pos, TagKey.create(Registries.STRUCTURE, id)).isValid();
		}
		var structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(ResourceKey.create(Registries.STRUCTURE, id));
		if (structure.isEmpty()) return false;
		HolderSet<Structure> set = HolderSet.direct(structure.get());
		return level.structureManager().getStructureWithPieceAt(pos, set).isValid();
	}
}
