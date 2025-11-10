package com.gmail.bobason01.hitmanager;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.stream.Collectors;

public final class HitManager extends JavaPlugin implements Listener, TabCompleter {

    private int playerTicks;
    private int entityTicks;
    private boolean playerEnabled;
    private boolean entityEnabled;
    private final int[] entityTickCache = new int[EntityType.values().length];
    private final Queue<LivingEntity> updateQueue = new ConcurrentLinkedQueue<>();

    private final List<String> baseSubCommands = List.of("reload");

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();

        Bukkit.getPluginManager().registerEvents(this, this);

        // Periodically reset invulnerability (registered once)
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            LivingEntity living;
            while ((living = updateQueue.poll()) != null) {
                int delay = living instanceof Player ? playerTicks
                        : entityTickCache[living.getType().ordinal()];
                if (delay < 0) continue;
                living.setMaximumNoDamageTicks(delay);
                living.setNoDamageTicks(delay);
            }
        }, 1L, 1L);

        // Register command
        Objects.requireNonNull(getCommand("hitmanager")).setExecutor((sender, command, label, args) -> {
            if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
                reloadConfig();
                loadSettings();
                sender.sendMessage(ChatColor.GREEN + "[HitManager] Configuration has been reloaded.");
                return true;
            }
            sender.sendMessage(ChatColor.YELLOW + "Usage: /hitmanager reload");
            return true;
        });

        // Register tab completer
        getCommand("hitmanager").setTabCompleter(this);
    }

    private void loadSettings() {
        FileConfiguration config = getConfig();

        playerTicks = config.getInt("player-invul-ticks", 40);
        entityTicks = config.getInt("entity-invul-ticks", 40);

        playerEnabled = playerTicks >= 0;
        entityEnabled = entityTicks >= 0;

        Arrays.fill(entityTickCache, entityTicks);
        if (config.isConfigurationSection("entity-types")) {
            for (String key : config.getConfigurationSection("entity-types").getKeys(false)) {
                try {
                    EntityType type = EntityType.valueOf(key.toUpperCase());
                    entityTickCache[type.ordinal()] = config.getInt("entity-types." + key, entityTicks);
                } catch (IllegalArgumentException ignored) {}
            }
        }

        getLogger().info("[HitManager] Settings updated: player=" + playerTicks + ", entity=" + entityTicks);
    }

    @EventHandler
    public void onEntityDamage(EntityDamageEvent event) {
        Entity entity = event.getEntity();
        if (!(entity instanceof LivingEntity living)) return;

        if (entity instanceof Player) {
            if (!playerEnabled) return;
            updateQueue.add(living);
        } else {
            if (!entityEnabled) return;
            updateQueue.add(living);
        }
    }

    // Tab completion for Spigot
    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 1)
            return baseSubCommands.stream()
                    .filter(s -> s.toLowerCase().startsWith(args[0].toLowerCase()))
                    .collect(Collectors.toList());

        if (args.length == 2 && args[0].equalsIgnoreCase("set"))
            return Arrays.stream(EntityType.values())
                    .map(Enum::name)
                    .filter(name -> name.toLowerCase().startsWith(args[1].toLowerCase()))
                    .limit(50)
                    .collect(Collectors.toList());

        return Collections.emptyList();
    }
}
