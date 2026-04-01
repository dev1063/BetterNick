package com.tuservidor.customnick.command;

import com.tuservidor.customnick.CustomNick;
import com.tuservidor.customnick.manager.NickManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Gestiona el comando /nick y su autocompletado.
 *
 * Subcomandos:
 *  /nick <nick>                  → cambia propio nick
 *  /nick reset                   → restaura nombre original
 *  /nick set <jugador> <nick>    → (admin) cambia nick de otro jugador
 */
public class NickCommand implements CommandExecutor, TabCompleter {

    private final CustomNick plugin;
    private final NickManager nickManager;

    public NickCommand(CustomNick plugin, NickManager nickManager) {
        this.plugin = plugin;
        this.nickManager = nickManager;
    }

    // ── CommandExecutor ────────────────────────────────────────────────────────

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {

        // Solo jugadores en línea pueden usar el comando
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text(
                    "[CustomNick] Solo los jugadores pueden usar este comando.",
                    NamedTextColor.RED
            ));
            return true;
        }

        // Permiso base
        if (!player.hasPermission("customnick.use")) {
            player.sendMessage(Component.text(
                    "No tienes permiso para usar /nick.", NamedTextColor.RED
            ));
            return true;
        }

        // Sin argumentos → mostrar ayuda
        if (args.length == 0) {
            sendHelp(player);
            return true;
        }

        String sub = args[0].toLowerCase();

        return switch (sub) {
            case "reset"  -> handleReset(player, args);
            case "set"    -> handleSet(player, args);
            case "reload" -> handleReload(player);
            default       -> handleChangeOwnNick(player, args[0]);
        };
    }

    // ── Subcomandos ────────────────────────────────────────────────────────────

    /**
     * /nick reset [jugador] – restaura nombre original (propio o de otro si es admin).
     */
    private boolean handleReset(Player player, String[] args) {
        // /nick reset <jugador> → solo admins
        if (args.length >= 2) {
            if (!player.hasPermission("customnick.admin")) {
                player.sendMessage(Component.text(
                        "No tienes permiso para resetear el nick de otros jugadores.", NamedTextColor.RED
                ));
                return true;
            }
            Player target = Bukkit.getPlayer(args[1]);
            if (target == null) {
                player.sendMessage(Component.text(
                        "El jugador '" + args[1] + "' no está en línea.", NamedTextColor.RED
                ));
                return true;
            }
            nickManager.resetNick(target);
            player.sendMessage(
                    Component.text("Nick de ", NamedTextColor.GREEN)
                            .append(Component.text(target.getName(), NamedTextColor.AQUA))
                            .append(Component.text(" reseteado a su nombre original.", NamedTextColor.GREEN))
            );
            target.sendMessage(Component.text(
                    "Un administrador reseteó tu nick.", NamedTextColor.YELLOW
            ));
            return true;
        }

        // /nick reset → propio
        nickManager.resetNick(player);
        player.sendMessage(
                Component.text("Tu nick ha sido ", NamedTextColor.GREEN)
                        .append(Component.text("reseteado", NamedTextColor.YELLOW))
                        .append(Component.text(" a tu nombre original.", NamedTextColor.GREEN))
        );
        return true;
    }

    /**
     * /nick reload – recarga config.yml en caliente (solo admins).
     */
    private boolean handleReload(Player player) {
        if (!player.hasPermission("customnick.admin")) {
            player.sendMessage(Component.text(
                    "No tienes permiso para recargar la configuración.", NamedTextColor.RED
            ));
            return true;
        }
        plugin.getConfigManager().load();
        player.sendMessage(Component.text(
                "Configuración de CustomNick recargada correctamente.", NamedTextColor.GREEN
        ));
        return true;
    }

    /**
     * /nick set <jugador> <nick> – comando de administrador.
     */
    private boolean handleSet(Player player, String[] args) {
        if (!player.hasPermission("customnick.admin")) {
            player.sendMessage(Component.text(
                    "No tienes permiso para usar /nick set.", NamedTextColor.RED
            ));
            return true;
        }

        if (args.length < 3) {
            player.sendMessage(Component.text(
                    "Uso: /nick set <jugador> <nick>", NamedTextColor.YELLOW
            ));
            return true;
        }

        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) {
            player.sendMessage(Component.text(
                    "El jugador '" + args[1] + "' no está en línea.", NamedTextColor.RED
            ));
            return true;
        }

        String nick = args[2];
        NickManager.NickResult result = nickManager.setNickAdmin(target, nick);
        handleResult(player, target, nick, result);
        return true;
    }

    /**
     * /nick <nick> – el jugador cambia su propio nick.
     */
    private boolean handleChangeOwnNick(Player player, String nick) {
        boolean canUseColors = player.hasPermission("customnick.color");
        boolean canUseMiniMessage = player.hasPermission("customnick.minimessage");
        NickManager.NickResult result = nickManager.setNick(player, nick, canUseColors, canUseMiniMessage);
        handleResult(player, null, nick, result);
        return true;
    }

    // ── Mensajes de resultado ──────────────────────────────────────────────────

    /**
     * Envía al ejecutor (y al objetivo si aplica) el resultado de la operación.
     *
     * @param executor El jugador que ejecutó el comando
     * @param target   Jugador objetivo (null si es el propio ejecutor)
     * @param nick     Nick solicitado (para mostrarlo en el mensaje)
     * @param result   Resultado devuelto por NickManager
     */
    private void handleResult(Player executor, Player target, String nick, NickManager.NickResult result) {
        switch (result) {
            case SUCCESS -> {
                // Previsualización correcta: detecta automáticamente legacy vs MiniMessage
                Component nickPreview = NickManager.deserializeRaw(nick);

                if (target != null) {
                    // Mensaje al administrador
                    executor.sendMessage(
                            Component.text("Nick de ", NamedTextColor.GREEN)
                                    .append(Component.text(target.getName(), NamedTextColor.AQUA))
                                    .append(Component.text(" cambiado a: ", NamedTextColor.GREEN))
                                    .append(nickPreview)
                    );
                    // Notificación al jugador objetivo
                    target.sendMessage(
                            Component.text("Un administrador cambió tu nick a: ", NamedTextColor.YELLOW)
                                    .append(nickPreview)
                    );
                } else {
                    executor.sendMessage(
                            Component.text("Tu nick ha sido cambiado a: ", NamedTextColor.GREEN)
                                    .append(nickPreview)
                    );
                }
            }
            case SUCCESS_COLORS_STRIPPED ->
                executor.sendMessage(
                        Component.text("Nick cambiado a: ", NamedTextColor.GREEN)
                                .append(Component.text(nick, NamedTextColor.YELLOW))
                                .append(Component.text(" (los códigos de color fueron eliminados por falta de permiso).",
                                        NamedTextColor.GRAY))
                );
            case EMPTY ->
                executor.sendMessage(Component.text(
                        "El nick no puede estar vacío.", NamedTextColor.RED
                ));
            case TOO_SHORT ->
                executor.sendMessage(Component.text(
                        "El nick es demasiado corto. Mínimo " + plugin.getConfigManager().getMinLength()
                                + " caracteres visibles.", NamedTextColor.RED
                ));
            case TOO_LONG ->
                executor.sendMessage(Component.text(
                        "El nick es demasiado largo. Máximo " + plugin.getConfigManager().getMaxLength()
                                + " caracteres visibles (sin contar códigos de color).", NamedTextColor.RED
                ));
            case INVALID_CHARS ->
                executor.sendMessage(Component.text(
                        "El nick contiene caracteres inválidos. Usa letras, números, _ y códigos &.",
                        NamedTextColor.RED
                ));
            case NO_PERMISSION_MINIMESSAGE ->
                executor.sendMessage(Component.text(
                        "No tienes permiso para usar tags MiniMessage (<red>, <gradient:...>, etc.).",
                        NamedTextColor.RED
                ));
            case MINIMESSAGE_DISABLED ->
                executor.sendMessage(Component.text(
                        "MiniMessage está deshabilitado en la configuración del servidor.",
                        NamedTextColor.RED
                ));
        }
    }

    // ── Ayuda ──────────────────────────────────────────────────────────────────

    private void sendHelp(Player player) {
        player.sendMessage(Component.text("── CustomNick ──────────────────", NamedTextColor.GOLD));
        player.sendMessage(
                Component.text("/nick <nick>", NamedTextColor.YELLOW)
                        .append(Component.text("  Cambia tu nick visible", NamedTextColor.GRAY))
        );
        player.sendMessage(
                Component.text("/nick reset", NamedTextColor.YELLOW)
                        .append(Component.text("  Restaura tu nombre original", NamedTextColor.GRAY))
        );
        if (player.hasPermission("customnick.admin")) {
            player.sendMessage(
                    Component.text("/nick set <jugador> <nick>", NamedTextColor.YELLOW)
                            .append(Component.text("  (Admin) Cambia nick de otro jugador", NamedTextColor.GRAY))
            );
            player.sendMessage(
                    Component.text("/nick reset <jugador>", NamedTextColor.YELLOW)
                            .append(Component.text("  (Admin) Resetea nick de otro jugador", NamedTextColor.GRAY))
            );
            player.sendMessage(
                    Component.text("/nick reload", NamedTextColor.YELLOW)
                            .append(Component.text("  (Admin) Recarga config.yml en caliente", NamedTextColor.GRAY))
            );
        }
        if (player.hasPermission("customnick.color")) {
            player.sendMessage(
                    Component.text("Tip colores: ", NamedTextColor.AQUA)
                            .append(Component.text("&a &b &c…  Hex: &#FF0000", NamedTextColor.GRAY))
            );
        }
        if (player.hasPermission("customnick.minimessage")) {
            player.sendMessage(
                    Component.text("Tip MiniMessage: ", NamedTextColor.AQUA)
                            .append(Component.text("<red>  <#FF0000>  <gradient:red:blue>  <rainbow>  <bold>",
                                    NamedTextColor.GRAY))
            );
        }
        player.sendMessage(Component.text("────────────────────────────────", NamedTextColor.GOLD));
    }

    // ── TabCompleter ───────────────────────────────────────────────────────────

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();

        if (!(sender instanceof Player player)) return completions;
        if (!player.hasPermission("customnick.use")) return completions;

        if (args.length == 1) {
            completions.add("reset");
            if (player.hasPermission("customnick.admin")) {
                completions.add("set");
                completions.add("reload");
            }
            String typed = args[0].toLowerCase();
            completions.removeIf(s -> !s.startsWith(typed));

        } else if (args.length == 2 && player.hasPermission("customnick.admin")
                && (args[0].equalsIgnoreCase("set") || args[0].equalsIgnoreCase("reset"))) {
            // Segundo argumento de "set" y "reset <jugador>": nombres de jugadores en línea
            String typed = args[1].toLowerCase();
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase().startsWith(typed)) {
                    completions.add(p.getName());
                }
            }
        }

        return completions;
    }
}
