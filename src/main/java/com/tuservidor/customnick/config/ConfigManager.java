package com.tuservidor.customnick.config;

import com.tuservidor.customnick.CustomNick;

/**
 * Lee y expone los valores de config.yml.
 *
 * Uso:
 *   configManager.getMinLength()           → mínimo de chars visibles
 *   configManager.getMaxLength()           → máximo de chars visibles
 *   configManager.isLegacyColorsEnabled()  → colores &a/&#hex habilitados
 *   configManager.isMiniMessageEnabled()   → tags MiniMessage habilitados
 *
 * Los valores se cachean en memoria al cargar/recargar.
 * Para refrescarlos sin reiniciar el servidor usa reload().
 */
public class ConfigManager {

    private final CustomNick plugin;

    // ── Valores cacheados ───────────────────────────────────────────────────────

    private int minLength;
    private int maxLength;
    private boolean legacyColorsEnabled;
    private boolean miniMessageEnabled;

    public ConfigManager(CustomNick plugin) {
        this.plugin = plugin;
        load();
    }

    // ── Carga ───────────────────────────────────────────────────────────────────

    /**
     * (Re)carga config.yml y actualiza la caché interna.
     * Aplica correcciones automáticas si los valores son inválidos.
     */
    public void load() {
        plugin.reloadConfig();

        minLength = plugin.getConfig().getInt("nick.min-length", 3);
        maxLength = plugin.getConfig().getInt("nick.max-length", 16);
        legacyColorsEnabled  = plugin.getConfig().getBoolean("colors.legacy-enabled", true);
        miniMessageEnabled   = plugin.getConfig().getBoolean("colors.minimessage-enabled", true);

        // Correcciones de seguridad para evitar valores absurdos
        if (minLength < 1)            minLength = 1;
        if (maxLength < 1)            maxLength = 1;
        if (maxLength < minLength)    maxLength = minLength;
        if (maxLength > 64)           maxLength = 64;   // techo duro razonable

        plugin.getLogger().info(String.format(
                "Config cargada — min: %d, max: %d, legacy-colors: %s, minimessage: %s",
                minLength, maxLength, legacyColorsEnabled, miniMessageEnabled
        ));
    }

    // ── Getters ─────────────────────────────────────────────────────────────────

    /** Mínimo de caracteres visibles requeridos en el nick. */
    public int getMinLength() {
        return minLength;
    }

    /** Máximo de caracteres visibles permitidos en el nick. */
    public int getMaxLength() {
        return maxLength;
    }

    /**
     * Interruptor global para colores legacy (&a, &#hex).
     * Si es false nadie puede usarlos, independientemente del permiso.
     */
    public boolean isLegacyColorsEnabled() {
        return legacyColorsEnabled;
    }

    /**
     * Interruptor global para tags MiniMessage.
     * Si es false nadie puede usarlos, independientemente del permiso.
     */
    public boolean isMiniMessageEnabled() {
        return miniMessageEnabled;
    }
}
