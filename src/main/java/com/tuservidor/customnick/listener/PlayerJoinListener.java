package com.tuservidor.customnick.listener;

import com.tuservidor.customnick.manager.NickManager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * Escucha el evento de entrada de jugadores y restaura
 * el nick personalizado guardado en nicks.yml (si existe).
 *
 * Prioridad NORMAL: se ejecuta antes de HIGH/HIGHEST para que
 * otros plugins puedan ver el display name actualizado.
 */
public class PlayerJoinListener implements Listener {

    private final NickManager nickManager;

    public PlayerJoinListener(NickManager nickManager) {
        this.nickManager = nickManager;
    }

    /**
     * Al conectarse el jugador, aplica su nick guardado si lo tiene.
     * Si no tiene nick personalizado, deja el nombre por defecto.
     */
    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerJoin(PlayerJoinEvent event) {
        nickManager.applyStoredNick(event.getPlayer());
    }
}
