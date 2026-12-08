package dev.dragonhearts;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * The in-game config menu, built with Paper's dialog API (Paper 1.21.7 or newer).
 * A main menu opens one page per section; Save writes config.yml and applies it straight away.
 */
public final class ConfigMenu {

    /** Reads the submitted inputs of one page and writes them into the config. */
    private interface SaveHandler {
        void save(DialogResponseView view, Player player);
    }

    private static final ClickCallback.Options ONCE = ClickCallback.Options.builder()
            .uses(1)
            .lifetime(ClickCallback.DEFAULT_LIFETIME)
            .build();

    private final DragonHeartsPlugin plugin;

    public ConfigMenu(DragonHeartsPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        player.showDialog(mainMenu());
    }

    // ------------------------------------------------------------------
    // Main menu
    // ------------------------------------------------------------------

    private Dialog mainMenu() {
        List<ActionButton> buttons = List.of(
                pageButton("Hearts", "Heart of The Dragon, death penalty, Heart of the innocent", this::heartsPage),
                pageButton("Wisp look", "Size, particle spacing and the outer ring", this::wispPage),
                pageButton("Speech", "How the Wisp's typed text behaves", this::speechPage),
                pageButton("Realm & access", "Lock the realm, fragment cooldown, who can give items", this::realmPage),
                pageButton("Gem abilities", "Damage, cooldown, duration and range of the 3 Dragon Gem abilities",
                        this::gemAbilitiesPage),
                pageButton("Gem particles", "Particle toggles, amount, size and colors", this::gemParticlesPage),
                pageButton("Gem passives & general", "Crystal link, autocrit, soulbound, action bar, trust-free settings",
                        this::gemPassivesPage)
        );
        ActionButton close = ActionButton.create(Component.text("Close", NamedTextColor.RED), null, 200, null);

        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("DragonHearts Config", NamedTextColor.DARK_PURPLE))
                        .canCloseWithEscape(true)
                        .body(List.of(DialogBody.plainMessage(Component.text(
                                "Pick a section. Pressing Save writes config.yml and applies it right away.",
                                NamedTextColor.GRAY))))
                        .build())
                .type(DialogType.multiAction(buttons, close, 1)));
    }

    private ActionButton pageButton(String label, String tooltip, Supplier<Dialog> page) {
        return ActionButton.create(
                Component.text(label, NamedTextColor.LIGHT_PURPLE),
                Component.text(tooltip),
                250,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player player) {
                        Bukkit.getScheduler().runTask(plugin, () -> player.showDialog(page.get()));
                    }
                }, ONCE));
    }

    // ------------------------------------------------------------------
    // Pages
    // ------------------------------------------------------------------

    private Dialog heartsPage() {
        FileConfiguration c = plugin.getConfig();
        List<DialogInput> inputs = List.of(
                slider("dragon_hearts", "Hearts from the Heart of The Dragon", 1, 40, 1,
                        c.getDouble("dragon-heart.hearts", 15)),
                slider("death_penalty", "Hearts a holder loses per death", 0, 10, 0.5f,
                        c.getDouble("dragon-heart.death-penalty-hearts", 1)),
                slider("min_hearts", "Fewest hearts a holder can drop to", 0.5f, 10, 0.5f,
                        c.getDouble("dragon-heart.min-hearts", 1)),
                slider("innocent_add", "Hearts gained per Heart of the innocent", 0.5f, 10, 0.5f,
                        c.getDouble("innocent-heart.add-hearts", 1)),
                slider("innocent_cap", "Most hearts the Heart of the innocent can reach", 1, 50, 1,
                        c.getDouble("innocent-heart.max-hearts-cap", 20)),
                slider("default_hearts", "Normal hearts (used by /dragonhearts reset)", 1, 20, 1,
                        c.getDouble("default-hearts", 10)),
                toggle("killer_only", "Fragment only drops when a player kills the holder",
                        c.getBoolean("dragon-heart.fragment-requires-player-killer", false))
        );
        return page("Hearts",
                "1 heart = 2 health points (the normal bar is 10 hearts). "
                        + "Changes apply to the next Heart used, not to people who already have it.",
                inputs, (view, p) -> {
                    FileConfiguration cfg = plugin.getConfig();
                    setNumber(view, cfg, "dragon_hearts", "dragon-heart.hearts", 1);
                    setNumber(view, cfg, "death_penalty", "dragon-heart.death-penalty-hearts", 0.5);
                    setNumber(view, cfg, "min_hearts", "dragon-heart.min-hearts", 0.5);
                    setNumber(view, cfg, "innocent_add", "innocent-heart.add-hearts", 0.5);
                    setNumber(view, cfg, "innocent_cap", "innocent-heart.max-hearts-cap", 1);
                    setNumber(view, cfg, "default_hearts", "default-hearts", 1);
                    setBool(view, cfg, "killer_only", "dragon-heart.fragment-requires-player-killer");
                });
    }

    private Dialog wispPage() {
        FileConfiguration c = plugin.getConfig();
        List<DialogInput> inputs = List.of(
                slider("size", "Wisp size in the realm (blocks across)", 1, 12, 0.5f, c.getDouble("wisp.size", 4)),
                slider("player_size", "Wisp size on a player (blocks across)", 1, 8, 0.5f,
                        c.getDouble("wisp.player-size", 2.5)),
                slider("spacing", "Space between particles (bigger = more spread out)", 0.08f, 0.6f, 0.01f,
                        c.getDouble("wisp.particle-spacing", 0.18)),
                slider("psize", "Particle size (smaller = finer lines)", 0.3f, 3, 0.1f,
                        c.getDouble("wisp.particle-size", 1.0)),
                toggle("ring", "Show the outer circle", c.getBoolean("wisp.outer-ring", true)),
                slider("view", "Particle view distance (blocks)", 8, 64, 4, c.getDouble("wisp.view-distance", 32)),
                slider("interval", "Ticks between particle frames (lower = smoother, heavier)", 2, 10, 1,
                        c.getDouble("wisp.particle-interval-ticks", 4))
        );
        return page("Wisp look",
                "If the Wisp looks like a solid box, raise the spacing or lower the particle size.",
                inputs, (view, p) -> {
                    FileConfiguration cfg = plugin.getConfig();
                    setNumber(view, cfg, "size", "wisp.size", 0.5);
                    setNumber(view, cfg, "player_size", "wisp.player-size", 0.5);
                    setNumber(view, cfg, "spacing", "wisp.particle-spacing", 0.01);
                    setNumber(view, cfg, "psize", "wisp.particle-size", 0.1);
                    setBool(view, cfg, "ring", "wisp.outer-ring");
                    setNumber(view, cfg, "view", "wisp.view-distance", 4);
                    setInt(view, cfg, "interval", "wisp.particle-interval-ticks");
                });
    }

    private Dialog speechPage() {
        FileConfiguration c = plugin.getConfig();
        List<DialogInput> inputs = List.of(
                slider("per_letter", "Ticks per letter (0 = all at once)", 0, 10, 1,
                        c.getDouble("speech.ticks-per-letter", 2)),
                slider("hold", "How long finished text stays up (ticks)", 20, 300, 10,
                        c.getDouble("speech.hold-ticks", 80)),
                slider("chunk_hold", "Pause between lines of a long message (ticks)", 10, 100, 5,
                        c.getDouble("speech.chunk-hold-ticks", 30)),
                slider("max_len", "Longest line before it is split (characters)", 20, 120, 5,
                        c.getDouble("speech.max-line-length", 60))
        );
        return page("Speech", "20 ticks = 1 second. 2 ticks per letter is 10 letters a second.",
                inputs, (view, p) -> {
                    FileConfiguration cfg = plugin.getConfig();
                    setInt(view, cfg, "per_letter", "speech.ticks-per-letter");
                    setInt(view, cfg, "hold", "speech.hold-ticks");
                    setInt(view, cfg, "chunk_hold", "speech.chunk-hold-ticks");
                    setInt(view, cfg, "max_len", "speech.max-line-length");
                });
    }

    private Dialog realmPage() {
        FileConfiguration c = plugin.getConfig();
        List<DialogInput> inputs = List.of(
                toggle("locked", "Dragon Realm sealed (fragment can't enter)", plugin.realm().isLocked()),
                slider("cooldown", "Fragment cooldown (seconds)", 0, 30, 1, c.getDouble("fragment.cooldown-seconds", 3)),
                textInput("givers", "Who can use give and this menu (comma separated, empty = any admin)",
                        String.join(", ", c.getStringList("give-restricted-to")))
        );
        return page("Realm & access",
                "Sealing the realm sends everyone inside back out.",
                inputs, (view, p) -> {
                    FileConfiguration cfg = plugin.getConfig();
                    setInt(view, cfg, "cooldown", "fragment.cooldown-seconds");

                    String givers = view.getText("givers");
                    if (givers != null) {
                        List<String> names = new ArrayList<>();
                        for (String part : givers.split(",")) {
                            String name = part.trim();
                            if (!name.isEmpty()) {
                                names.add(name);
                            }
                        }
                        cfg.set("give-restricted-to", names);
                    }

                    Boolean locked = view.getBoolean("locked");
                    if (locked != null && locked != plugin.realm().isLocked()) {
                        plugin.realm().setLocked(locked);
                    }
                });
    }

    // ------------------------------------------------------------------
    // Dragon Gem pages
    // ------------------------------------------------------------------

    private Dialog gemAbilitiesPage() {
        FileConfiguration c = plugin.getConfig();
        String b = "dragon-gem.abilities.breath.";
        String m = "dragon-gem.abilities.maw.";
        String r = "dragon-gem.abilities.roar.";
        String bn = GemText.name(c, GemState.Slot.LEFT);
        String mn = GemText.name(c, GemState.Slot.MIDDLE);
        String rn = GemText.name(c, GemState.Slot.RIGHT);

        List<DialogInput> inputs = List.of(
                slider("b_dmg", bn + " (left): damage in hearts", 0, 20, 0.5f, c.getDouble(b + "damage-hearts", 5)),
                slider("b_cd", bn + ": cooldown (seconds)", 1, 300, 1, c.getDouble(b + "cooldown-seconds", 30)),
                slider("b_range", bn + ": range (blocks)", 3, 20, 0.5f, c.getDouble(b + "range", 8)),
                slider("b_angle", bn + ": cone half-angle (degrees)", 10, 80, 5, c.getDouble(b + "angle-degrees", 40)),

                slider("m_dmg", mn + " (middle): explosion damage in hearts", 0, 20, 0.5f,
                        c.getDouble(m + "damage-hearts", 7)),
                slider("m_cd", mn + ": cooldown (seconds)", 1, 300, 1, c.getDouble(m + "cooldown-seconds", 90)),
                slider("m_dur", mn + ": pull duration (seconds)", 1, 30, 1, c.getDouble(m + "duration-seconds", 8)),
                slider("m_radius", mn + ": pull radius (blocks)", 4, 30, 1, c.getDouble(m + "radius", 14)),
                slider("m_expl", mn + ": explosion radius (blocks)", 1, 12, 0.5f,
                        c.getDouble(m + "explosion-radius", 5)),
                slider("m_pull", mn + ": pull speed", 0.1f, 1.0f, 0.05f, c.getDouble(m + "pull-speed", 0.45)),

                slider("r_dmg", rn + " (right): damage in hearts", 0, 20, 0.5f, c.getDouble(r + "damage-hearts", 4)),
                slider("r_cd", rn + ": cooldown (seconds)", 1, 300, 1, c.getDouble(r + "cooldown-seconds", 60)),
                slider("r_radius", rn + ": radius (blocks)", 3, 30, 1, c.getDouble(r + "radius", 10)),
                slider("r_slow", rn + ": slowness level", 1, 7, 1, c.getDouble(r + "slowness-level", 3)),
                slider("r_weak", rn + ": weakness level", 1, 5, 1, c.getDouble(r + "weakness-level", 1)),
                slider("r_secs", rn + ": effect duration (seconds)", 1, 60, 1, c.getDouble(r + "effect-seconds", 12))
        );
        return page("Gem abilities",
                "Left = double left click in the air. Middle = double right click with the gem in the offhand. "
                        + "Right = right click. Trusted players are never affected.",
                inputs, (view, p) -> {
                    FileConfiguration cfg = plugin.getConfig();
                    setNumber(view, cfg, "b_dmg", b + "damage-hearts", 0.5);
                    setNumber(view, cfg, "b_cd", b + "cooldown-seconds", 1);
                    setNumber(view, cfg, "b_range", b + "range", 0.5);
                    setNumber(view, cfg, "b_angle", b + "angle-degrees", 5);
                    setNumber(view, cfg, "m_dmg", m + "damage-hearts", 0.5);
                    setNumber(view, cfg, "m_cd", m + "cooldown-seconds", 1);
                    setNumber(view, cfg, "m_dur", m + "duration-seconds", 1);
                    setNumber(view, cfg, "m_radius", m + "radius", 1);
                    setNumber(view, cfg, "m_expl", m + "explosion-radius", 0.5);
                    setNumber(view, cfg, "m_pull", m + "pull-speed", 0.05);
                    setNumber(view, cfg, "r_dmg", r + "damage-hearts", 0.5);
                    setNumber(view, cfg, "r_cd", r + "cooldown-seconds", 1);
                    setNumber(view, cfg, "r_radius", r + "radius", 1);
                    setInt(view, cfg, "r_slow", r + "slowness-level");
                    setInt(view, cfg, "r_weak", r + "weakness-level");
                    setNumber(view, cfg, "r_secs", r + "effect-seconds", 1);
                });
    }

    private Dialog gemParticlesPage() {
        FileConfiguration c = plugin.getConfig();
        List<DialogInput> inputs = List.of(
                toggle("p_breath", "Particles: " + GemText.name(c, GemState.Slot.LEFT),
                        c.getBoolean("dragon-gem.abilities.breath.particles", true)),
                toggle("p_maw", "Particles: " + GemText.name(c, GemState.Slot.MIDDLE),
                        c.getBoolean("dragon-gem.abilities.maw.particles", true)),
                toggle("p_roar", "Particles: " + GemText.name(c, GemState.Slot.RIGHT),
                        c.getBoolean("dragon-gem.abilities.roar.particles", true)),
                slider("density", "Particle amount (1 = normal)", 0.2f, 3, 0.1f,
                        c.getDouble("dragon-gem.particles.density", 1.0)),
                slider("psize", "Particle size (1 = normal)", 0.5f, 3, 0.1f,
                        c.getDouble("dragon-gem.particles.size", 1.0)),
                textInput("primary", "Main particle color (hex, like #8A2BE2)",
                        c.getString("dragon-gem.particles.primary-color", "#8A2BE2")),
                textInput("secondary", "Second particle color (hex, like #0A0010)",
                        c.getString("dragon-gem.particles.secondary-color", "#0A0010"))
        );
        return page("Gem particles", "Turning particles off doesn't change what the abilities hit.",
                inputs, (view, p) -> {
                    FileConfiguration cfg = plugin.getConfig();
                    setBool(view, cfg, "p_breath", "dragon-gem.abilities.breath.particles");
                    setBool(view, cfg, "p_maw", "dragon-gem.abilities.maw.particles");
                    setBool(view, cfg, "p_roar", "dragon-gem.abilities.roar.particles");
                    setNumber(view, cfg, "density", "dragon-gem.particles.density", 0.1);
                    setNumber(view, cfg, "psize", "dragon-gem.particles.size", 0.1);
                    setHex(view, cfg, "primary", "dragon-gem.particles.primary-color");
                    setHex(view, cfg, "secondary", "dragon-gem.particles.secondary-color");
                });
    }

    private Dialog gemPassivesPage() {
        FileConfiguration c = plugin.getConfig();
        String cl = "dragon-gem.passives.crystal-link.";
        String ac = "dragon-gem.passives.end-autocrit.";
        List<DialogInput> inputs = List.of(
                toggle("cl_on", "End crystal link (beam, heal and mend armor)", c.getBoolean(cl + "enabled", true)),
                slider("cl_radius", "Crystal link radius (blocks)", 1, 16, 1, c.getDouble(cl + "radius", 7)),
                slider("cl_heal", "Healing per second (hearts)", 0, 10, 0.5f, c.getDouble(cl + "heal-hearts-per-second", 1)),
                slider("cl_mend", "Armor mending per second (durability)", 0, 20, 1, c.getDouble(cl + "mend-per-second", 2)),
                toggle("cl_stack", "Every crystal in range adds more healing", c.getBoolean(cl + "stack-per-crystal", false)),
                toggle("ac_on", "Autocrit", c.getBoolean(ac + "enabled", true)),
                toggle("ac_end", "Autocrit only in the End", c.getBoolean(ac + "end-only", true)),
                toggle("soulbound", "Soulbound (can't be dropped, stored or lost on death)",
                        c.getBoolean("dragon-gem.soulbound", true)),
                toggle("hud_on", "Show the Ready! / Active / time action bar", c.getBoolean("dragon-gem.hud.enabled", true)),
                slider("hud_ticks", "Action bar update speed (ticks)", 2, 20, 1, c.getDouble("dragon-gem.hud.update-ticks", 4)),
                slider("dc_ms", "Double click window (milliseconds)", 150, 1000, 50, c.getDouble("dragon-gem.double-click-ms", 400)),
                toggle("ignore_armor", "Ability damage ignores armor", c.getBoolean("dragon-gem.ignore-armor", true)),
                toggle("mobs", "Abilities also hit mobs", c.getBoolean("dragon-gem.affect-mobs", false)),
                toggle("roar_all", "The roar sound is heard by everyone on the server",
                        c.getBoolean("dragon-gem.roar-heard-by-everyone", true))
        );
        return page("Gem passives & general",
                "Soulbound only affects gems from now on; existing tooltips refresh when a new gem is given.",
                inputs, (view, p) -> {
                    FileConfiguration cfg = plugin.getConfig();
                    setBool(view, cfg, "cl_on", cl + "enabled");
                    setNumber(view, cfg, "cl_radius", cl + "radius", 1);
                    setNumber(view, cfg, "cl_heal", cl + "heal-hearts-per-second", 0.5);
                    setInt(view, cfg, "cl_mend", cl + "mend-per-second");
                    setBool(view, cfg, "cl_stack", cl + "stack-per-crystal");
                    setBool(view, cfg, "ac_on", ac + "enabled");
                    setBool(view, cfg, "ac_end", ac + "end-only");
                    setBool(view, cfg, "soulbound", "dragon-gem.soulbound");
                    setBool(view, cfg, "hud_on", "dragon-gem.hud.enabled");
                    setInt(view, cfg, "hud_ticks", "dragon-gem.hud.update-ticks");
                    setInt(view, cfg, "dc_ms", "dragon-gem.double-click-ms");
                    setBool(view, cfg, "ignore_armor", "dragon-gem.ignore-armor");
                    setBool(view, cfg, "mobs", "dragon-gem.affect-mobs");
                    setBool(view, cfg, "roar_all", "dragon-gem.roar-heard-by-everyone");
                });
    }

    // ------------------------------------------------------------------
    // Page + input helpers
    // ------------------------------------------------------------------

    private Dialog page(String title, String help, List<DialogInput> inputs, SaveHandler handler) {
        ActionButton save = ActionButton.create(
                Component.text("Save", NamedTextColor.GREEN),
                Component.text("Write config.yml and apply it now"),
                120,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player player)) {
                        return;
                    }
                    runOnMain(() -> {
                        try {
                            handler.save(view, player);
                            plugin.saveConfig();
                            plugin.reload();
                            player.sendMessage(Component.text("Saved and applied.", NamedTextColor.GREEN));
                        } catch (RuntimeException ex) {
                            player.sendMessage(Component.text("Could not save: " + ex.getMessage(), NamedTextColor.RED));
                        }
                        Bukkit.getScheduler().runTask(plugin, () -> player.showDialog(mainMenu()));
                    });
                }, ONCE));

        ActionButton back = ActionButton.create(
                Component.text("Back", NamedTextColor.GRAY),
                Component.text("Discard changes on this page"),
                120,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player player) {
                        Bukkit.getScheduler().runTask(plugin, () -> player.showDialog(mainMenu()));
                    }
                }, ONCE));

        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text(title, NamedTextColor.DARK_PURPLE))
                        .canCloseWithEscape(true)
                        .body(List.of(DialogBody.plainMessage(Component.text(help, NamedTextColor.GRAY))))
                        .inputs(inputs)
                        .build())
                .type(DialogType.confirmation(save, back)));
    }

    private void runOnMain(Runnable r) {
        if (Bukkit.isPrimaryThread()) {
            r.run();
        } else {
            Bukkit.getScheduler().runTask(plugin, r);
        }
    }

    private static DialogInput slider(String key, String label, float min, float max, float step, double current) {
        float initial = (float) Math.max(min, Math.min(max, current));
        return DialogInput.numberRange(key, 300, Component.text(label), "%s: %s", min, max, initial, step);
    }

    private static DialogInput toggle(String key, String label, boolean current) {
        return DialogInput.bool(key, Component.text(label), current, "true", "false");
    }

    private static DialogInput textInput(String key, String label, String current) {
        return DialogInput.text(key, 300, Component.text(label), true, current, 200, null);
    }

    private static void setNumber(DialogResponseView view, FileConfiguration cfg, String key, String path, double step) {
        Float f = view.getFloat(key);
        if (f == null) {
            return;
        }
        double v = Math.round(f / step) * step;
        cfg.set(path, Math.round(v * 1000.0) / 1000.0);
    }

    private static void setInt(DialogResponseView view, FileConfiguration cfg, String key, String path) {
        Float f = view.getFloat(key);
        if (f != null) {
            cfg.set(path, (int) Math.round(f));
        }
    }

    private static void setHex(DialogResponseView view, FileConfiguration cfg, String key, String path) {
        String t = view.getText(key);
        if (t == null) {
            return;
        }
        t = t.trim();
        if (!t.startsWith("#")) {
            t = "#" + t;
        }
        if (t.matches("#[0-9a-fA-F]{6}")) {
            cfg.set(path, t.toUpperCase());
        }
    }

    private static void setBool(DialogResponseView view, FileConfiguration cfg, String key, String path) {
        Boolean b = view.getBoolean(key);
        if (b != null) {
            cfg.set(path, b);
        }
    }
}
