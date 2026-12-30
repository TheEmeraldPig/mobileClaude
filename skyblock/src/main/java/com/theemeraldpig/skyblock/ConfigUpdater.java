package com.theemeraldpig.skyblock;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiPredicate;
import java.util.function.Function;

/**
 * Reads config files and brings ones from an older version up to date.
 *
 * known.json lists every default entry a player has been given before. An update adds only defaults that aren't
 * in it, so changed prices stay changed and deleted entries stay deleted. The old file is kept in backup/.
 */
final class ConfigUpdater {
    private final Path dir;
    private final Gson gson;
    private final List<String> problems;
    private Set<String> known;
    private boolean fromFirstVersion;
    /** Some file couldn't be read, so nothing can be marked as handed out yet. */
    private boolean failed;
    private final Set<String> offered = new TreeSet<>();

    ConfigUpdater(Path dir, Gson gson, List<String> problems) {
        this.dir = dir;
        this.gson = gson;
        this.problems = problems;
        try {
            Path file = dir.resolve("known.json");
            if (Files.exists(file)) known = gson.fromJson(Files.readString(file), new TypeToken<TreeSet<String>>() {}.getType());
        } catch (Exception e) {
            problems.add("known.json could not be read: " + e.getMessage());
        }
        // Version 1.0.0 didn't write known.json. It knew everything that isn't marked as newer.
        if (known == null) {
            known = new TreeSet<>();
            fromFirstVersion = true;
        }
    }

    /** Merge adds missing entries to the first value from the second and says whether it changed anything. */
    <T> T read(String name, Type type, T defaults, BiPredicate<T, T> merge) {
        Path file = dir.resolve(name);
        try {
            if (!Files.exists(file)) {
                if (merge != null) merge.test(defaults, defaults);
                write(file, defaults);
                return defaults;
            }
            String text = Files.readString(file);
            T value = gson.fromJson(text, type);
            if (value == null) {
                failed = true;
                problems.add(name + " is empty; using the defaults");
                return defaults;
            }
            JsonElement before = JsonParser.parseString(text);
            boolean changed = merge != null ? merge.test(value, defaults)
                : !gson.toJsonTree(value).getAsJsonObject().keySet().equals(before.getAsJsonObject().keySet());
            if (changed) {
                Path backup = dir.resolve("backup").resolve(name.replace(".json", "-" + System.currentTimeMillis() + ".json"));
                Files.createDirectories(backup.getParent());
                Files.copy(file, backup);
                write(file, value);
                SkyblockMod.LOG.info("Added new entries to {}; the old file is {}", name, backup);
            }
            return value;
        } catch (Exception e) {
            // The file is left alone so the player can fix it.
            failed = true;
            problems.add(name + " could not be read, using the defaults: " + e.getMessage());
            return defaults;
        }
    }

    private void write(Path file, Object value) throws IOException {
        Files.createDirectories(dir);
        // Written next to the file first, so a crash can't leave half of it.
        Path temp = dir.resolve(file.getFileName() + ".tmp");
        Files.writeString(temp, gson.toJson(value));
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
    }

    /** True for a default this player has never had. */
    private boolean isNew(String key) {
        offered.add(key);
        return fromFirstVersion ? Defaults.addedSinceFirstVersion(key) : !known.contains(key);
    }

    <T> boolean mergeById(String prefix, List<T> mine, List<T> defaults, Function<T, String> id) {
        boolean changed = false;
        for (T d : new ArrayList<>(defaults)) {
            if (!isNew(prefix + id.apply(d)) || mine.stream().anyMatch(m -> m != null && id.apply(d).equals(id.apply(m)))) continue;
            mine.add(d);
            changed = true;
        }
        return changed;
    }

    boolean mergeShop(List<Config.Category> mine, List<Config.Category> defaults) {
        // A whole new category comes with its items.
        boolean changed = mergeById("shop:", mine, defaults, c -> c.id);
        for (Config.Category d : defaults) {
            Config.Category m = mine.stream().filter(c -> c != null && d.id.equals(c.id)).findFirst().orElse(null);
            for (Config.ShopItem i : new ArrayList<>(d.items)) {
                if (!isNew("shop:" + d.id + "/" + i.key()) || m == null || m.items == null) continue;
                if (m.items.stream().anyMatch(x -> x != null && i.key().equals(x.key()))) continue;
                m.items.add(i);
                changed = true;
            }
        }
        return changed;
    }

    /** Rewards are followed one by one since 1.4.0. Before that a file has every default that isn't marked late. */
    boolean mergeCrates(List<Config.Crate> mine, List<Config.Crate> defaults) {
        boolean changed = mergeById("crate:", mine, defaults, c -> c.id);
        for (Config.Crate d : defaults) {
            String prefix = "crate:" + d.id + "/";
            boolean followed = known.stream().anyMatch(k -> k.startsWith(prefix));
            Config.Crate m = mine.stream().filter(c -> c != null && d.id.equals(c.id)).findFirst().orElse(null);
            for (Config.Reward r : new ArrayList<>(d.rewards)) {
                offered.add(prefix + r.key());
                if (followed ? known.contains(prefix + r.key()) : !r.late) continue;
                if (m == null || m.rewards == null || m.rewards.stream().anyMatch(x -> x != null && x.key().equals(r.key()))) continue;
                m.rewards.add(r);
                changed = true;
            }
        }
        return changed;
    }

    void finish() {
        if (failed || !fromFirstVersion && known.containsAll(offered)) return;
        known.addAll(offered);
        try {
            write(dir.resolve("known.json"), known);
        } catch (IOException e) {
            problems.add("known.json could not be written: " + e.getMessage());
        }
    }
}
