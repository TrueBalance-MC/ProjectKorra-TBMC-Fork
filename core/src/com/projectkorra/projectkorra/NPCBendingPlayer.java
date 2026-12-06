package com.projectkorra.projectkorra;

import com.projectkorra.projectkorra.Element.MultiSubElement;
import com.projectkorra.projectkorra.Element.SubElement;
import com.projectkorra.projectkorra.ability.CoreAbility;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachment;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A {@link BendingPlayer} for an NPC (a fake {@link Player} spawned by a plugin like Citizens) so it can use real
 * abilities. NPCs aren't on the server's player list, so {@link Player#isOnline()} is false for them, and abilities check
 * {@link GeneralMethods#isOnline(Player)} instead.
 * <p>
 * NPCs are never saved to the database. They don't have binds, the plugin controlling them chooses the ability with
 * {@link #setCastingAbility(String)} before starting it, which is what {@link #getBoundAbilityName()} returns.
 */
public class NPCBendingPlayer extends BendingPlayer {

	private static final Map<UUID, NPCBendingPlayer> NPCS = new ConcurrentHashMap<>();

	private final PermissionAttachment permissions;
	private final boolean ignoreRegionProtection;
	private String castingAbility = "";

	private NPCBendingPlayer(@NotNull final Player npc, @NotNull final Collection<? extends Element> elements, final boolean ignoreRegionProtection) {
		super(npc);
		this.loading = false;
		this.ignoreRegionProtection = ignoreRegionProtection;

		// NPCs don't log in, so permission plugins never set them up. They're given the permissions they need here
		this.permissions = npc.addAttachment(ProjectKorra.plugin);
		for (final Element element : elements) {
			if (element instanceof SubElement sub) {
				this.subelements.add(sub);
				for (final Element parent : sub instanceof MultiSubElement multi ? multi.getParentElements() : new Element[] { sub.getParentElement() }) {
					this.permissions.setPermission("bending." + parent.getName().toLowerCase() + "." + sub.getName().toLowerCase() + sub.getType().getBending(), true);
				}
			} else {
				this.elements.add(element);
				this.permissions.setPermission("bending." + element.getName() + ".passive", true);
			}
			for (final CoreAbility ability : CoreAbility.getAbilitiesByElement(element)) {
				this.permissions.setPermission("bending.ability." + ability.getName(), true);
			}
		}
	}

	/**
	 * Lets an NPC bend. Call {@link #unregister(Player)} when it despawns.
	 *
	 * @param npc                    the NPC's player entity
	 * @param elements               the elements and sub elements it can use. Sub elements need their parent element too
	 * @param ignoreRegionProtection whether region protection plugins (Towny, WorldGuard...) are ignored for it. They
	 *                               don't know about NPCs, so most treat them as a stranger who can't build anywhere,
	 *                               which stops them bending
	 * @return the NPC's bending player
	 */
	public static NPCBendingPlayer register(@NotNull final Player npc, @NotNull final Collection<? extends Element> elements, final boolean ignoreRegionProtection) {
		unregister(npc);
		final NPCBendingPlayer bPlayer = new NPCBendingPlayer(npc, elements, ignoreRegionProtection);
		NPCS.put(npc.getUniqueId(), bPlayer);
		PLAYERS.put(npc.getUniqueId(), bPlayer);
		ONLINE_PLAYERS.put(npc.getUniqueId(), bPlayer);
		return bPlayer;
	}

	/**
	 * Stops an NPC bending, removing any of its abilities that are still running
	 */
	public static void unregister(@NotNull final Player npc) {
		final NPCBendingPlayer bPlayer = NPCS.get(npc.getUniqueId());
		if (bPlayer == null) {
			return;
		}

		// Its abilities are removed while it's still a bending player, since some look it up while they clean up
		// (SurgeWall makes a WaterReturn). Abilities started by that cleanup are removed on the next pass
		for (int pass = 0; pass < 3; pass++) {
			boolean removedAny = false;
			for (final CoreAbility ability : new ArrayList<>(CoreAbility.getAbilitiesByInstances())) {
				if (!ability.isRemoved() && ability.getPlayer() != null && ability.getPlayer().getUniqueId().equals(npc.getUniqueId())) {
					ability.remove();
					removedAny = true;
				}
			}
			if (!removedAny) {
				break;
			}
		}

		NPCS.remove(npc.getUniqueId());
		PLAYERS.remove(npc.getUniqueId());
		ONLINE_PLAYERS.remove(npc.getUniqueId());
		try {
			npc.removeAttachment(bPlayer.permissions);
		} catch (final IllegalArgumentException ignored) {
			// The entity was already removed along with its attachments
		}
	}

	public static boolean isNPC(@Nullable final Player player) {
		return player != null && NPCS.containsKey(player.getUniqueId());
	}

	/**
	 * @return whether the player is a bending NPC that region protection doesn't apply to
	 */
	public static boolean ignoresRegionProtection(@Nullable final Player player) {
		if (player == null) {
			return false;
		}
		final NPCBendingPlayer bPlayer = NPCS.get(player.getUniqueId());
		return bPlayer != null && bPlayer.ignoreRegionProtection;
	}

	public static @Nullable NPCBendingPlayer get(@NotNull final Player player) {
		return NPCS.get(player.getUniqueId());
	}

	/**
	 * Sets the ability the NPC is using, which counts as the ability it has bound for {@link #canBend(CoreAbility)}.
	 * Set it before starting the ability.
	 */
	public void setCastingAbility(@NotNull final String ability) {
		this.castingAbility = ability;
	}

	@Override
	public String getBoundAbilityName() {
		return this.castingAbility;
	}

	// NPCs are never saved

	@Override
	public void saveElements() {
	}

	@Override
	public void saveSubElements() {
	}

	@Override
	public void saveTempElements() {
	}

	@Override
	public void saveAbility(final String ability, final int slot) {
	}

	@Override
	public void saveCooldowns(final boolean async) {
	}
}
