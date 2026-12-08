package dev.dragonhearts;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** The three Dragon Gem abilities. */
public final class GemAbilities {

    private static final int BREATH_STEPS = 10;

    private final DragonHeartsPlugin plugin;
    private final GemManager gem;

    public GemAbilities(DragonHeartsPlugin plugin, GemManager gem) {
        this.plugin = plugin;
        this.gem = gem;
    }

    /** How long the Left ability shows as "Active" on the action bar. */
    public long breathActiveMs() {
        return BREATH_STEPS * 50L + 500L;
    }

    // ==================================================================
    // LEFT - burst of black and purple particles in a cone
    // ==================================================================

    public void breath(Player p) {
        FileConfiguration c = plugin.getConfig();
        String base = "dragon-gem.abilities.breath.";
        final double range = Math.max(2.0, c.getDouble(base + "range", 8.0));
        final double halfAngle = Math.toRadians(Math.max(5.0, Math.min(80.0, c.getDouble(base + "angle-degrees", 40.0))));
        final double hearts = c.getDouble(base + "damage-hearts", 5.0);
        final boolean particles = gem.abilityParticles("breath");
        final double cosHalf = Math.cos(halfAngle);

        final Location eye = p.getEyeLocation();
        final World world = eye.getWorld();
        final Vector dir = eye.getDirection().normalize();
        final Vector origin = eye.toVector().add(dir.clone().multiply(0.4));

        // Two vectors at right angles to the facing direction, to spread particles across the cone.
        Vector up = Math.abs(dir.getY()) > 0.95 ? new Vector(1, 0, 0) : new Vector(0, 1, 0);
        final Vector u = dir.clone().crossProduct(up).normalize();
        final Vector v = dir.clone().crossProduct(u).normalize();

        world.playSound(eye, Sound.ENTITY_ENDER_DRAGON_SHOOT, SoundCategory.PLAYERS, 1.4f, 0.8f);
        world.playSound(eye, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 0.6f, 1.6f);

        final Set<UUID> hit = new HashSet<>();
        new BukkitRunnable() {
            int t = 0;
            double prev = 0.3;

            @Override
            public void run() {
                if (!p.isOnline()) {
                    cancel();
                    return;
                }
                t++;
                double cur = range * t / BREATH_STEPS;

                if (particles) {
                    emitBreath(world, origin, dir, u, v, cosHalf, prev, cur, range);
                }

                // Only things the expanding burst has reached, and only in front of the holder.
                for (LivingEntity target : gem.targets(p, eye, cur)) {
                    if (hit.contains(target.getUniqueId())) {
                        continue;
                    }
                    if (!inCone(eye, dir, cosHalf, cur, target)) {
                        continue;
                    }
                    hit.add(target.getUniqueId());
                    gem.hurt(p, target, hearts);
                    world.spawnParticle(Particle.WITCH, target.getLocation().add(0, 1, 0), 12, 0.3, 0.5, 0.3, 0.05);
                }

                prev = cur;
                if (t >= BREATH_STEPS) {
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void emitBreath(World w, Vector origin, Vector dir, Vector u, Vector v,
                            double cosHalf, double from, double to, double range) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        int count = (int) Math.max(8, Math.round(34 * gem.density() * (0.5 + to / range)));
        for (int i = 0; i < count; i++) {
            double dist = from + rnd.nextDouble() * (to - from);
            double cosT = 1 - rnd.nextDouble() * (1 - cosHalf);
            double sinT = Math.sqrt(1 - cosT * cosT);
            double phi = rnd.nextDouble() * Math.PI * 2;
            double cp = Math.cos(phi) * sinT;
            double sp = Math.sin(phi) * sinT;

            double x = origin.getX() + (dir.getX() * cosT + u.getX() * cp + v.getX() * sp) * dist;
            double y = origin.getY() + (dir.getY() * cosT + u.getY() * cp + v.getY() * sp) * dist;
            double z = origin.getZ() + (dir.getZ() * cosT + u.getZ() * cp + v.getZ() * sp) * dist;

            gem.dust(w, x, y, z, i % 2 == 0, 1.7);
            if (i % 6 == 0) {
                w.spawnParticle(Particle.WITCH, x, y, z, 1, 0, 0, 0, 0);
            }
        }
    }

    /** True if the nearest part of the target is inside the cone, within reach and not behind a wall. */
    private boolean inCone(Location eye, Vector dir, double cosHalf, double maxDist, LivingEntity target) {
        BoundingBox bb = target.getBoundingBox();
        Vector near = new Vector(
                clamp(eye.getX(), bb.getMinX(), bb.getMaxX()),
                clamp(eye.getY(), bb.getMinY(), bb.getMaxY()),
                clamp(eye.getZ(), bb.getMinZ(), bb.getMaxZ()));
        Vector to = near.subtract(eye.toVector());
        double dist = to.length();
        if (dist > maxDist) {
            return false;
        }
        if (dist < 1.0E-4) {
            return true;
        }
        Vector toDir = to.multiply(1.0 / dist);
        if (toDir.dot(dir) < cosHalf) {
            return false; // behind or beside the holder: not hit
        }
        RayTraceResult wall = eye.getWorld().rayTraceBlocks(eye, toDir, dist, FluidCollisionMode.NEVER, true);
        return wall == null;
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    // ==================================================================
    // MIDDLE - pulls everyone in, explodes when someone touches the holder
    // ==================================================================

    public void maw(Player p) {
        FileConfiguration c = plugin.getConfig();
        String base = "dragon-gem.abilities.maw.";
        final double radius = Math.max(2.0, c.getDouble(base + "radius", 14.0));
        final double duration = Math.max(1.0, c.getDouble(base + "duration-seconds", 8.0));
        final double pullSpeed = Math.max(0.05, c.getDouble(base + "pull-speed", 0.45));
        final double explosionRadius = Math.max(1.0, c.getDouble(base + "explosion-radius", 5.0));
        final double hearts = c.getDouble(base + "damage-hearts", 7.0);
        final boolean particles = gem.abilityParticles("maw");
        final int maxTicks = (int) (duration * 20);

        World world = p.getWorld();
        world.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.PLAYERS, 1.5f, 0.6f);

        new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (!p.isOnline() || p.isDead() || ticks > maxTicks) {
                    finish();
                    return;
                }
                Location center = p.getLocation().add(0, 1.0, 0);
                BoundingBox touch = p.getBoundingBox().clone().expand(0.5);
                boolean contact = false;

                for (LivingEntity target : gem.targets(p, center, radius)) {
                    if (target.getBoundingBox().overlaps(touch)) {
                        contact = true;
                        break;
                    }
                    // Drag them in. The velocity is reset every tick and slowness keeps them from walking away.
                    Vector toward = center.toVector().subtract(
                            target.getLocation().add(0, target.getHeight() / 2.0, 0).toVector());
                    if (toward.lengthSquared() < 1.0E-6) {
                        continue;
                    }
                    Vector vel = toward.normalize().multiply(pullSpeed);
                    vel.setY(Math.max(-0.25, Math.min(0.25, vel.getY())));
                    target.setVelocity(vel);
                    if (ticks % 5 == 0) {
                        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 12, 6, false, false, false));
                    }
                }

                if (particles) {
                    swirl(world, center, radius, ticks);
                }

                if (contact) {
                    explode(p, center, explosionRadius, hearts, particles);
                    finish();
                    return;
                }
                ticks++;
            }

            private void finish() {
                cancel();
                gem.state().endActive(p.getUniqueId(), GemState.Slot.MIDDLE);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /** A ring that keeps shrinking toward the holder, plus a dark core. */
    private void swirl(World w, Location center, double radius, int ticks) {
        double phase = (ticks % 16) / 16.0;
        double ringRadius = Math.max(0.8, radius * (1.0 - phase));
        int points = (int) Math.max(10, Math.round(24 * gem.density()));
        double spin = ticks * 0.35;
        for (int i = 0; i < points; i++) {
            double a = spin + i * 2 * Math.PI / points;
            double y = center.getY() + Math.sin(a * 2 + ticks * 0.2) * 0.6;
            gem.dust(w, center.getX() + Math.cos(a) * ringRadius, y, center.getZ() + Math.sin(a) * ringRadius,
                    i % 2 == 0, 1.5);
        }
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < Math.max(3, Math.round(6 * gem.density())); i++) {
            gem.dust(w, center.getX() + rnd.nextGaussian() * 0.5, center.getY() + rnd.nextGaussian() * 0.5,
                    center.getZ() + rnd.nextGaussian() * 0.5, false, 2.2);
        }
    }

    private void explode(Player holder, Location center, double radius, double hearts, boolean particles) {
        World w = center.getWorld();
        w.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 2.0f, 0.8f);
        w.playSound(center, Sound.ENTITY_DRAGON_FIREBALL_EXPLODE, SoundCategory.PLAYERS, 1.5f, 0.7f);

        if (particles) {
            w.spawnParticle(Particle.EXPLOSION_EMITTER, center, 1);
            ThreadLocalRandom rnd = ThreadLocalRandom.current();
            int count = (int) Math.max(40, Math.round(160 * gem.density()));
            for (int i = 0; i < count; i++) {
                Vector d = new Vector(rnd.nextGaussian(), rnd.nextGaussian(), rnd.nextGaussian());
                if (d.lengthSquared() < 1.0E-6) {
                    continue;
                }
                d.normalize().multiply(radius * Math.cbrt(rnd.nextDouble()));
                gem.dust(w, center.getX() + d.getX(), center.getY() + d.getY(), center.getZ() + d.getZ(),
                        i % 2 == 0, 2.0);
            }
        }

        for (LivingEntity target : gem.targets(holder, center, radius)) {
            gem.hurt(holder, target, hearts);
            Vector away = target.getLocation().toVector().subtract(center.toVector());
            if (away.lengthSquared() > 1.0E-6) {
                away.normalize().multiply(0.8).setY(0.35);
                target.setVelocity(away);
            }
        }
    }

    // ==================================================================
    // RIGHT - warden roar
    // ==================================================================

    public void roar(Player p) {
        FileConfiguration c = plugin.getConfig();
        String base = "dragon-gem.abilities.roar.";
        double radius = Math.max(1.0, c.getDouble(base + "radius", 10.0));
        double hearts = c.getDouble(base + "damage-hearts", 4.0);
        int slowLevel = Math.max(1, c.getInt(base + "slowness-level", 3));
        int weakLevel = Math.max(1, c.getInt(base + "weakness-level", 1));
        int ticks = (int) (Math.max(1.0, c.getDouble(base + "effect-seconds", 12.0)) * 20);
        boolean particles = gem.abilityParticles("roar");

        Location loc = p.getLocation();
        World world = loc.getWorld();

        // Same as /playsound minecraft:entity.warden.roar player @a
        if (c.getBoolean("dragon-gem.roar-heard-by-everyone", true)) {
            for (Player other : Bukkit.getOnlinePlayers()) {
                other.playSound(other.getLocation(), Sound.ENTITY_WARDEN_ROAR, SoundCategory.PLAYERS, 1.0f, 1.0f);
            }
        } else {
            world.playSound(loc, Sound.ENTITY_WARDEN_ROAR, SoundCategory.PLAYERS, 2.0f, 1.0f);
        }

        for (LivingEntity target : gem.targets(p, loc, radius)) {
            gem.hurt(p, target, hearts);
            target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ticks, slowLevel - 1, false, true, true));
            target.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, ticks, weakLevel - 1, false, true, true));
        }

        if (particles) {
            world.spawnParticle(Particle.SONIC_BOOM, p.getEyeLocation(), 1);
            final int steps = 12;
            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    if (!p.isOnline()) {
                        cancel();
                        return;
                    }
                    t++;
                    double r = radius * t / steps;
                    Location center = p.getLocation();
                    int points = (int) Math.max(16, Math.round((30 + 40.0 * t / steps) * gem.density()));
                    for (int i = 0; i < points; i++) {
                        double a = i * 2 * Math.PI / points;
                        double x = center.getX() + Math.cos(a) * r;
                        double z = center.getZ() + Math.sin(a) * r;
                        gem.dust(world, x, center.getY() + 0.2, z, i % 2 == 0, 1.8);
                        if (i % 3 == 0) {
                            gem.dust(world, x, center.getY() + 1.2, z, i % 2 != 0, 1.5);
                        }
                    }
                    world.spawnParticle(Particle.SCULK_SOUL, center.clone().add(0, 1, 0), 4, 0.5, 0.6, 0.5, 0.02);
                    if (t >= steps) {
                        cancel();
                    }
                }
            }.runTaskTimer(plugin, 0L, 1L);
        }
    }
}
