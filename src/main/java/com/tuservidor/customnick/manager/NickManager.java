package com.tuservidor.customnick.manager;

import com.tuservidor.customnick.CustomNick;
import com.tuservidor.customnick.storage.NickStorage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.entity.Player;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Lógica de negocio del sistema de nicks.
 *
 * Responsabilidades:
 *  - Validar el nick (longitud, caracteres)
 *  - Aplicar el nick al jugador (display name, tab list)
 *  - Delegar la persistencia a {@link NickStorage}
 */
public class NickManager {

    // ── Constantes de validación ───────────────────────────────────────────────

    /** Máximo de caracteres visibles (sin contar códigos de color). */
    private static final int MAX_VISIBLE_LENGTH = 16;

    /**
     * Caracteres permitidos en el nick:
     *  - Letras a-z / A-Z
     *  - Dígitos 0-9
     *  - Guion bajo _
     *  - & para códigos de color legacy (&a, &b… &l, &r…)
     *  - # para colores hex legacy (&#RRGGBB)
     */
    private static final Pattern VALID_CHARS = Pattern.compile("^[a-zA-Z0-9_&#]+$");

    /**
     * Regex para eliminar TODOS los códigos de color y medir la longitud real:
     *  - Hex legacy:    &#RRGGBB  (7 chars → 0)
     *  - Legacy normal: &X        (2 chars → 0)
     */
    private static final Pattern COLOR_CODE =
            Pattern.compile("&#[0-9a-fA-F]{6}|&[0-9a-fA-FklmnorKLMNOR]");

    // ── Serializador Adventure ─────────────────────────────────────────────────

    /** Traduce &a → §a, &l → §l, etc. */
    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.legacyAmpersand();

    // ── Estado ─────────────────────────────────────────────────────────────────

    private final CustomNick plugin;
    private final NickStorage storage;

    public NickManager(CustomNick plugin, NickStorage storage) {
        this.plugin = plugin;
        this.storage = storage;
    }

    // ── API pública ────────────────────────────────────────────────────────────

    /**
     * Valida y aplica un nuevo nick al jugador.
     *
     * @param player      Jugador que ejecuta el comando
     * @param rawNick     Nick introducido (puede incluir &codes)
     * @param allowColors Si el jugador tiene permiso de color
     * @return Resultado de la operación
     */
    public NickResult setNick(Player player, String rawNick, boolean allowColors) {
        // 1. No vacío
        if (rawNick == null || rawNick.isBlank()) {
            return NickResult.EMPTY;
        }

        // 2. Caracteres válidos
        if (!VALID_CHARS.matcher(rawNick).matches()) {
            return NickResult.INVALID_CHARS;
        }

        // 3. Longitud visible (sin códigos de color)
        String visible = COLOR_CODE.matcher(rawNick).replaceAll("");
        if (visible.isBlank()) {
            return NickResult.EMPTY;
        }
        if (visible.length() > MAX_VISIBLE_LENGTH) {
            return NickResult.TOO_LONG;
        }

        // 4. Si no tiene permiso de color, descartamos los &codes
        String finalNick = allowColors ? rawNick : visible;

        // 5. Aplicar y guardar
        applyNick(player, finalNick);
        storage.setNick(player.getUniqueId(), finalNick);
        return NickResult.SUCCESS;
    }

    /**
     * Resetea el nick del jugador a su nombre original de Minecraft.
     *
     * @param player Jugador a resetear
     */
    public void resetNick(Player player) {
        storage.removeNick(player.getUniqueId());
        applyDefaultName(player);
    }

    /**
     * Aplica el nick almacenado al jugador si existe (usado en el join).
     *
     * @param player Jugador que acaba de conectarse
     */
    public void applyStoredNick(Player player) {
        UUID uuid = player.getUniqueId();
        if (storage.hasNick(uuid)) {
            applyNick(player, storage.getNick(uuid));
        }
    }

    /**
     * Admin: cambia el nick de otro jugador (los colores siempre permitidos).
     *
     * @param target  Jugador objetivo
     * @param rawNick Nick a asignar
     * @return Resultado de la operación
     */
    public NickResult setNickAdmin(Player target, String rawNick) {
        return setNick(target, rawNick, true);
    }

    // ── Métodos privados ───────────────────────────────────────────────────────

    /**
     * Aplica el nick como:
     *  - Display name (chat, muerte, etc.)
     *  - Tab list (player list name)
     *
     * Usa Adventure API para compatibilidad con Paper 1.21.
     */
    private void applyNick(Player player, String nick) {
        Component component = LEGACY.deserialize(nick);
        player.displayName(component);
        player.playerListName(component);
    }

    /** Restaura nombre por defecto usando el username real de Minecraft. */
    private void applyDefaultName(Player player) {
        Component defaultName = Component.text(player.getName());
        player.displayName(defaultName);
        player.playerListName(defaultName);
    }

    // ── Enum de resultados ─────────────────────────────────────────────────────

    /**
     * Posibles resultados de un intento de cambio de nick.
     */
    public enum NickResult {
        /** Nick aplicado correctamente. */
        SUCCESS,
        /** Nick vacío o solo códigos de color. */
        EMPTY,
        /** Nick supera los 16 caracteres visibles. */
        TOO_LONG,
        /** Nick contiene caracteres no permitidos. */
        INVALID_CHARS
    }
}
