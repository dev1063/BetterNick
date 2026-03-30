package com.tuservidor.customnick.manager;

import com.tuservidor.customnick.CustomNick;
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
 * Soporta tres formatos de color:
 *
 *  1. Legacy básico    &a &b &c &l &r …
 *  2. Legacy hex       &#FF0000  &#00AAFF
 *  3. MiniMessage      <red>  <#FF0000>  <gradient:red:blue>  <rainbow>  <bold>
 *
 * El formato se detecta automáticamente: si el nick contiene '<' se trata
 * como MiniMessage, en caso contrario como legacy.
 *
 * MiniMessage usa un parser restringido (SAFE_MM) que solo permite tags
 * cosméticos: colores, decoraciones, gradients, rainbow y reset.
 * Tags peligrosos como <click>, <hover>, <insertion> o <font> son ignorados
 * y no se renderizan, evitando exploits en el nombre.
 */
public class NickManager {

    // ── Constantes ─────────────────────────────────────────────────────────────

    private static final int MAX_VISIBLE_LENGTH = 16;

    // Caracteres permitidos en nicks legacy: letras, dígitos, _, & y # (hex)
    private static final Pattern LEGACY_VALID_CHARS =
            Pattern.compile("^[a-zA-Z0-9_&#]+$");

    // Elimina códigos legacy para medir longitud visible real
    //   &#RRGGBB  → hex de 7 chars
    //   &X        → código de 2 chars
    private static final Pattern LEGACY_COLOR_CODE =
            Pattern.compile("&#[0-9a-fA-F]{6}|&[0-9a-fA-FklmnorKLMNOR]");

    // ── Parsers Adventure ───────────────────────────────────────────────────────

    /** Legacy: &a → Component, &#FF0000 → Component con hex. */
    private static final LegacyComponentSerializer AMPERSAND =
            LegacyComponentSerializer.legacyAmpersand();

    /**
     * MiniMessage seguro: solo tags puramente cosméticos.
     *
     * Permitidos  → color, decorations, gradient, rainbow, reset
     * Bloqueados  → click, hover, insertion, font, key, lang, selector,
     *               score, nbt, transition, pride, shadow_color, …
     *
     * Si un jugador introduce un tag bloqueado simplemente no se aplica;
     * el texto literal '<click:...' se elimina del resultado.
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

    // ── Estado ─────────────────────────────────────────────────────────────────

    private final CustomNick plugin;
    private final NickStorage storage;

    public NickManager(CustomNick plugin, NickStorage storage) {
        this.plugin = plugin;
        this.storage = storage;
    }

    // ── API pública ─────────────────────────────────────────────────────────────

    /**
     * Valida y aplica un nuevo nick al jugador.
     *
     * @param player           Jugador ejecutor
     * @param rawNick          Nick introducido (legacy o MiniMessage)
     * @param allowColors      Permiso para usar códigos de color legacy
     * @param allowMiniMessage Permiso para usar tags MiniMessage
     * @return Resultado de la operación
     */
    public NickResult setNick(Player player, String rawNick,
                              boolean allowColors, boolean allowMiniMessage) {
        if (rawNick == null || rawNick.isBlank()) return NickResult.EMPTY;

        // ── Rama MiniMessage ───────────────────────────────────────────────────
        if (rawNick.contains("<")) {
            if (!allowMiniMessage) return NickResult.NO_PERMISSION_MINIMESSAGE;

            // stripTags elimina todos los tags antes de medir la longitud visible
            String visible = SAFE_MM.stripTags(rawNick);
            if (visible.isBlank()) return NickResult.EMPTY;
            if (visible.length() > MAX_VISIBLE_LENGTH) return NickResult.TOO_LONG;

            applyComponent(player, SAFE_MM.deserialize(rawNick));
            storage.setNick(player.getUniqueId(), rawNick);
            return NickResult.SUCCESS;
        }

        // ── Rama legacy (&codes + &#hex) ──────────────────────────────────────
        if (!LEGACY_VALID_CHARS.matcher(rawNick).matches()) return NickResult.INVALID_CHARS;

        String visible = LEGACY_COLOR_CODE.matcher(rawNick).replaceAll("");
        if (visible.isBlank()) return NickResult.EMPTY;
        if (visible.length() > MAX_VISIBLE_LENGTH) return NickResult.TOO_LONG;

        // Sin permiso de color → quitar todos los códigos, dejar texto plano
        String finalNick = allowColors ? rawNick : visible;
        applyComponent(player, AMPERSAND.deserialize(finalNick));
        storage.setNick(player.getUniqueId(), finalNick);
        return NickResult.SUCCESS;
    }

    /**
     * Resetea el nick al nombre original de Minecraft.
     */
    public void resetNick(Player player) {
        storage.removeNick(player.getUniqueId());
        Component defaultName = Component.text(player.getName());
        player.displayName(defaultName);
        player.playerListName(defaultName);
    }

    /**
     * Aplica el nick al conectarse el jugador.
     *  - Con nick guardado  → aplica el nick personalizado
     *  - Sin nick guardado  → fuerza displayName = username, garantizando
     *    que ningún otro plugin haya dejado un nombre incorrecto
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
     * Versión admin: colores y MiniMessage siempre permitidos.
     */
    public NickResult setNickAdmin(Player target, String rawNick) {
        return setNick(target, rawNick, true, true);
    }

    /**
     * Deserializa un nick raw desde el storage detectando el formato.
     * Método estático para uso externo (p.ej. CustomNickExpansion).
     *
     * @param raw Nick tal como está guardado en nicks.yml
     * @return Component Adventure listo para usar
     */
    public static Component deserializeRaw(String raw) {
        if (raw == null || raw.isBlank()) return Component.empty();
        return raw.contains("<")
                ? SAFE_MM.deserialize(raw)
                : AMPERSAND.deserialize(raw);
    }

    // ── Privados ────────────────────────────────────────────────────────────────

    /** Aplica el Component al display name y al tab-list del jugador. */
    private void applyComponent(Player player, Component component) {
        player.displayName(component);
        player.playerListName(component);
    }

    // ── Enum de resultados ──────────────────────────────────────────────────────

    public enum NickResult {
        /** Nick aplicado correctamente. */
        SUCCESS,
        /** Nick vacío o formado solo por tags/códigos. */
        EMPTY,
        /** Supera 16 caracteres visibles. */
        TOO_LONG,
        /** Caracteres inválidos en modo legacy. */
        INVALID_CHARS,
        /** Intentó usar MiniMessage sin permiso customnick.minimessage. */
        NO_PERMISSION_MINIMESSAGE
    }
}
