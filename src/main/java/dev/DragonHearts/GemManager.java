package dev.dragonhearts;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Core of the Dragon Gem: cooldowns, the action bar, the passives and helpers
 * (targeting, damage, particles) shared by the three abilities.
 */
public final class GemManager {

    private static final TextColor GREEN = TextColor.color(0x55FF55);
    private static final TextColor RED = TextColor.color(0xFF5555);
    private static final TextColor BLUE = TextColor.color(0x55AAFF);

    private final DragonHeartsPlugin plugin;
    private final TrustManager trust;
    private final GemState state = new GemState();
    private final GemAbilities abilities;
    private final MiniMessage mm = MiniMessage.miniMessage();
    private final Set<UUID> linkedCrystals = new HashSet<>();

    private BukkitTask hudTask;
    private BukkitTask passiveTask;
    private int passiveTick;

    // Cached particle settings (refreshed on start/reload).
    private Color primary = Color.fromRGB(0x8A2BE2);
    private Color secondary = Color.fromRGB(0x0A0010);
    private double density = 1.0;
    private double sizeMul = 1.0;

    public GemManager(DragonHeartsPlugin plugin, TrustManager trust) {
        this.plugin = plugin;
        this.trust = trust;
        this.abilities = new GemAbilities(plugin, this);
    }

    public GemState state() {
        return state;
    }

    public TrustManager trust() {
        return trust;
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    public void start() {
        shutdown();
        refreshParticleSettings();
        int hudTicks = Math.max(1, plugin.getConfig().getInt("dragon-gem.hud.update-ticks", 4));
        hudTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickHud, 20L, hudTicks);
        passiveTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickPassives, 20L, 10L);
    }

    public void shutdown() {
        if (hudTask != null) {
            hudTask.cancel();
            hudTask = null;
        }
        if (passiveTask != null) {
            passiveTask.cancel();
            passiveTask = null;
        }
        for (UUID id : linkedCrystals) {
            Entity e = Bukkit.getEntity(id);
            if (e instanceof EnderCrystal crystal) {
                crystal.setBeamTarget(null);
            }
        }
        linkedCrystals.clear();
    }

    private void refreshParticleSettings() {
        FileConfiguration c = plugin.getConfig();
        density = Math.max(0.1, c.getDouble("dragon-gem.particles.density", 1.0));
        sizeMul = Math.max(0.1, c.getDouble("dragon-gem.particles.size", 1.0));
        primary = parseColor(c.getString("dragon-gem.particles.primary-color", "#8A2BE2"), 0x8A2BE2);
        secondary = parseColor(c.getString("dragon-gem.particles.secondary-color", "#0A0010"), 0x0A0010);
    }

    private static Color parseColor(String hex, int fallback) {
        try {
            String h = hex.startsWith("#") ? hex.substring(1) : hex;
            return Color.fromRGB(Integer.parseInt(h, 16) & 0xFFFFFF);
        } catch (RuntimeException e) {
            return Color.fromRGB(fallback);
        }
    }

    // ------------------------------------------------------------------
    // Item helpers
    // ------------------------------------------------------------------

    public boolean isGem(ItemStack item) {
        return plugin.items().identify(item) == ItemManager.Type.DRAGON_GEM;
    }

    /** Gem in the hotbar or offhand. */
    public boolean carriesGem(Player p) {
        PlayerInventory inv = p.getInventory();
        if (isGem(inv.getItemInOffHand())) {
            return true;
        }
        for (int i = 0; i < 9; i++) {
            if (isGem(inv.getItem(i))) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Activating abilities
    // ------------------------------------------------------------------

    public void activate(Player p, GemState.Slot slot) {
        if (p.isDead()) {
            return;
        }
        UUID id = p.getUniqueId();
        if (state.status(id, slot).phase() != GemState.Phase.READY) {
            return;
        }

        FileConfiguration c = plugin.getConfig();
        String base = "dragon-gem.abilities." + GemText.key(slot) + ".";
        double defCooldown = switch (slot) {
            case LEFT -> 30;
            case MIDDLE -> 90;
            case RIGHT -> 60;
        };
        long cooldownMs = (long) (c.getDouble(base + "cooldown-seconds", defCooldown) * 1000);

        switch (slot) {
            case LEFT -> {
                state.start(id, slot, cooldownMs, abilities.breathActiveMs());
                abilities.breath(p);
            }
            case MIDDLE -> {
                long active = (long) (c.getDouble(base + "duration-seconds", 8) * 1000);
                state.start(id, slot, cooldownMs, active);
                abilities.maw(p);
            }
            case RIGHT -> {
                state.start(id, slot, cooldownMs, 1500);
                abilities.roar(p);
            }
        }

        // Only the holder sees this:
        //   <middle icon> You have activated <icon of the ability> <ability name>
        Component msg = Component.empty();
        Component prefix = icon(c.getString("dragon-gem.icons.chat-prefix",
                c.getString("dragon-gem.icons.hud-middle", "")));
        if (prefix != null) {
            msg = msg.append(prefix).append(Component.text(" "));
        }
        msg = msg.append(Component.text("You have activated ", NamedTextColor.WHITE));
        Component abilityIcon = icon(c.getString("dragon-gem.icons.hud-" + slot.name().toLowerCase(), ""));
        if (abilityIcon != null) {
            msg = msg.append(abilityIcon).append(Component.text(" "));
        }
        msg = msg.append(Component.text(GemText.name(c, slot), GemText.color(c, slot)));
        p.sendMessage(msg);
    }

    /** An icon from config.yml (MiniMessage), or null if none is set. */
    private Component icon(String raw) {
        return (raw == null || raw.isEmpty()) ? null : mm.deserialize(raw);
    }

    // ------------------------------------------------------------------
    // Action bar: Ready! / Active / time left
    // ------------------------------------------------------------------

    private void tickHud() {
        if (!plugin.getConfig().getBoolean("dragon-gem.hud.enabled", true)) {
            return;
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.isDead() || !carriesGem(p)) {
                continue;
            }
            if (plugin.speech().isActive(p.getUniqueId())) {
                continue; // don't talk over the Wisp's typed text
            }
            p.sendActionBar(hudLine(p));
        }
    }

    private Component hudLine(Player p) {
        FileConfiguration c = plugin.getConfig();
        TextComponent.Builder b = Component.text();
        GemState.Slot[] order = {GemState.Slot.LEFT, GemState.Slot.MIDDLE, GemState.Slot.RIGHT};

        for (int i = 0; i < order.length; i++) {
            if (i > 0) {
                b.append(Component.text("   "));
            }
            String icon = c.getString("dragon-gem.icons.hud-" + order[i].name().toLowerCase(), "");
            if (icon != null && !icon.isEmpty()) {
                b.append(mm.deserialize(icon));
                b.append(Component.text(" "));
            }
            GemState.Status st = state.status(p.getUniqueId(), order[i]);
            switch (st.phase()) {
                case READY -> b.append(Component.text("Ready!", GREEN));
                case ACTIVE -> b.append(Component.text("Active", RED));
                case COOLDOWN -> b.append(Component.text(GemState.formatTime(st.remainingMs()), BLUE));
            }
        }
        return b.build();
    }

    // ------------------------------------------------------------------
    // Passives
    // ------------------------------------------------------------------

    private void tickPassives() {
        passiveTick++;
        FileConfiguration c = plugin.getConfig();
        Set<UUID> stillLinked = new HashSet<>();

        if (c.getBoolean("dragon-gem.passives.crystal-link.enabled", true)) {
            double radius = Math.max(1.0, c.getDouble("dragon-gem.passives.crystal-link.radius", 7.0));
            boolean healTick = passiveTick % 2 == 0; // every 20 ticks

            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.isDead() || !carriesGem(p)) {
                    continue;
                }
                Collection<EnderCrystal> near = p.getWorld()
                        .getNearbyEntitiesByType(EnderCrystal.class, p.getLocation(), radius);
                int linked = 0;
                Location target = p.getLocation().add(0, 0.5, 0);
                for (EnderCrystal crystal : near) {
                    if (crystal.getLocation().distanceSquared(p.getLocation()) > radius * radius) {
                        continue;
                    }
                    crystal.setBeamTarget(target);
                    stillLinked.add(crystal.getUniqueId());
                    linked++;
                }
                if (linked > 0 && healTick) {
                    healAndMend(p, linked);
                }
            }
        }

        // Crystals that are no longer linked stop beaming.
        for (UUID id : linkedCrystals) {
            if (!stillLinked.contains(id)) {
                Entity e = Bukkit.getEntity(id);
                if (e instanceof EnderCrystal crystal) {
                    crystal.setBeamTarget(null);
                }
            }
        }
        linkedCrystals.clear();
        linkedCrystals.addAll(stillLinked);
    }

    private void healAndMend(Player p, int crystals) {
        FileConfiguration c = plugin.getConfig();
        String base = "dragon-gem.passives.crystal-link.";
        int multiplier = c.getBoolean(base + "stack-per-crystal", false) ? crystals : 1;

        double healHp = c.getDouble(base + "heal-hearts-per-second", 1.0) * 2.0 * multiplier;
        if (healHp > 0) {
            AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
            double cap = max == null ? 20.0 : max.getValue();
            if (p.getHealth() < cap) {
                p.setHealth(Math.min(cap, p.getHealth() + healHp));
                p.getWorld().spawnParticle(Particle.HEART, p.getLocation().add(0, 2.1, 0), 1, 0.3, 0.1, 0.3, 0);
            }
        }

        int mend = c.getInt(base + "mend-per-second", 2) * multiplier;
        if (mend > 0) {
            ItemStack[] armor = p.getInventory().getArmorContents();
            boolean changed = false;
            for (ItemStack piece : armor) {
                if (piece == null || piece.getType().isAir()) {
                    continue;
                }
                ItemMeta meta = piece.getItemMeta();
                if (meta instanceof Damageable d && d.getDamage() > 0) {
                    d.setDamage(Math.max(0, d.getDamage() - mend));
                    piece.setItemMeta(meta);
                    changed = true;
                }
            }
            if (changed) {
                p.getInventory().setArmorContents(armor);
            }
        }
    }

    // ------------------------------------------------------------------
    // Shared helpers for abilities
    // ------------------------------------------------------------------

    public boolean abilityParticles(String key) {
        return plugin.getConfig().getBoolean("dragon-gem.abilities." + key + ".particles", true);
    }

    public double density() {
        return density;
    }

    /** One purple or black dust particle. */
    public void dust(World w, double x, double y, double z, boolean usePrimary, double baseSize) {
        float size = (float) Math.max(0.2, Math.min(4.0, baseSize * sizeMul));
        Particle.DustOptions opts = new Particle.DustOptions(usePrimary ? primary : secondary, size);
        w.spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, opts);
    }

    /**
     * Everything the gem's abilities can hit near {@code center}: players that are not the holder,
     * not trusted by the holder and not in spectator mode (plus mobs if enabled in the config).
     */
    public List<LivingEntity> targets(Player holder, Location center, double radius) {
        List<LivingEntity> out = new ArrayList<>();
        World w = center.getWorld();
        if (w == null) {
            return out;
        }
        boolean mobs = plugin.getConfig().getBoolean("dragon-gem.affect-mobs", false);
        double rSq = radius * radius;

        for (Entity e : w.getNearbyEntities(center, radius, radius, radius)) {
            if (!(e instanceof LivingEntity le) || e.equals(holder) || le instanceof ArmorStand || le.isDead()) {
                continue;
            }
            if (le instanceof Player t) {
                if (t.getGameMode() == GameMode.SPECTATOR
                        || trust.isTrusted(holder.getUniqueId(), t.getUniqueId())) {
                    continue;
                }
            } else if (!mobs) {
                continue;
            }
            if (distanceSq(center, le.getBoundingBox()) > rSq) {
                continue;
            }
            out.add(le);
        }
        return out;
    }

    /** Squared distance from a point to the nearest point of a bounding box ("touching"). */
    static double distanceSq(Location p, BoundingBox bb) {
        double dx = Math.max(Math.max(bb.getMinX() - p.getX(), 0), p.getX() - bb.getMaxX());
        double dy = Math.max(Math.max(bb.getMinY() - p.getY(), 0), p.getY() - bb.getMaxY());
        double dz = Math.max(Math.max(bb.getMinZ() - p.getZ(), 0), p.getZ() - bb.getMaxZ());
        return dx * dx + dy * dy + dz * dz;
    }

    /** Deals {@code hearts} hearts of damage credited to the holder. */
    public void hurt(Player holder, LivingEntity target, double hearts) {
        double damage = hearts * 2.0;
        if (damage <= 0) {
            return;
        }
        target.setNoDamageTicks(0);
        if (plugin.getConfig().getBoolean("dragon-gem.ignore-armor", true)) {
            DamageSource source = DamageSource.builder(DamageType.MAGIC)
                    .withCausingEntity(holder)
                    .withDirectEntity(holder)
                    .build();
            target.damage(damage, source);
        } else {
            target.damage(damage, holder);
        }
    }
}
