package dev.hexarena.mixin;

import com.hexmayhem.game.HexLobby;
import dev.hexarena.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=HexLobby.class,remap=false)
public class HexLobbyMixin {
    /** Reject an invalid map before the partner closes its lobby or assigns teams. */
    @Inject(method="start",at=@At("HEAD"),cancellable=true)
    private static void validateMap(MinecraftServer server,ServerPlayerEntity starter,CallbackInfo ci) {
        ArenaGame game=HexArena.game(server);if(game==null)return;
        try {game.validateStart();}
        catch(RuntimeException error){starter.sendMessage(Text.literal("地图尚不能开局："+error.getMessage()));ci.cancel();}
    }
}
