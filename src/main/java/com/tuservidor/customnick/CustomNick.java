package com.tuservidor.customnick;

import com.tuservidor.customnick.command.NickCommand;
import com.tuservidor.customnick.config.ConfigManager;
import com.tuservidor.customnick.listener.PlayerJoinListener;
import com.tuservidor.customnick.manager.NickManager;
import com.tuservidor.customnick.placeholder.CustomNickExpansion;
import com.tuservidor.customnick.storage.NickStorage;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Clase principal del plugin CustomNick.
 * Inicializa config, almacenamiento, manager, comandos y listeners.
 */
public class CustomNick extends JavaPlugin {

    private ConfigManager configManager;
    private NickStorage nickStorage;
    private NickManager nickManager;

    @Override
    public void onEnable() {
        // 1. Copiar config.yml por defecto si no existe y cargar valores
        saveDefaultConfig();
        configManager = new ConfigManager(this);

        // 2. Almacenamiento persistente (nicks.yml)
        nickStorage = new NickStorage(this);
        nickStorage.load();

        // 3. Manager con acceso a config y storage
        nickManager = new NickManager(this, nickStorage, configManager);

        // 4. Registrar comando /nick
        PluginCommand nickCmd = getCommand("nick");
        if (nickCmd != null) {
            NickCommand executor = new NickCommand(this, nickManager);
            nickCmd.setExecutor(executor);
            nickCmd.setTabCompleter(executor);
        } else {
            getLogger().severe("No se encontró el comando 'nick' en plugin.yml. El plugin no funcionará.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        // 5. Listener de join: restaura nick o fuerza displayName = username
        getServer().getPluginManager().registerEvents(
                new PlayerJoinListener(nickManager), this
        );

        // 6. PlaceholderAPI (opcional)
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new CustomNickExpansion(this, nickStorage).register();
            getLogger().info("PlaceholderAPI detectado — placeholders registrados.");
        }

        getLogger().info("CustomNick v" + getDescription().getVersion() + " habilitado.");
    }

    @Override
    public void onDisable() {
        if (nickStorage != null) nickStorage.save();
        getLogger().info("CustomNick deshabilitado. Datos guardados.");
    }

    // ── Getters ─────────────────────────────────────────────────────────────────

    public ConfigManager getConfigManager() { return configManager; }
    public NickStorage   getNickStorage()   { return nickStorage; }
    public NickManager   getNickManager()   { return nickManager; }
}
