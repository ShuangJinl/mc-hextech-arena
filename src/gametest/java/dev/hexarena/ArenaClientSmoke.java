package dev.hexarena;

import com.hexmayhem.game.*;
import com.hexmayhem.net.HexPayloads;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.GeoBone;
import dev.hexarena.client.ForgeClient;
import icyllis.modernui.mc.MuiScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

/** Actual rendered-bone checks in an isolated integrated world. */
public final class ArenaClientSmoke implements ClientModInitializer {
    private int ticks,stage,age;
    private float idleRotation;
    private int forgeTier;
    private String pendingToken;
    private long paidBalance;
    private static GeoBone bone(String asset,String name) {
        return GeckoLibCache.getBakedModels().get(Identifier.of("hexarena","geo/"+asset+".geo.json")).getBone(name).orElseThrow();
    }
    private static void require(boolean condition,String message){if(!condition)throw new IllegalStateException(message);}
    private static UnitEntity utility(ArenaGame g,String kind) {
        for(Entity e:g.world().iterateEntities())if(e instanceof UnitEntity u&&u.kind().equals(kind))return u;
        throw new IllegalStateException("Missing "+kind);
    }
    private static void screenshot(MinecraftClient client,String name) {
        ScreenshotRecorder.saveScreenshot(client.runDirectory,name,client.getFramebuffer(),message->{});
    }
    private static void verifyClientCollision(MinecraftClient client){
        Vec3d saved=client.player.getPos(),velocity=client.player.getVelocity();
        int count=0;
        for(Entity e:client.world.getEntities())if(e instanceof UnitEntity unit){
            client.player.setPosition(unit.getPos().add(-4,0,0));
            client.player.move(net.minecraft.entity.MovementType.SELF,new Vec3d(8,0,0));
            require(client.player.getX()>unit.getX()+3,"CLIENT movement blocked by "+unit.kind());
            client.player.setPosition(unit.getPos().add(.2,0,0));client.player.setVelocity(Vec3d.ZERO);
            require(client.world.getEntityCollisions(client.player,client.player.getBoundingBox()).isEmpty(),"CLIENT hard collision shape near "+unit.kind());
            client.player.pushAwayFrom(unit);unit.pushAwayFrom(client.player);
            require(client.player.getVelocity().horizontalLengthSquared()<1e-12,"CLIENT push by "+unit.kind());
            for(int i=0;i<3;i++){client.player.setVelocity(Vec3d.ZERO);client.player.tickMovement();require(client.player.getVelocity().horizontalLengthSquared()<1e-10,"CLIENT tickMovement push by "+unit.kind()+" velocity="+client.player.getVelocity());}
            count++;
        }
        client.player.setPosition(saved);client.player.setVelocity(velocity);
        require(count>=12,"CLIENT must probe actual loaded models");
        System.out.println("ARENA_CLIENT_COLLISION_OK units="+count+" lithium="+net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("lithium")+" move=true overlapShapes=empty nativeTickMovement=noPush");
    }
    @Override public void onInitializeClient() {
        if(!Boolean.getBoolean("hexarena.clientSmoke"))return;
        ClientTickEvents.END_CLIENT_TICK.register(client->{
            client.options.pauseOnLostFocus=false;
            if(client.currentScreen instanceof net.minecraft.client.gui.screen.GameMenuScreen)client.setScreen(null);
            if(++ticks>6000)throw new IllegalStateException("Animation verification timed out; stage="+stage);
            if(client.getOverlay()!=null)return;
            if(stage==0&&ticks>40) {
                long models=GeckoLibCache.getBakedModels().keySet().stream().filter(id->id.getNamespace().equals("hexarena")).count();
                long animations=GeckoLibCache.getBakedAnimations().keySet().stream().filter(id->id.getNamespace().equals("hexarena")).count();
                require(models==20&&animations==20,"Asset bake failed");
                stage=1;client.createIntegratedServerLoader().start("animation-preview",()->{throw new IllegalStateException("Cannot load preview world");});
            } else if(stage==1&&client.world!=null&&client.player!=null&&client.getServer()!=null) {
                stage=2;age=0;
                client.getServer().execute(()->{
                    var server=client.getServer();ArenaGame g=HexArena.game(server);var player=server.getPlayerManager().getPlayerList().getFirst();
                    g.config=new ArenaIntegrationTest().config(new Vec3d(0,64,0));g.config.rules.firstWaveSeconds=100000;g.saveConfig();
                    for(int x=-65;x<=65;x++)for(int z=-7;z<=7;z++)g.world().setBlockState(new BlockPos(x,63,z),Blocks.STONE.getDefaultState());
                    HexLobby.open(server,player);HexLobby.handle(player,new HexPayloads.LobbyAction(0,0,0,null));HexLobby.handle(player,new HexPayloads.LobbyAction(4,0,0,null));
                    HexGame.setRole(player,Role.WARRIOR,true);player.teleport(g.world(),-63,64,-4,-32,2);g.world().setTimeOfDay(6000);
                });
            } else if(stage>=2&&client.world!=null&&client.player!=null) {
                if(client.currentScreen!=null&&stage<8)client.setScreen(null);
                if(++age<100&&stage==2)return;
                if(stage==2) {
                    verifyClientCollision(client);
                    screenshot(client,"03-debug-scene.png");
                    for(Entity e:client.world.getEntities())if(e instanceof UnitEntity u)System.out.println("ANIMATION_DEBUG "+u.kind()+" pos="+u.getPos()+" phase="+u.utilityState()+" controller="+u.getAnimatableInstanceCache().getManagerForId(u.getId()).getAnimationControllers().get("main").getAnimationState());
                    idleRotation=bone("health_relic","relic").getRotY();stage=3;age=0;
                } else if(stage==3&&age==15) {
                    System.out.println("ANIMATION_DEBUG relicRotation="+idleRotation+" -> "+bone("health_relic","relic").getRotY()+" camera="+client.player.getPos());
                    require(Math.abs(bone("health_relic","relic").getRotY()-idleRotation)>0.01,"Relic idle bone did not animate");
                    screenshot(client,"03-relic-idle.png");stage=4;age=0;
                    client.getServer().execute(()->{
                        ArenaGame g=HexArena.game(client.getServer());var player=g.combatPlayers().getFirst();var relic=g.config.relics.getFirst();
                        player.teleport(g.world(),relic.x,relic.y,relic.z,0,0);player.setHealth(4);g.tick();player.teleport(g.world(),-63,64,-4,-32,2);
                    });
                } else if(stage==4&&age==32) {
                    System.out.println("ANIMATION_DEBUG pickupScale="+bone("health_relic","relic").getScaleX());
                    require(bone("health_relic","relic").getScaleX()>1.05,"Relic pickup did not animate rendered bone before disappearing");
                    screenshot(client,"03-relic-pickup.png");stage=5;age=0;
                    client.getServer().execute(()->{UnitEntity cannon=utility(HexArena.game(client.getServer()),"cannon");cannon.setUtilityState("fire");cannon.utilityUntil=cannon.age+20;});
                } else if(stage==5&&age==7) {
                    require(Math.abs(bone("hextech_cannon","barrel").getPosZ())>0.05,"Cannon fire did not move rendered barrel");
                    screenshot(client,"03-cannon-fire.png");stage=6;age=0;
                } else if(stage==6&&age==35) {
                    require(bone("health_relic","relic").getScaleX()<0.01,"Relic cooldown should hide crystal");
                    System.out.println("ARENA_CLIENT_ANIMATIONS_OK models=20 animations=20 relicIdle=animated pickup=animated cooldown=hidden cannonFire=recoils");
                    stage=7;age=0;
                } else if(stage==7) {
                    prepareForge(client);stage=8;age=0;
                } else if(stage==8) {
                    if(age==20)KeyBinding.onKeyPressed(InputUtil.fromKeyCode(GLFW.GLFW_KEY_B,0));
                    if(age>45&&ForgeClient.isOpen()){
                        require(client.currentScreen instanceof MuiScreen,"Forge must use actual ModernUI screen");
                        require(ForgeClient.view.tier==forgeTier&&ForgeClient.view.options.size()==3,"Correct tier and three cards received over network");
                        screenshot(client,"04-forge-"+new String[]{"silver","gold","prismatic"}[forgeTier]+".png");
                        if(forgeTier==0){pendingToken=ForgeClient.view.offer;paidBalance=ForgeClient.view.gold;ForgeClient.close();ForgeClient.request();stage=9;age=0;}
                        else {clickForge(client);stage=10;age=0;}
                    }
                } else if(stage==9&&age>35&&ForgeClient.isOpen()) {
                    require(ForgeClient.view.offer.equals(pendingToken)&&ForgeClient.view.gold>=paidBalance,"Reopen preserves offer and never charges again");
                    clickForge(client);stage=10;age=0;
                } else if(stage==10&&age>15&&ForgeClient.view.offer.isEmpty()&&!ForgeClient.isOpen()) {
                    if(forgeTier<2){forgeTier++;prepareForge(client);stage=8;age=0;}
                    else {System.out.println("ARENA_FORGE_UI_OK ModernUI=true B-key=true silver=3cards gold=3cards prismatic=3cards reopen=noExtraCharge click=realView network=confirmed");client.scheduleStop();stage=11;}
                }
            }
        });
    }
    private void prepareForge(MinecraftClient client){
        client.getServer().execute(()->{
            ArenaGame g=HexArena.game(client.getServer());var p=g.combatPlayers().getFirst();var point=g.config.spawns.get(g.team(p));p.teleport(g.world(),point.x,point.y,point.z,0,0);
            g.economy.credit(p.getUuid(),1500);g.config.economy.silverWeight=forgeTier==0?100:0;g.config.economy.goldWeight=forgeTier==1?100:0;g.config.economy.prismaticWeight=forgeTier==2?100:0;
        });
    }
    private void clickForge(MinecraftClient client){
        var fragment=((MuiScreen)client.currentScreen).getFragment();var root=fragment.getView();require(root!=null,"ModernUI layout attached");
        root.post(()->{var card=root.findViewWithTag("forge_choice_0");require(card!=null,"Clickable forge card attached");card.performClick();});
    }
}
