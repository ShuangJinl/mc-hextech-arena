package dev.hexarena;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.*;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.*;
import net.minecraft.registry.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.*;
import java.util.*;

public final class HexArena implements ModInitializer {
    public static final EntityType<UnitEntity> UNIT=Registry.register(Registries.ENTITY_TYPE,Identifier.of("hexarena","unit"),EntityType.Builder.create(UnitEntity::new,SpawnGroup.MISC).dimensions(0.6f,1.4f).maxTrackingRange(128).trackingTickInterval(2).build("hexarena:unit"));
    public static final EntityType<BoltEntity> BOLT=Registry.register(Registries.ENTITY_TYPE,Identifier.of("hexarena","bolt"),EntityType.Builder.<BoltEntity>create(BoltEntity::new,SpawnGroup.MISC).dimensions(0.25f,0.25f).maxTrackingRange(128).trackingTickInterval(1).build("hexarena:bolt"));
    private static final Map<MinecraftServer,ArenaGame> GAMES=new WeakHashMap<>();
    public static ArenaGame game(MinecraftServer server) {return GAMES.get(server);}
    @Override public void onInitialize() {
        ArenaNetworking.register();
        FabricDefaultAttributeRegistry.register(UNIT,UnitEntity.attributes());
        ServerLifecycleEvents.SERVER_STARTED.register(s->{ArenaGame game=new ArenaGame(s);GAMES.put(s,game);if(com.hexmayhem.game.HexGame.isActive(s))com.hexmayhem.game.HexGame.stop(s);for(var w:s.getWorlds())game.cleanLoadedUnits(w);});
        ServerLifecycleEvents.SERVER_STOPPING.register(s->{ArenaGame g=game(s);if(g!=null)g.shutdown();});
        ServerLifecycleEvents.SERVER_STOPPED.register(GAMES::remove);
        ServerTickEvents.END_SERVER_TICK.register(s->{ArenaGame g=game(s);if(g!=null)g.tick();});
        ServerPlayConnectionEvents.JOIN.register((h,sender,s)->{ArenaGame g=game(s);if(g!=null)g.onJoin(h.player);});
        // Restore an ended match's saved inventory only after an externally-owned
        // respawn has completed. Never initiate or alter an active match's respawn.
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer,newPlayer,alive)->{ArenaGame g=game(newPlayer.getServer());if(g!=null){if(g.engaged())g.economy.respawn(newPlayer);else g.onJoin(newPlayer);}});
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e,source,amount)->{ArenaGame g=game(e.getServer());return g==null||g.allowDamage(e,source,amount);});
        ServerLivingEntityEvents.AFTER_DEATH.register((e,source)->{ArenaGame g=game(e.getServer());if(g!=null)g.afterDeath(e,source);});
        ServerEntityEvents.ENTITY_LOAD.register((e,w)->{ArenaGame g=game(w.getServer());if(g!=null&&(e instanceof UnitEntity u&&!g.activeUnit(u)||e instanceof BoltEntity b&&(!g.running()||!g.matchId.equals(b.matchId))))e.discard();});
        PlayerBlockBreakEvents.BEFORE.register((w,p,pos,state,be)->{ArenaGame g=game(w.getServer());return g==null||!g.engaged()||!g.players.containsKey(p.getUuid())||!g.players.get(p.getUuid()).playing;});
        UseBlockCallback.EVENT.register((p,w,hand,hit)->{if(w.isClient)return ActionResult.PASS;ArenaGame g=game(w.getServer());return g!=null&&g.engaged()&&g.players.containsKey(p.getUuid())&&g.players.get(p.getUuid()).playing?ActionResult.FAIL:ActionResult.PASS;});
        UseEntityCallback.EVENT.register((p,w,hand,e,hit)->{if(w.isClient)return ActionResult.PASS;ArenaGame g=game(w.getServer());return g!=null&&p instanceof ServerPlayerEntity player&&e instanceof UnitEntity u&&g.useCannon(player,u)?ActionResult.SUCCESS:ActionResult.PASS;});
        CommandRegistrationCallback.EVENT.register((d,r,e)->ArenaCommands.register(d));
    }
}
