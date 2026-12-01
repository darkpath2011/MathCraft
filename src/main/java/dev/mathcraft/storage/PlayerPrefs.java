package dev.mathcraft.storage;

import dev.mathcraft.canvas.Recipe;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * PlayerPrefs stores the personal defaults that /math settings writes.
 * A null field means "use the server config". The map is read on the server
 * thread when a command builds a recipe.
 */
public final class PlayerPrefs {
    private final Map<UUID, Pref> prefs = new HashMap<>();

    /** The mutable preference row for this player, created on first use. */
    public Pref get(UUID id) {
        return prefs.computeIfAbsent(id, ignored -> new Pref());
    }

    public Map<UUID, Pref> all() {
        return prefs;
    }

    /** One player's overrides. Null means the config default still applies. */
    public static final class Pref {
        public Double radius;
        public Double step;
        public Double scale;
        public Double speed;
        public String color;
        public Recipe.Mode mode;
    }
}
