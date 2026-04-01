package com.tuservidor.customnick.manager;

import com.tuservidor.customnick.CustomNick;
import com.tuservidor.customnick.config.ConfigManager;
import com.tuservidor.customnick.storage.NickStorage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.entity.Player;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Lógica de negocio del sistema de nicks.
 *
 * Soporta tres formatos de color (detección automática por presencia de '<'):
 *   1. Legacy básico   &a &b &c &l &r …
 *   2. Legacy hex      &#FF0000  &#00AAFF
 *   3. MiniMessage     <red>  <#FF0000>  <gradient:red:blue>  <rainbow>
 *
 * Las restricciones de longitud y colores se leen en tiempo real desde
 * ConfigManager, por lo que un /nick reload las aplica sin reiniciar.
 */
public class NickManager {

    // ── Regex ───────────────────────────────────────────────────────────────────

    // Caracteres permitidos en nicks legacy: letras, dígitos, _, & y # (hex)
    private static final Pattern LEGACY_VALID_CHARS =
            Pattern.compile("^[a-zA-Z0-9_&#]+$");

    // Elimina códigos de color legacy para medir la longitud visible real
    private static final Pattern LEGACY_COLOR_CODE =
            Pattern.compile("&#[0-9a-fA-F]{6}|&[0-9a-fA-FklmnorKLMNOR]");

    // ── Parsers Adventure ────────────────────────────────────────────────────────

    private static final LegacyComponentSerializer AMPERSAND =
            LegacyComponentSerializer.legacyAmpersand();

    /**
     * Parser MiniMessage seguro: solo tags cosméticos.
     * Tags peligrosos (click, hover, insertion, font…) son ignorados.
     */
    private static final MiniMessage SAFE_MM = MiniMessage.builder()
            .tags(TagResolver.builder()
                    .resolvers(
                            StandardTags.color(),
                            StandardTags.decorations(),
                            StandardTags.gradient(),
                            StandardTags.rainbow(),
                            StandardTags.reset()
                    )
                    .build())
            .build();

    // ── Estado ───────────────────────────────────────────────────────────────────

    private final CustomNick plugin;
    private final NickStorage storage;
    private final ConfigManager config;

    public NickManager(CustomNick plugin, NickStorage storage, ConfigManager config) {
        this.plugin = plugin;
        this.storage = storage;
        this.config  = config;
    }

    // ── API pública ──────────────────────────────────────────────────────────────

    /**
     * Valida y aplica un nuevo nick al jugador.
     *
     * La validación combina los permisos del jugador con los interruptores
     * globales de config.yml:
     *   - Para usar colores: permiso customnick.color  AND  colors.legacy-enabled: true
     *   - Para MiniMessage:  permiso customnick.minimessage  AND  colors.minimessage-enabled: true
     *
     * @param player           Jugador ejecutor
     * @param rawNick          Nick introducido (legacy o MiniMessage)
     * @param allowColors      Tiene el permiso customnick.color
     * @param allowMiniMessage Tiene el permiso customnick.minimessage
     */
    public NickResult setNick(Player player, String rawNick,
                              boolean allowColors, boolean allowMiniMessage) {
        // Config actúa como interruptor global; permiso como control por jugador
        boolean canLegacy = allowColors && config.isLegacyColorsEnabled();
        boolean canMM     = allowMiniMessage && config.isMiniMessageEnabled();

        return applyNick(player, rawNick, canLegacy, canMM);
    }

    /**
     * Versión admin: colores y MiniMessage siempre activos
     * independientemente de los interruptores de config.
     * El admin sigue respetando los límites de longitud.
     */
    public NickResult setNickAdmin(Player target, String rawNick) {
        return applyNick(target, rawNick, true, true);
    }

    /** Resetea el nick al nombre de usuario original de Minecraft. */
    public void resetNick(Player player) {
        storage.removeNick(player.getUniqueId());
        Component username = Component.text(player.getName());
        player.displayName(username);
        player.playerListName(username);
    }

    /**
     * Aplica el nick guardado al conectarse el jugador.
     *  - Con nick guardado → aplica el nick personalizado
     *  - Sin nick guardado → fuerza displayName = username
     */
    public void applyStoredNick(Player player) {
        UUID uuid = player.getUniqueId();
        if (storage.hasNick(uuid)) {
            applyComponent(player, deserializeRaw(storage.getNick(uuid)));
        } else {
            Component username = Component.text(player.getName());
            player.displayName(username);
            player.playerListName(username);
        }
    }

    /**
     * Deserializa un nick raw detectando el formato automáticamente.
     * Método estático para uso externo (CustomNickExpansion, NickCommand).
     */
    public static Component deserializeRaw(String raw) {
        if (raw == null || raw.isBlank()) return Component.empty();
        return raw.contains("<")
                ? SAFE_MM.deserialize(raw)
                : AMPERSAND.deserialize(raw);
    }

    public NickStorage getStorage() {
        return storage;
    }

    // ── Lógica interna ───────────────────────────────────────────────────────────

    /**
     * Núcleo de validación y aplicación, compartido por setNick y setNickAdmin.
     *
     * @param canLegacy  Puede usar códigos legacy (permiso + config combinados)
     * @param canMM      Puede usar MiniMessage (permiso + config combinados)
     */
    private NickResult applyNick(Player player, String rawNick,
                                 boolean canLegacy, boolean canMM) {
        if (rawNick == null || rawNick.isBlank()) return NickResult.EMPTY;

        // ── Rama MiniMessage (presencia de '<') ──────────────────────────────
        if (rawNick.contains("<")) {
            if (!canMM) {
                // Distingue si el problema es config o permiso
                return config.isMiniMessageEnabled()
                        ? NickResult.NO_PERMISSION_MINIMESSAGE
                        : NickResult.MINIMESSAGE_DISABLED;
            }

            String visible = SAFE_MM.stripTags(rawNick);
            if (visible.isBlank()) return NickResult.EMPTY;

            NickResult lengthCheck = checkLength(visible);
            if (lengthCheck != null) return lengthCheck;

            applyComponent(player, SAFE_MM.deserialize(rawNick));
            storage.setNick(player.getUniqueId(), rawNick);
            return NickResult.SUCCESS;
        }

        // ── Rama legacy (&codes + &#hex) ──────────────────────────────────────
        if (!LEGACY_VALID_CHARS.matcher(rawNick).matches()) return NickResult.INVALID_CHARS;

        String visible = LEGACY_COLOR_CODE.matcher(rawNick).replaceAll("");
        if (visible.isBlank()) return NickResult.EMPTY;

        NickResult lengthCheck = checkLength(visible);
        if (lengthCheck != null) return lengthCheck;

        // Sin permiso/config de color → texto plano (sin códigos)
        String finalNick = canLegacy ? rawNick : visible;

        // Si tenía códigos pero no puede usarlos, avisar que se quitaron
        boolean stripped = !finalNick.equals(rawNick);
        applyComponent(player, AMPERSAND.deserialize(finalNick));
        storage.setNick(player.getUniqueId(), finalNick);

        return stripped ? NickResult.SUCCESS_COLORS_STRIPPED : NickResult.SUCCESS;
    }

    /**
     * Comprueba los límites de longitud leídos desde config.
     * @return null si es válido, o el NickResult de error correspondiente
     */
    private NickResult checkLength(String visible) {
        if (visible.length() < config.getMinLength()) return NickResult.TOO_SHORT;
        if (visible.length() > config.getMaxLength()) return NickResult.TOO_LONG;
        return null;
    }

    private void applyComponent(Player player, Component component) {
        player.displayName(component);
        player.playerListName(component);
    }

    // ── Enum de resultados ────────────────────────────────────────────────────────

    public enum NickResult {
        /** Nick aplicado correctamente. */
        SUCCESS,
        /** Nick aplicado, pero los códigos de color fueron eliminados por falta de permiso/config. */
        SUCCESS_COLORS_STRIPPED,
        /** Nick vacío o formado solo por códigos/tags. */
        EMPTY,
        /** Menor que nick.min-length. */
        TOO_SHORT,
        /** Mayor que nick.max-length. */
        TOO_LONG,
        /** Caracteres inválidos en modo legacy. */
        INVALID_CHARS,
        /** Intentó usar MiniMessage sin permiso customnick.minimessage. */
        NO_PERMISSION_MINIMESSAGE,
        /** MiniMessage deshabilitado globalmente en config.yml. */
        MINIMESSAGE_DISABLED
    }
}
