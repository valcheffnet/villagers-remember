package net.valcheff.villagersremember;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.lang.reflect.Method;

/**
 * Country Roads (mod id "countryroads") carves a name for each village on its signposts. It keeps no list: the name
 * comes from the chunk where the village structure starts and the biome where its first piece stands, the same every
 * time. A village without a name of its own (patron or admin) takes that one, so signposts and errands agree.
 * Reflection only, Country Roads is never a build dependency.
 */
public final class CountryRoads {
	public static final boolean LOADED = Platform.get().isModLoaded("countryroads");

	private static Method surface;
	private static Method name;
	private static boolean failed;

	/** Whether village names come from Country Roads on this server. */
	public static boolean active() {
		return LOADED && !failed && ErrandsConfig.INSTANCE.useCountryRoadsNames;
	}

	/** Looks up the names of villages not looked at yet, where their bell's chunk is loaded. */
	static void tick(MinecraftServer server, VillageRegistry registry) {
		if (!active()) return;
		boolean changed = false;
		for (VillageRegistry.Village village : registry.all()) {
			if (village.roadName != null) continue;
			ServerLevel level = server.getLevel(village.center.dimension());
			BlockPos bell = village.center.pos();
			if (level == null || !level.isLoaded(bell)) continue;
			String found = nameAt(level, bell);
			if (failed) return;
			// "" remembers that the village has none (a village built by players, or a structure it does not name).
			village.roadName = found == null ? "" : found;
			if (found != null) VillagersRemember.LOG.info("Village #{} takes the name on Country Roads' signposts: {}", village.id, found);
			changed = true;
		}
		if (changed) registry.setDirty();
	}

	/** Country Roads' name for the village structure around this position, or null if there is none. */
	static String nameAt(ServerLevel level, BlockPos pos) {
		StructureStart start = level.structureManager().getStructureWithPieceAt(pos, CountryRoads::isVillage);
		if (start == null || start.getPieces().isEmpty()) return null;
		// Where the structure's generation point was: the middle of the first piece, on the ground it was set on.
		StructurePiece first = start.getPieces().getFirst();
		BoundingBox box = first.getBoundingBox();
		int x = (box.minX() + box.maxX()) / 2;
		int z = (box.minZ() + box.maxZ()) / 2;
		int y = box.minY() + (first instanceof PoolElementStructurePiece piece ? piece.getGroundLevelDelta() : 0);
		Holder<Biome> biome = level.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z));
		VillagersRemember.LOG.debug("Country Roads name of the structure at {} {} {} (chunk {})", x, y, z, start.getChunkPos());
		try {
			if (surface == null) {
				Class<?> palette = Class.forName("io.github.profetgit.countryroads.paint.Palette");
				surface = palette.getMethod("surface", Holder.class);
				Class<?> surfaceType = Class.forName("io.github.profetgit.countryroads.paint.Palette$Surface");
				name = Class.forName("io.github.profetgit.countryroads.plan.NameGen").getMethod("name", long.class, surfaceType);
			}
			return (String) name.invoke(null, start.getChunkPos().toLong(), surface.invoke(null, biome));
		} catch (ReflectiveOperationException | RuntimeException e) {
			failed = true;
			VillagersRemember.LOG.warn("Could not read Country Roads' village names, using our own: {}", e.toString());
			return null;
		}
	}

	/** Vanilla villages, and modded ones that name themselves villages (Country Roads gives those roads too). */
	private static boolean isVillage(Holder<Structure> structure) {
		return structure.is(StructureTags.VILLAGE)
			|| structure.unwrapKey().map(key -> key.identifier().getPath().contains("village")).orElse(false);
	}

	private CountryRoads() {
	}
}
