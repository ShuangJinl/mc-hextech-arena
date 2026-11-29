package dev.hexarena.client;

import dev.hexarena.*;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public final class ForgeClient {
    public static ArenaNetworking.View view=new ArenaNetworking.View();
    private static Screen forgeScreen;
    public static void register(){
        var key=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.hexarena.forge",InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_B,"category.hexarena"));
        ClientPlayNetworking.registerGlobalReceiver(ArenaNetworking.Wallet.ID,(packet,context)->{
            ArenaNetworking.View next=ArenaGame.JSON.fromJson(packet.json(),ArenaNetworking.View.class);if(next==null)return;
            view=next;
            if(!next.active||next.offer.isEmpty())close();
            else if(next.open)open();
            else if(isOpen()){
                if(FabricLoader.getInstance().isModLoaded("modernui"))ForgeMuiScreen.refresh(forgeScreen,next.gold);
                else if(forgeScreen instanceof ForgeFallbackScreen screen)screen.updateGold(next.gold);
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->{view=new ArenaNetworking.View();forgeScreen=null;});
        ClientTickEvents.END_CLIENT_TICK.register(client->{while(key.wasPressed())request();});
    }
    public static void request(){if(ClientPlayNetworking.canSend(ArenaNetworking.Request.ID))ClientPlayNetworking.send(new ArenaNetworking.Request("",-1));}
    public static void choose(String token,int index){
        if(ClientPlayNetworking.canSend(ArenaNetworking.Request.ID))ClientPlayNetworking.send(new ArenaNetworking.Request(token,index));
        close();
    }
    public static void open(){
        MinecraftClient client=MinecraftClient.getInstance();if(!view.active||view.options.size()!=3)return;
        // Do not overwrite the partner's role/augment dialog. B can resume this paid offer.
        if(client.currentScreen!=null&&client.currentScreen!=forgeScreen)return;
        forgeScreen=FabricLoader.getInstance().isModLoaded("modernui")?ForgeMuiScreen.create(view):new ForgeFallbackScreen(view);
        client.setScreen(forgeScreen);
    }
    public static boolean isOpen(){return forgeScreen!=null&&MinecraftClient.getInstance().currentScreen==forgeScreen;}
    public static void close(){MinecraftClient client=MinecraftClient.getInstance();if(client.currentScreen==forgeScreen&&forgeScreen!=null)client.setScreen(null);forgeScreen=null;}
    public static String tier(int value){return switch(value){case 1->"黄金";case 2->"棱彩";default->"白银";};}
    public static int color(int tier){return switch(tier){case 1->0xffffcc66;case 2->0xffd0a0ff;default->0xffc8d8e8;};}
}
