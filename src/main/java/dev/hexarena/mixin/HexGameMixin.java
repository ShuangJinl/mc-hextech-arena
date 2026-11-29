package dev.hexarena.mixin;

import com.hexmayhem.game.HexGame;
import com.hexmayhem.game.HexLobby;
import dev.hexarena.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adapter for the user's unmodified HexMayhem 0.1.0 binary. */
@Mixin(value=HexGame.class,remap=false)
public class HexGameMixin {
    @Inject(method="start",at=@At("HEAD"),cancellable=true)
    private static void arenaStart(MinecraftServer server,CallbackInfo ci) {
        ArenaGame game=HexArena.game(server);if(game==null)return;
        if(game.engaged()){ci.cancel();return;}
        try {game.beforePartnerStart();}
        catch(RuntimeException error) {
            HexLobby.close(server);game.partnerStopped();
            server.getPlayerManager().broadcast(Text.literal("地图开局失败："+error.getMessage()),false);ci.cancel();
        }
    }
    @Inject(method="start",at=@At("RETURN"))
    private static void arenaStarted(MinecraftServer server,CallbackInfo ci) {
        ArenaGame game=HexArena.game(server);if(game!=null&&game.engaged()&&HexGame.isActive(server))game.afterPartnerStart();
    }
    @Inject(method="stop",at=@At("RETURN"))
    private static void arenaStopped(MinecraftServer server,CallbackInfo ci) {
        ArenaGame game=HexArena.game(server);if(game!=null)game.partnerStopped();
    }
    @Inject(method="preparePlayer",at=@At("HEAD"))
    private static void captureLatePlayer(ServerPlayerEntity player,long gameId,CallbackInfo ci) {
        ArenaGame game=HexArena.game(player.getServer());if(game!=null&&game.engaged())game.captureParticipant(player);
    }
    @Inject(method="preparePlayer",at=@At("RETURN"))
    private static void placeLatePlayer(ServerPlayerEntity player,long gameId,CallbackInfo ci) {
        ArenaGame game=HexArena.game(player.getServer());if(game!=null)game.partnerPrepared(player);
    }
    // Target only the XP argument. An unrelated Object[3] formats level-up messages.
    @ModifyArg(method="tickLevel",at=@At(value="INVOKE",target="Lnet/minecraft/server/network/ServerPlayerEntity;addExperience(I)V",remap=true),index=0,remap=false)
    private static int noPassiveExperience(int original) {return 0;}
}
