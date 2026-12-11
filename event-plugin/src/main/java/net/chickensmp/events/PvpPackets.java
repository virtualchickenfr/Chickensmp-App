package net.chickensmp.events;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListener;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.InteractionHand;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientHeldItemChange;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerBlockPlacement;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBlockChange;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import java.util.UUID;

/** PacketEvents part of the PvP optimizer (only loaded when PacketEvents is installed). Runs on the netty threads. */
final class PvpPackets implements PacketListener {
    private final PvpBoost boost;

    private PvpPackets(PvpBoost boost) {
        this.boost = boost;
    }

    static Object register(PvpBoost boost) {
        return PacketEvents.getAPI().getEventManager().registerListener(new PvpPackets(boost), PacketListenerPriority.MONITOR);
    }

    static void unregister(Object hook) {
        PacketEvents.getAPI().getEventManager().unregisterListener((PacketListenerCommon) hook);
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent e) {
        if (e.isCancelled()) return; // e.g. the anticheat refused it - the server won't do it either
        User u = e.getUser();
        UUID id = u == null ? null : u.getUUID();
        if (id == null || boost.fighters.isEmpty()) return;
        try {
            if (e.getPacketType() == PacketType.Play.Client.HELD_ITEM_CHANGE) {
                if (!boost.fighters.contains(id)) return;
                boost.slots.put(id, new WrapperPlayClientHeldItemChange(e).getSlot());
            } else if (e.getPacketType() == PacketType.Play.Client.INTERACT_ENTITY) {
                if (!boost.fighters.contains(id)) return;
                WrapperPlayClientInteractEntity w = new WrapperPlayClientInteractEntity(e);
                if (w.getAction() != WrapperPlayClientInteractEntity.InteractAction.ATTACK) return;
                int target = w.getEntityId();
                if (boost.predictCrystal(id, target)) u.sendPacket(new WrapperPlayServerDestroyEntities(target));
            } else if (e.getPacketType() == PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT) {
                if (!boost.fighters.contains(id) || boost.anchorCharge.isEmpty()) return;
                WrapperPlayClientPlayerBlockPlacement w = new WrapperPlayClientPlayerBlockPlacement(e);
                Vector3i pos = w.getBlockPosition();
                if (pos == null) return;
                if (boost.predictAnchor(id, pos.getX(), pos.getY(), pos.getZ(), w.getHand() == InteractionHand.MAIN_HAND)) {
                    u.sendPacket(new WrapperPlayServerBlockChange(pos, 0)); // air
                }
            }
        } catch (Throwable ignored) {
            // never break the connection because of an optimisation
        }
    }
}
