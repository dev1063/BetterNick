package com.tuservidor.customnick.listener;

import com.tuservidor.customnick.manager.NickManager;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.chat.ChatRenderer;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/**
 * Intercepta el chat de Paper 1.19+ para que el nick personalizado
 * aparezca también en los mensajes del chat.
 *
 * Sin este listener, el nick sólo se ve en tab-list y display name,
 * pero los mensajes del chat siguen mostrando el nombre real del jugador.
 *
 * Usa io.papermc.paper.event.player.AsyncChatEvent (Paper-native),
 * NO el deprecado AsyncPlayerChatEvent de Bukkit.
 */
public class ChatListener implements Listener {

    private final NickManager nickManager;

    public ChatListener(NickManager nickManager) {
        this.nickManager = nickManager;
    }

    /**
     * Prioridad LOW para ejecutarse antes que otros plugins de chat
     * y así garantizar que el renderer ya tiene el nick correcto.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();

        // Si el jugador tiene un nick activo, forzamos que el renderer
        // use player.displayName() (que ya contiene el nick con colores).
        if (nickManager.getStorage().hasNick(player.getUniqueId())) {
            Component nickComponent = player.displayName();
            ChatRenderer original = event.renderer();

            // Reemplazamos sourceDisplayName con el nick en el renderer actual.
            // Esto es compatible con cualquier chat plugin que modifique el renderer.
            event.renderer((source, sourceDisplayName, message, viewer) ->
                    original.render(source, nickComponent, message, viewer)
            );
        }
    }
}
