package com.tuservidor.customnick;

import com.tuservidor.customnick.command.NickCommand;
import com.tuservidor.customnick.listener.PlayerJoinListener;
import com.tuservidor.customnick.manager.NickManager;
import com.tuservidor.customnick.placeholder.CustomNickExpansion;
import com.tuservidor.customnick.storage.NickStorage;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Clase principal del plugin CustomNick.
 * Inicializa almacenamiento, manager, comandos y listeners.
 */
public class CustomNick extends JavaPlugin {

    private NickStorage nickStorage;
    private NickManager nickManager;

    @Override
    public void onEnable() {
        // 1. Almacenamiento persistente (nicks.yml)
        nickStorage = new NickStorage(this);
        nickStorage.load();

        // 2. Manager que contiene la lógica de negocio
        nickManager = new NickManager(this, nickStorage);

        // 3. Registrar comando /nick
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

        // 4. Registrar listener de join para restaurar el nick al reconectar.
        // No se necesita un listener de chat: Paper 1.19+ obtiene el displayName
        // directamente con player.displayName() al construir el evento de chat
        // (ChatProcessor.java), por lo que setear displayName() en applyNick()
        // es suficiente para que el nick aparezca en chat, tab-list y muerte.
        getServer().getPluginManager().registerEvents(
                new PlayerJoinListener(nickManager), this
        );

        // 5. Registrar expansión de PlaceholderAPI si está instalado
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new CustomNickExpansion(this, nickStorage).register();
            getLogger().info("PlaceholderAPI encontrado. Placeholders registrados: %customnick_nick%, %customnick_nick_raw%, %customnick_hasNick%");
        } else {
            getLogger().info("PlaceholderAPI no encontrado. Los placeholders no estarán disponibles (opcional).");
        }

        getLogger().info("CustomNick v" + getDescription().getVersion() + " habilitado correctamente.");
    }

    @Override
    public void onDisable() {
        // Guardar datos al deshabilitar (por si se cambiaron en memoria)
        if (nickStorage != null) {
            nickStorage.save();
        }
        getLogger().info("CustomNick deshabilitado. Datos guardados.");
    }

    // ── Getters ────────────────────────────────────────────────────────────────

    public NickStorage getNickStorage() {
        return nickStorage;
    }

    public NickManager getNickManager() {
        return nickManager;
    }
}
