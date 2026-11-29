package dev.hexarena;

import com.mojang.authlib.GameProfile;
import com.hexmayhem.game.*;
import com.hexmayhem.net.HexPayloads;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.item.*;
import net.minecraft.network.*;
import net.minecraft.server.network.*;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.*;
import net.minecraft.util.math.*;
import net.minecraft.world.GameMode;
import java.util.*;

public class ArenaIntegrationTest implements FabricGameTest {
    private ServerPlayerEntity player(ServerWorld world,String name) {
        GameProfile profile=new GameProfile(UUID.randomUUID(),name);
        ConnectedClientData data=ConnectedClientData.createDefault(profile,false);
        ServerPlayerEntity p=new ServerPlayerEntity(world.getServer(),world,profile,data.syncedOptions());
        ClientConnection connection=new ClientConnection(NetworkSide.SERVERBOUND);
        new EmbeddedChannel(connection);
        world.getServer().getPlayerManager().onPlayerConnect(connection,p,data);
        p.changeGameMode(GameMode.ADVENTURE);
        return p;
    }
    private ArenaConfig.Point point(double x,double y,double z){return new ArenaConfig.Point(x,y,z,0);}
    ArenaConfig config(Vec3d center) {
        ArenaConfig c=new ArenaConfig();double y=center.y;
        c.rules.countdownSeconds=1;c.rules.firstWaveSeconds=1;
        for(String team:List.of("blue","red")) {
            int sign=team.equals("blue")?-1:1;
            c.spawns.put(team,point(center.x+sign*58,y,center.z));
            c.minionSpawns.put(team,point(center.x+sign*50,y,center.z));
            c.lanes.put(team,new ArrayList<>(List.of(point(center.x+sign*25,y,center.z),point(center.x,y,center.z),point(center.x-sign*25,y,center.z),point(center.x-sign*55,y,center.z))));
            for(String kind:List.of("outer","inner","inhibitor","nexus_tower_left","nexus_tower_right","nexus")) {
                int offset=switch(kind){case "outer"->22;case "inner"->34;case "inhibitor"->43;case "nexus"->56;default->49;};
                int z=kind.equals("nexus_tower_left")?-4:kind.equals("nexus_tower_right")?4:0;
                ArenaConfig.Building b=new ArenaConfig.Building(team+"_"+kind,team,kind,point(center.x+sign*offset,y,center.z+z));
                b.requires=switch(kind){case "outer"->new ArrayList<>();case "inner"->new ArrayList<>(List.of(team+"_outer"));case "inhibitor"->new ArrayList<>(List.of(team+"_inner"));case "nexus_tower_left","nexus_tower_right"->new ArrayList<>(List.of(team+"_inhibitor"));default->new ArrayList<>(List.of(team+"_nexus_tower_left",team+"_nexus_tower_right"));};
                c.buildings.add(b);
            }
        }
        c.relics.add(point(center.x-58,y,center.z+4));
        ArenaConfig.Cannon cannon=new ArenaConfig.Cannon();cannon.id="blue_base";cannon.team="blue";cannon.position=point(center.x-58,y,center.z+3);cannon.landing=point(center.x,y,center.z+3);c.cannons.add(cannon);
        return c;
    }
    private UnitEntity unit(ServerWorld world,String side,String kind) {for(Entity e:world.iterateEntities())if(e instanceof UnitEntity u&&u.isAlive()&&u.team().equals(side)&&u.kind().equals(kind))return u;throw new AssertionError("Missing unit "+side+kind);}
    void lobby(ServerPlayerEntity blue,ServerPlayerEntity helper,ServerPlayerEntity red) {
        HexLobby.open(blue.getServer(),blue);
        HexLobby.handle(blue,new HexPayloads.LobbyAction(0,0,0,null));
        HexLobby.handle(helper,new HexPayloads.LobbyAction(0,0,1,null));
        HexLobby.handle(red,new HexPayloads.LobbyAction(0,1,0,null));
        HexLobby.handle(blue,new HexPayloads.LobbyAction(4,0,0,null));
    }
    private long minions(ServerWorld w,String side,String kind) {
        long n=0;for(Entity e:w.iterateEntities())if(e instanceof UnitEntity u&&u.isAlive()&&u.minion()&&u.team().equals(side)&&(kind==null||u.kind().equals(kind)))n++;return n;
    }
    private void tickPrivate(ArenaGame g,String name,UnitEntity u) {
        try {var method=ArenaGame.class.getDeclaredMethod(name,UnitEntity.class);method.setAccessible(true);method.invoke(g,u);}
        catch(Exception e){throw new RuntimeException(e);}
    }
    private void assertTowerShot(TestContext ctx,ArenaGame g,UnitEntity tower,net.minecraft.entity.LivingEntity target) {
        tower.nextAttackTick=0;tickPrivate(g,"tickTower",tower);
        try {
            var field=ArenaGame.class.getDeclaredField("shots");field.setAccessible(true);
            var shots=(java.util.List<?>)field.get(g);Object shot=shots.get(shots.size()-1);
            var to=shot.getClass().getDeclaredMethod("to");to.setAccessible(true);
            var damage=shot.getClass().getDeclaredMethod("damage");damage.setAccessible(true);
            ctx.assertEquals(to.invoke(shot),target.getUuid(),"Scheduled tower projectile target");
            ctx.assertTrue(Math.abs((Float)damage.invoke(shot)-target.getMaxHealth()*.2f)<.001,"Tower projectile uses twenty percent maximum health");
        }catch(Exception e){throw new RuntimeException(e);}
    }
    @GameTest(templateName=EMPTY_STRUCTURE,tickLimit=600)
    public void completeMatchLifecycle(TestContext ctx) {
        ServerWorld w=ctx.getWorld();ArenaGame g=HexArena.game(w.getServer());w.getServer().setPvpEnabled(true);
        Vec3d center=Vec3d.ofBottomCenter(ctx.getAbsolutePos(new BlockPos(4,2,4)));
        for(int x=-65;x<=65;x++)for(int z=-7;z<=7;z++)w.setBlockState(BlockPos.ofFloored(center.x+x,center.y-1,center.z+z),Blocks.STONE.getDefaultState());
        g.config=config(center);ctx.assertTrue(g.config.errors().isEmpty(),"Generated map config must validate");g.saveConfig();
        ServerPlayerEntity blue=player(w,"ArenaBlue"),helper=player(w,"ArenaHelper"),red=player(w,"ArenaRed");
        blue.getInventory().insertStack(new ItemStack(Items.DIAMOND,3));blue.addExperience(123);
        red.getInventory().insertStack(new ItemStack(Items.EMERALD,2));
        var existing=w.getScoreboard().getTeam("pre_match");var oldTeam=existing!=null?existing:w.getScoreboard().addTeam("pre_match");w.getScoreboard().addScoreHolderToTeam(blue.getNameForScoreboard(),oldTeam);
        lobby(blue,helper,red);
        ctx.assertTrue(HexGame.isActive(w.getServer())&&g.engaged(),"Partner lobby starts both systems");
        ctx.assertEquals(ArenaGame.partnerTeam(blue),"blue","Partner owns blue roster");
        ctx.assertTrue(w.getScoreboard().getTeam("hexarena_blue")==null,"No arena-owned scoreboard team");
        HexGame.setRole(blue,Role.WARRIOR,true);HexGame.setRole(helper,Role.WARRIOR,true);HexGame.setRole(red,Role.WARRIOR,true);
        float pre=red.getHealth();g.hit(blue,red,10);ctx.assertTrue(red.getHealth()==pre,"Countdown rejects damage");
        int passiveBaseline=g.xp(blue);
        ctx.waitAndRun(110,()->{
            ctx.assertTrue(g.running(),"Match starts after countdown");
            ctx.assertEquals(g.xp(blue),passiveBaseline,"Neither mod grants passive XP even after role selection");
            ctx.assertEquals(g.wave,1,"Only first wave before 90 second interval");
            ctx.assertEquals(minions(w,"blue",null),3L,"Exactly three blue minions");ctx.assertEquals(minions(w,"red",null),3L,"Exactly three red minions");
            for(String kind:List.of("melee","caster","siege"))ctx.assertEquals(minions(w,"blue",kind),1L,"One minion of each type");
            ctx.assertEquals(unit(w,"blue","melee").getMaxHealth(),24f,"Initial minion HP is one third of current cap");
            for(Entity entity:w.iterateEntities())if(entity instanceof UnitEntity u&&u.isAlive()){
                ctx.assertFalse(u.isCollidable(),"All arena kinds disable solid collision: "+u.kind());
                ctx.assertFalse(u.isPushable(),"All arena kinds disable pushing: "+u.kind());
                ctx.assertFalse(u.collidesWith(blue),"All arena kinds allow player passage: "+u.kind());
                ctx.assertTrue(u.canHit(),"Attack/interaction targeting stays available: "+u.kind());
                Vec3d saved=blue.getPos(),velocity=blue.getVelocity();
                blue.setPosition(u.getPos().add(-3,0,0));blue.move(net.minecraft.entity.MovementType.SELF,new Vec3d(6,0,0));
                ctx.assertTrue(blue.getX()>u.getX()+2,"Player physically crosses arena unit: "+u.kind());
                blue.setPosition(u.getPos().add(.1,0,0));blue.setVelocity(Vec3d.ZERO);u.setVelocity(Vec3d.ZERO);u.pushAwayFrom(blue);
                ctx.assertEquals(blue.getVelocity(),Vec3d.ZERO,"Unit never pushes player: "+u.kind());
                ctx.assertEquals(u.getVelocity(),Vec3d.ZERO,"Unit never pushes itself: "+u.kind());
                ctx.assertTrue(w.getEntityCollisions(blue,blue.getBoundingBox()).isEmpty(),"Actual optimized collision list excludes unit: "+u.kind());
                blue.pushAwayFrom(u);
                ctx.assertEquals(blue.getVelocity(),Vec3d.ZERO,"Player-side reverse push also disabled: "+u.kind());
                ctx.assertFalse(blue.collidesWith(u),"Player-side collision also disabled: "+u.kind());
                blue.setPosition(saved);blue.setVelocity(velocity);
            }
            int growthClock=g.ticks;float bornHp=unit(w,"blue","melee").getMaxHealth();
            g.ticks=12000;ctx.assertEquals(g.minionHealth("melee"),48f,"Ten minute health");
            g.ticks=24000;ctx.assertEquals(g.minionHealth("melee"),72f,"Twenty minute melee cap");
            ctx.assertEquals(g.minionHealth("caster"),48f,"Caster cap");ctx.assertEquals(g.minionHealth("siege"),144f,"Siege cap");ctx.assertEquals(g.minionHealth("super"),240f,"Super cap");
            ctx.assertEquals(unit(w,"blue","melee").getMaxHealth(),bornHp,"Existing wave keeps birth health");g.ticks=growthClock;
            Vec3d impulse=new Vec3d(.21,.12,-.17);
            for(String kind:List.of("melee","caster","siege","super")){
                UnitEntity attacker;
                if(kind.equals("super")){attacker=new UnitEntity(HexArena.UNIT,w);attacker.configure("super","red",80,1,g.matchId);attacker.setPosition(blue.getPos().add(2,0,0));w.spawnEntity(attacker);}
                else attacker=unit(w,"red",kind);
                blue.setHealth(blue.getMaxHealth());blue.timeUntilRegen=0;blue.setVelocity(impulse);float healthBefore=blue.getHealth();
                if(kind.equals("caster")||kind.equals("siege")){
                    BoltEntity shot=new BoltEntity(HexArena.BOLT,w);shot.setup(attacker,blue,2,1000);shot.tick();
                }else g.hit(attacker,blue,2);
                ctx.assertTrue(blue.getHealth()<healthBefore,"Minion damage still applies: "+kind);
                ctx.assertEquals(blue.getVelocity(),impulse,"Minion hit preserves player momentum: "+kind);
                if(kind.equals("super"))attacker.discard();
            }
            blue.setHealth(blue.getMaxHealth());blue.timeUntilRegen=0;blue.setVelocity(Vec3d.ZERO);g.hit(red,blue,2);
            ctx.assertTrue(blue.getVelocity().lengthSquared()>0,"Non-minion knockback remains enabled");blue.setVelocity(Vec3d.ZERO);blue.setHealth(blue.getMaxHealth());
            System.out.println("ARENA_MINION_GROWTH_KNOCKBACK_OK minuteSteps=20 cap=true melee/caster/siege/super=noKnockback otherDamage=normal");
            UnitEntity ownTower=unit(w,"blue","outer"),ownMinion=unit(w,"blue","melee"),arrowEnemy=unit(w,"red","caster");
            Vec3d ownTowerPos=ownTower.getPos(),ownMinionPos=ownMinion.getPos(),enemyPos=arrowEnemy.getPos();
            ownTower.setPosition(center.add(-3,0,5));ownMinion.setPosition(center.add(1,0,5));arrowEnemy.setPosition(center.add(5,0,5));
            float towerHp=ownTower.getHealth(),minionHp=ownMinion.getHealth(),enemyHp=arrowEnemy.getHealth();
            var arrow=new net.minecraft.entity.projectile.ArrowEntity(net.minecraft.entity.EntityType.ARROW,w);
            arrow.setOwner(blue);arrow.setNoGravity(true);arrow.setPosition(center.add(-7,.7,5));arrow.setVelocity(2,0,0);w.spawnEntity(arrow);
            for(int i=0;i<10&&!arrow.isRemoved();i++)arrow.tick();
            ctx.assertEquals(ownTower.getHealth(),towerHp,"Arrow passes friendly tower without damage");
            ctx.assertEquals(ownMinion.getHealth(),minionHp,"Arrow passes friendly minion without damage");
            ctx.assertTrue(arrowEnemy.getHealth()<enemyHp,"Real arrow passes two friendly models and hits enemy behind them");
            arrow.discard();ownTower.setPosition(ownTowerPos);ownMinion.setPosition(ownMinionPos);arrowEnemy.setPosition(enemyPos);
            System.out.println("ARENA_ARROW_PASS_THROUGH_OK reversePlayerPush=disabled friendlyTower=passed friendlyMinion=passed enemyBehind=hit");
            UnitEntity tower=unit(w,"red","outer");
            ctx.assertTrue(tower.getCustomName().getString().contains("红方")&&tower.getCustomName().getString().contains("防御塔"),"Colored Chinese tower name");
            ctx.assertTrue(tower.canHit(),"Tower remains targetable by attacks");
            ctx.assertFalse(tower.isCollidable(),"Tower keeps attack hitbox without blocking movement");
            ctx.assertFalse(tower.collidesWith(blue),"Tower collision disabled for players");
            ctx.assertFalse(tower.collidesWith(unit(w,"blue","melee")),"Tower collision disabled for minions");
            float hp=tower.getHealth();g.hit(blue,tower,10);ctx.assertTrue(Math.abs(tower.getHealth()-(hp-2))<0.01,"Backdoor reduces damage");
            UnitEntity minion=unit(w,"blue","melee");minion.setPosition(tower.getPos().add(-3,0,0));minion.move(net.minecraft.entity.MovementType.SELF,new Vec3d(6,0,0));ctx.assertTrue(minion.getX()>tower.getX()+2,"Minion walks through tower volume");minion.setPosition(tower.getPos().add(-3,0,0));tower.timeUntilRegen=0;hp=tower.getHealth();g.hit(blue,tower,10);ctx.assertTrue(Math.abs(tower.getHealth()-(hp-10))<0.01,"Minions remove backdoor protection");
            blue.teleport(w,tower.getX()-2,tower.getY(),tower.getZ(),0,0);red.teleport(w,tower.getX()+2,tower.getY(),tower.getZ(),0,0);
            tower.targetId=blue.getUuid();tower.forcedTargetId=null;tickPrivate(g,"tickTower",tower);
            ctx.assertEquals(tower.targetId,minion.getUuid(),"Tower reacquires minion before passive player target");
            assertTowerShot(ctx,g,tower,minion);
            red.timeUntilRegen=0;g.hit(blue,red,1);tickPrivate(g,"tickTower",tower);
            ctx.assertEquals(tower.targetId,blue.getUuid(),"Tower overrides minions when enemy attacks ally");
            assertTowerShot(ctx,g,tower,blue);tower.ramp=100;assertTowerShot(ctx,g,tower,blue);
            blue.teleport(w,center.x-58,center.y,center.z,0,0);tickPrivate(g,"tickTower",tower);
            ctx.assertEquals(tower.targetId,minion.getUuid(),"Tower returns to minions after aggressor leaves range");
            minion.pathIndex=2;minion.targetId=red.getUuid();g.ticks=((g.ticks+9)/10)*10;tickPrivate(g,"tickMinion",minion);
            ctx.assertEquals(minion.targetId,tower.getUuid(),"Minion switches from player to higher priority tower");
            UnitEntity rivalMinion=unit(w,"red","melee");Vec3d rivalPos=rivalMinion.getPos(),actorPos=minion.getPos(),towerPos=tower.getPos(),redPos=red.getPos();
            minion.setPosition(center.add(5,0,0));red.setPosition(center.add(6,0,0));rivalMinion.setPosition(center.add(9,0,0));
            minion.targetId=red.getUuid();tickPrivate(g,"tickMinion",minion);
            ctx.assertEquals(minion.targetId,rivalMinion.getUuid(),"Minion switches from nearby player to higher-priority minion");
            rivalMinion.setPosition(center.add(60,0,0));tickPrivate(g,"tickMinion",minion);
            ctx.assertEquals(minion.targetId,red.getUuid(),"Player selected only when no tower or minion is in range");
            rivalMinion.setPosition(center.add(9,0,0));tower.setPosition(center.add(14,0,0));tickPrivate(g,"tickMinion",minion);
            ctx.assertEquals(minion.targetId,tower.getUuid(),"Tower wins over both closer minion and player");
            rivalMinion.setPosition(rivalPos);minion.setPosition(actorPos);tower.setPosition(towerPos);red.setPosition(redPos);
            System.out.println("ARENA_TARGET_PRIORITY_OK tower>minion>player reacquire=true");
            UnitEntity victim=unit(w,"red","caster");helper.teleport(w,victim.getX()+1,victim.getY(),victim.getZ(),0,0);
            int killerXp=g.xp(blue),helperXp=g.xp(helper);g.hit(blue,victim,100);
            ctx.assertEquals(g.xp(blue)-killerXp,1,"Minion kill XP at 0.1x");ctx.assertEquals(g.xp(helper)-helperXp,0,"Nearby fractional XP retained");
            red.teleport(w,center.x,center.y,center.z,0,0);blue.teleport(w,center.x-1,center.y,center.z,0,0);helper.teleport(w,center.x+1,center.y,center.z,0,0);
            helperXp=g.xp(helper);killerXp=g.xp(blue);red.timeUntilRegen=0;g.hit(helper,red,1);red.timeUntilRegen=0;g.hit(blue,red,100);
            ctx.assertTrue(red.isDead()&&HexRespawn.isDead(red),"Partner owns real death countdown");
            ctx.assertEquals(g.players.get(blue.getUuid()).kills,1,"Kill recorded once");ctx.assertEquals(g.players.get(helper.getUuid()).assists,1,"Assist recorded");
            ctx.assertEquals(g.xp(blue)-killerXp,4,"Player kill XP has no partner duplicate");ctx.assertEquals(g.xp(helper)-helperXp,1,"Assist XP has no partner duplicate");
        });
        ctx.waitAndRun(120,()->blue.addExperience(100));
        ctx.waitAndRun(125,()->{ctx.assertTrue(blue.experienceLevel>1,"Real level-up notification survives");blue.addExperience(100);});
        ctx.waitAndRun(135,()->{
            ctx.assertTrue(blue.experienceLevel>5,"Repeated real level-up survives");
            ServerPlayerEntity respawned=w.getServer().getPlayerManager().respawnPlayer(red,false,Entity.RemovalReason.KILLED);
            ctx.assertTrue(respawned.isSpectator()&&HexRespawn.isDead(respawned),"Partner spectator respawn stays in control");
            int xp=g.xp(blue);g.spend(blue,2);ctx.assertEquals(g.xp(blue),xp-2,"Spending uses vanilla XP points");
            var relic=g.config.relics.get(0);blue.teleport(w,relic.x,relic.y,relic.z,0,0);blue.setHealth(4);g.tick();
            UnitEntity pack=unit(w,"blue","relic");ctx.assertTrue(Math.abs(blue.getHealth()-(4+blue.getMaxHealth()*.25f))<.01,"Relic heals quarter of upgraded maximum health");ctx.assertEquals(pack.utilityState(),"pickup","Relic survives to play pickup animation");
            UnitEntity cannon=unit(w,"blue","cannon");blue.teleport(w,cannon.getX(),cannon.getY(),cannon.getZ(),0,0);
            ctx.assertTrue(g.useCannon(blue,cannon),"Cannon right click accepted");ctx.assertTrue(blue.isSpectator()&&g.players.get(blue.getUuid()).flightUntil>g.ticks,"Cannon launches immediately without channel");ctx.assertEquals(cannon.utilityState(),"fire","Cannon starts fire animation");
        });
        ctx.waitAndRun(180,()->{
            ctx.assertFalse(blue.isSpectator(),"Cannon flight completes");ctx.assertTrue(blue.squaredDistanceTo(g.config.cannons.get(0).landing.vec())<9,"Cannon reaches landing");
            ctx.assertEquals(unit(w,"blue","cannon").utilityState(),"idle","Cannon returns to idle");ctx.assertEquals(unit(w,"blue","relic").utilityState(),"cooldown","Relic plays cooldown rather than being discarded");
            // Fast forward only the arena clock to check scheduled waves and utility recovery.
            int interval=g.config.rules.waveSeconds*20;g.ticks=g.config.rules.firstWaveSeconds*20+interval-1;g.tick();
            ctx.assertEquals(g.wave,2,"Next wave occurs at configured 90 second interval");
            ctx.assertEquals(unit(w,"blue","relic").utilityState(),"respawn","Ready relic plays respawn animation");
            UnitEntity inhibit=unit(w,"red","inhibitor");for(String kind:List.of("outer","inner","inhibitor"))g.hit(blue,unit(w,"red",kind),100000);
            long blueMelee=minions(w,"blue","melee"),blueTotal=minions(w,"blue",null);
            g.ticks=g.config.rules.firstWaveSeconds*20+2*interval-1;g.tick();
            ctx.assertEquals(minions(w,"blue","super"),1L,"Destroyed opposing inhibitor enables super minion");
            ctx.assertEquals(minions(w,"blue","melee"),blueMelee,"Super replaces melee");ctx.assertEquals(minions(w,"blue",null)-blueTotal,3L,"Super wave still has exactly three units");
            g.stop();ctx.assertFalse(HexGame.isActive(w.getServer()),"Arena stop also stops partner");
            ctx.assertEquals(g.xp(blue),123,"Pre-match XP restored");ctx.assertEquals(blue.getInventory().count(Items.DIAMOND),3,"Inventory restored");ctx.assertEquals(blue.getScoreboardTeam(),oldTeam,"Partner restores original scoreboard team");
            lobby(blue,helper,w.getServer().getPlayerManager().getPlayer(red.getUuid()));
        });
        ctx.waitAndRun(220,()->{
            for(String kind:List.of("outer","inner","inhibitor","nexus_tower_left","nexus_tower_right","nexus"))g.hit(blue,unit(w,"red",kind),100000);
            ctx.assertEquals(g.phase,"finished","Nexus destruction ends match");ctx.assertEquals(g.winner,"blue","Winning side");ctx.assertFalse(HexGame.isActive(w.getServer()),"Nexus also stops partner game");
            ctx.assertEquals(g.xp(blue),123,"XP restored after win");ctx.assertFalse(g.players.get(blue.getUuid()).playing,"Player exits active match");
            for(Entity e:w.iterateEntities())ctx.assertFalse(e instanceof UnitEntity||e instanceof BoltEntity,"No arena entities left after reset");
            EconomyAssertions.run(ctx,g,blue,helper,w.getServer().getPlayerManager().getPlayer(red.getUuid()));
            ctx.complete();
        });
    }
}
