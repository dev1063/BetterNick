package com.tuservidor.customnick.placeholder;

import com.tuservidor.customnick.CustomNick;
import com.tuservidor.customnick.manager.NickManager;
import com.tuservidor.customnick.storage.NickStorage;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Expansión de PlaceholderAPI para CustomNick.
 *
 * Placeholders disponibles:
 * ┌──────────────────────────────────────────────────────────────────┐
 * │  %customnick_nick%          Nick con §colores listo para usar    │
 * │                             (o nombre real si no tiene nick)     │
 * │                                                                  │
 * │  %customnick_nick_raw%      Nick tal como se guardó (&códigos)   │
 * │                             (o nombre real si no tiene nick)     │
 * │                                                                  │
 * │  %customnick_hasNick%       "true" o "false"                     │
 * └──────────────────────────────────────────────────────────────────┘
 *
 * Compatibilidad verificada:
 *  - LPC (Chat formatter)          → usa %customnick_nick%
 *  - TAB (Tab list / nametag)      → usa %customnick_nick%
 *  - FeatherBoard / CMI / etc.     → usa cualquiera de los anteriores
 *
 * La expansión usa persist() = true para sobrevivir a /papi reload
 * sin desregistrarse. Soporta jugadores offline (OfflinePlayer).
 */
public class CustomNickExpansion extends PlaceholderExpansion {

    /**
     * Serializa un Component Adventure a String con §-colores.
     * Necesario para que plugins legacy (LPC, TAB…) reciban un String
     * que entiendan directamente sin procesar la representación interna.
     *
     * La deserialización (raw → Component) se delega a NickManager.deserializeRaw()
     * que detecta automáticamente si el nick es legacy (&) o MiniMessage (<>).
     */
    private static final LegacyComponentSerializer SECTION_SERIALIZER =
            LegacyComponentSerializer.legacySection();

    private final CustomNick plugin;
    private final NickStorage storage;

    public CustomNickExpansion(CustomNick plugin, NickStorage storage) {
        this.plugin = plugin;
        this.storage = storage;
    }

    // ── Metadatos de la expansión ──────────────────────────────────────────────

    @Override
    public @NotNull String getIdentifier() {
        return "customnick";
    }

    @Override
    public @NotNull String getAuthor() {
        return String.join(", ", plugin.getDescription().getAuthors());
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getDescription().getVersion();
    }

    /**
     * true  → la expansión NO se desregistra al hacer /papi reload.
     * Necesario porque la instancia la gestiona el propio plugin.
     */
    @Override
    public boolean persist() {
        return true;
    }

    /**
     * true  → acepta OfflinePlayer (jugadores que no están en línea).
     * TAB y algunos otros plugins consultan placeholders de jugadores
     * que pueden estar offline (p.ej. en el historial del tab-list).
     */
    @Override
    public boolean canRegisterAsDependency() {
        return true;
    }

    // ── Resolución de placeholders ─────────────────────────────────────────────

    /**
     * Se llama para cualquier %customnick_<params>%.
     *
     * @param player Jugador (puede ser OfflinePlayer sin sesión activa)
     * @param params El texto después de "customnick_", en minúsculas
     * @return El valor del placeholder, nunca null (devuelve "" si no aplica)
     */
    @Override
    public @Nullable String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null) return "";

        return switch (params.toLowerCase()) {

            // ── %customnick_nick% ──────────────────────────────────────────────
            // Nick con §-colores listo para insertar en cualquier formato.
            // Ejemplo de salida: "§aHeroeName" o "§cAdmin§r"
            case "nick" -> {
                String raw = storage.getNick(player.getUniqueId());
                if (raw == null || raw.isBlank()) {
                    yield player.getName() != null ? player.getName() : "";
                }
                // NickManager.deserializeRaw detecta automáticamente el formato:
                //   legacy (&a, &#FF0000) → LegacyComponentSerializer
                //   MiniMessage (<red>, <gradient:…>) → MiniMessage parser seguro
                // Luego se serializa a §-códigos para compatibilidad con plugins legacy.
                yield SECTION_SERIALIZER.serialize(NickManager.deserializeRaw(raw));
            }

            // ── %customnick_nick_raw% ──────────────────────────────────────────
            // Nick tal como está guardado en nicks.yml (con &-códigos).
            // Útil si el plugin de destino traduce & por su cuenta (p.ej. algunos
            // scripts de LPC o configuraciones de TAB con legacy-color: true).
            case "nick_raw" -> {
                String raw = storage.getNick(player.getUniqueId());
                if (raw == null || raw.isBlank()) {
                    yield player.getName() != null ? player.getName() : "";
                }
                yield raw;
            }

            // ── %customnick_hasNick% ───────────────────────────────────────────
            // "true" si el jugador tiene un nick activo, "false" si no.
            // Útil para condiciones en plugins como CMI o lógica de formato.
            case "hasnick" -> String.valueOf(storage.hasNick(player.getUniqueId()));

            // Placeholder desconocido → null (PAPI no reemplaza la cadena)
            default -> null;
        };
    }
}
