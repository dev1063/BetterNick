package com.tuservidor.customnick.listener;

import com.tuservidor.customnick.manager.NickManager;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/**
 * Intercepta el chat de Paper 1.19+ para que el nick personalizado
 * aparezca también en los mensajes del chat.
 *
 * Sin este listener el nick solo se ve en tab-list y display name,
 * pero los mensajes del chat mostrarían el nombre real del jugador.
 *
 * NOTA: Se evita importar net.kyori.adventure.chat.ChatRenderer
 * directamente porque su API cambia entre versiones de Adventure/Paper.
 * Se usa 'var' (Java 21) para inferencia de tipo, lo que hace el código
 * compatible con cualquier versión de Paper 1.19+.
 */
public class ChatListener implements Listener {

    private final NickManager nickManager;

    public ChatListener(NickManager nickManager) {
        this.nickManager = nickManager;
    }

    /**
     * Prioridad LOW: se ejecuta antes que plugins de chat como LPC,
     * pero después de posibles plugins de protección/antispam.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        if (!nickManager.getStorage().hasNick(player.getUniqueId())) return;

        Component nick = player.displayName(); // Contiene el nick con colores

        // 'var' infiere el tipo ChatRenderer sin importarlo explícitamente.
        // Esto evita errores de compilación en distintas builds de Paper 1.21.x
        // donde el paquete net.kyori.adventure.chat puede estar reubicado.
        var currentRenderer = event.renderer();

        // Inyecta el nick como sourceDisplayName en el renderer actual.
        // Al encadenar sobre currentRenderer se respeta el formato de cualquier
        // otro plugin de chat que ya haya modificado el renderer (LPC, etc.).
        event.renderer((source, sourceDisplayName, message, viewer) ->
                currentRenderer.render(source, nick, message, viewer)
        );
    }
}
