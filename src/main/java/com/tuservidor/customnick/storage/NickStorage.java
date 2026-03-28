package com.tuservidor.customnick.storage;

import com.tuservidor.customnick.CustomNick;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Gestiona la persistencia de los nicks en nicks.yml.
 * Formato interno: nicks.<UUID> = <nick con posibles &codes>
 *
 * Los datos se guardan automáticamente en cada operación de escritura
 * y también en onDisable() del plugin.
 */
public class NickStorage {

    private final CustomNick plugin;
    private File dataFile;

    /** Caché en memoria: UUID → nick raw (puede contener &codes) */
    private final Map<UUID, String> nicks = new HashMap<>();

    public NickStorage(CustomNick plugin) {
        this.plugin = plugin;
    }

    // ── Ciclo de vida ──────────────────────────────────────────────────────────

    /**
     * Carga nicks.yml en la caché interna.
     * Si el archivo no existe lo crea vacío.
     */
    public void load() {
        // Crear carpeta del plugin si no existe
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }

        dataFile = new File(plugin.getDataFolder(), "nicks.yml");

        if (!dataFile.exists()) {
            try {
                dataFile.createNewFile();
                plugin.getLogger().info("nicks.yml creado en " + dataFile.getPath());
            } catch (IOException e) {
                plugin.getLogger().severe("No se pudo crear nicks.yml: " + e.getMessage());
                return;
            }
        }

        FileConfiguration config = YamlConfiguration.loadConfiguration(dataFile);
        nicks.clear();

        if (config.isConfigurationSection("nicks")) {
            for (String key : config.getConfigurationSection("nicks").getKeys(false)) {
                try {
                    UUID uuid = UUID.fromString(key);
                    String nick = config.getString("nicks." + key);
                    if (nick != null && !nick.isBlank()) {
                        nicks.put(uuid, nick);
                    }
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("UUID inválido en nicks.yml ignorado: " + key);
                }
            }
        }

        plugin.getLogger().info("Cargados " + nicks.size() + " nick(s) desde nicks.yml.");
    }

    /**
     * Persiste toda la caché en nicks.yml.
     * Se llama automáticamente en set/remove y en onDisable.
     */
    public void save() {
        if (dataFile == null) return;

        FileConfiguration config = new YamlConfiguration();
        for (Map.Entry<UUID, String> entry : nicks.entrySet()) {
            config.set("nicks." + entry.getKey().toString(), entry.getValue());
        }

        try {
            config.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().severe("No se pudo guardar nicks.yml: " + e.getMessage());
        }
    }

    // ── API pública ────────────────────────────────────────────────────────────

    /**
     * Guarda o actualiza el nick de un jugador y persiste el archivo.
     *
     * @param uuid UUID del jugador
     * @param nick Nick raw (puede contener &codes)
     */
    public void setNick(UUID uuid, String nick) {
        nicks.put(uuid, nick);
        save();
    }

    /**
     * Elimina el nick guardado de un jugador y persiste el archivo.
     *
     * @param uuid UUID del jugador
     */
    public void removeNick(UUID uuid) {
        nicks.remove(uuid);
        save();
    }

    /**
     * Retorna el nick raw guardado, o {@code null} si no tiene ninguno.
     *
     * @param uuid UUID del jugador
     */
    public String getNick(UUID uuid) {
        return nicks.get(uuid);
    }

    /**
     * Indica si el jugador tiene un nick personalizado guardado.
     *
     * @param uuid UUID del jugador
     */
    public boolean hasNick(UUID uuid) {
        return nicks.containsKey(uuid);
    }
}
