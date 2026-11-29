package dev.hexarena;

import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import java.util.*;

public final class ArenaNetworking {
    public record Request(String offer,int choice) implements CustomPayload {
        public static final Id<Request> ID=new Id<>(Identifier.of("hexarena","forge_request"));
        public static final PacketCodec<RegistryByteBuf,Request> CODEC=PacketCodec.ofStatic((buf,p)->{buf.writeString(p.offer,64);buf.writeVarInt(p.choice);},buf->new Request(buf.readString(64),buf.readVarInt()));
        @Override public Id<? extends CustomPayload> getId(){return ID;}
    }
    public record Wallet(String json) implements CustomPayload {
        public static final Id<Wallet> ID=new Id<>(Identifier.of("hexarena","wallet"));
        public static final PacketCodec<RegistryByteBuf,Wallet> CODEC=PacketCodec.ofStatic((buf,p)->buf.writeString(p.json),buf->new Wallet(buf.readString()));
        @Override public Id<? extends CustomPayload> getId(){return ID;}
    }
    public static final class View {
        public boolean active,open,inFountain;
        public String match="",offer="";
        public long gold,cost;
        public int tier;
        public List<String> options=new ArrayList<>(),descriptions=new ArrayList<>(),summary=new ArrayList<>();
    }
    public static void register(){
        PayloadTypeRegistry.playC2S().register(Request.ID,Request.CODEC);
        PayloadTypeRegistry.playS2C().register(Wallet.ID,Wallet.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Request.ID,(payload,context)->{
            ArenaGame game=HexArena.game(context.server());if(game==null)return;
            if(payload.choice==-1)game.economy.buy(context.player());
            else if(payload.choice>=0&&payload.choice<3)game.economy.choose(context.player(),payload.offer,payload.choice);
            else if(payload.choice==-2)game.economy.sync(context.player(),false);
        });
    }
    public static void sync(ArenaGame game,ServerPlayerEntity player,boolean open){
        if(!ServerPlayNetworking.canSend(player,Wallet.ID))return;
        var state=game.players.get(player.getUuid());View v=new View();
        if(state!=null&&state.playing&&game.engaged()){
            var s=state.forge;v.active=true;v.match=game.matchId;v.open=open;v.gold=s.gold;v.cost=s.offer.isEmpty()?game.config.economy.forgeCost:s.paidCost;v.inFountain=game.economy.inFountain(player);v.offer=s.offer;v.tier=s.tier;
            v.options=List.copyOf(s.choices);v.descriptions=s.choices.stream().map(id->ForgeOption.byId(id).description(game.config.economy,s.tier)).toList();
            v.summary.add("攻击 +"+format(s.damage)+"　生命 +"+format(s.health)+"　攻速 +"+format(s.attackSpeed*100)+"%");
            v.summary.add("移速 +"+format(s.movementSpeed*100)+"%　体型 ×"+format(s.scaleMultiplier()));
            for(ForgeOption option:ForgeOption.values())if(option.enchantment()&&s.level(option)>0)v.summary.add(option.title+" +"+s.level(option)+" 级");
        }
        ServerPlayNetworking.send(player,new Wallet(ArenaGame.JSON.toJson(v)));
    }
    public static void close(ServerPlayerEntity p){if(ServerPlayNetworking.canSend(p,Wallet.ID))ServerPlayNetworking.send(p,new Wallet(ArenaGame.JSON.toJson(new View())));}
    private static String format(double n){return n==Math.rint(n)?Long.toString((long)n):String.format(Locale.ROOT,"%.1f",n);}
}
