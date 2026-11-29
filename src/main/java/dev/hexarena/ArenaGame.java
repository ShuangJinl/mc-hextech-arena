package dev.hexarena;

import com.google.gson.*;
import com.hexmayhem.game.HexGame;
import com.hexmayhem.game.HexRespawn;
import net.minecraft.entity.*;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.item.*;
import net.minecraft.nbt.*;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.*;
import net.minecraft.scoreboard.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import java.nio.file.*;
import java.io.IOException;
import java.util.*;
import java.util.function.Predicate;

/** One authoritative arena per save. Datapacks call commands, never duplicate ticks. */
public final class ArenaGame {
    public static final Gson JSON=new GsonBuilder().setPrettyPrinting().create();
    public final MinecraftServer server;
    public ArenaConfig config;
    public final ArenaEconomy economy;
    public String phase="lobby",matchId="";
    public int ticks,countdown,wave,nextWaveTick;
    public String winner="";
    public final Map<UUID,PlayerState> players=new LinkedHashMap<>();
    private final List<UnitEntity> units=new ArrayList<>();
    private final Map<String,UnitEntity> buildings=new LinkedHashMap<>();
    private final Set<String> destroyed=new HashSet<>();
    private final Map<String,Integer> inhibitorTimers=new HashMap<>();
    private final Map<UUID,Map<UUID,Integer>> assists=new HashMap<>();
    private final Map<UUID,UUID> lastHit=new HashMap<>();
    private final Map<UUID,Integer> lastHitTick=new HashMap<>();
    private final List<PendingShot> shots=new ArrayList<>();
    private final List<Relic> relicStates=new ArrayList<>();
    private final Set<Long> forced=new HashSet<>();
    private final Path directory;
    public ArenaGame(MinecraftServer server) {
        this.server=server;economy=new ArenaEconomy(this);directory=server.getSavePath(WorldSavePath.ROOT).resolve("hexarena");
        try {
            Files.createDirectories(directory);
            Path cfg=directory.resolve("arena.json");
            config=Files.exists(cfg)?JSON.fromJson(Files.readString(cfg),ArenaConfig.class):new ArenaConfig();
            if(config==null)config=new ArenaConfig();
            if(config.schema<5&&Files.exists(cfg)) {
                Path backup=directory.resolve("arena.before-0.4.1.json");
                if(!Files.exists(backup))Files.copy(cfg,backup);
            }
            config.migrate();saveConfig();
            Path saved=directory.resolve("players.json");
            if(Files.exists(saved)) {
                Recovery recovery=JSON.fromJson(Files.readString(saved),Recovery.class);
                if(recovery!=null&&recovery.players!=null) for(PlayerState p:recovery.players) players.put(UUID.fromString(p.uuid),p);
                if(recovery!=null&&recovery.forced!=null) {forced.addAll(recovery.forced);releaseChunks();}
            }
            // Retire the legacy scoreboard teams once; HexMayhem owns every new roster.
            for(String side:List.of("blue","red")){Team legacy=server.getScoreboard().getTeam("hexarena_"+side);if(legacy!=null)server.getScoreboard().removeTeam(legacy);}
            // Crash/restart deliberately aborts the old match; restore snapshots on login.
        } catch(Exception e) {throw new IllegalStateException("Cannot load arena config/recovery; refusing to overwrite it",e);}
    }
    public boolean running() {return phase.equals("running");}
    public boolean engaged() {return running()||phase.equals("countdown");}
    public ServerWorld world() {return server.getWorld(RegistryKey.of(RegistryKeys.WORLD,Identifier.of(config.dimension)));}
    public void saveConfig() {write(directory.resolve("arena.json"),JSON.toJson(config));}
    private void write(Path path,String content) {
        try {Path tmp=path.resolveSibling(path.getFileName()+".tmp");Files.writeString(tmp,content);Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
        catch(IOException e) {throw new IllegalStateException("Arena save failed: "+path,e);}
    }
    public void save() {
        Recovery recovery=new Recovery();recovery.players=new ArrayList<>(players.values());recovery.forced=new ArrayList<>(forced);
        write(directory.resolve("players.json"),JSON.toJson(recovery));
    }
    public void reload() {
        if(engaged())throw new IllegalStateException("对局进行中不能重载配置");
        try {ArenaConfig next=JSON.fromJson(Files.readString(directory.resolve("arena.json")),ArenaConfig.class);if(next==null)throw new IllegalArgumentException("空配置");next.migrate();config=next;saveConfig();}
        catch(IOException e) {throw new IllegalStateException(e);}
    }
    /** Called before HexMayhem changes inventories. Teams are owned by its lobby. */
    public void validateStart() {
        if(engaged())throw new IllegalStateException("已有对局正在进行");
        List<String> errors=new ArrayList<>(config.errors());
        if(world()==null)errors.add("目标维度不存在");
        if(!errors.isEmpty())throw new IllegalStateException(String.join("；",errors));
        for(ServerPlayerEntity p:server.getPlayerManager().getPlayerList()) {
            PlayerState state=players.get(p.getUuid());
            if(p.isDead()||p.isSpectator())throw new IllegalStateException("参战玩家必须存活并退出旁观模式");
            if(state!=null&&!state.snapshot.isEmpty())throw new IllegalStateException("玩家有待恢复快照，请先退出重进存档");
        }
    }
    public static String partnerTeam(ServerPlayerEntity p) {
        Team team=p.getScoreboardTeam();if(team==null)return null;
        return switch(team.getName()){case "hex_blue"->"blue";case "hex_red"->"red";default->null;};
    }
    public void beforePartnerStart() {
        validateStart();
        if(server.getPlayerManager().getPlayerList().stream().noneMatch(p->partnerTeam(p)!=null))
            throw new IllegalStateException("请通过 /hex start 分队大厅开始对局");
        cleanup();destroyed.clear();inhibitorTimers.clear();assists.clear();lastHit.clear();lastHitTick.clear();shots.clear();
        matchId=UUID.randomUUID().toString();ticks=0;wave=0;nextWaveTick=config.rules.firstWaveSeconds*20;winner="";countdown=config.rules.countdownSeconds*20;phase="countdown";economy.beginMatch();
        for(ServerPlayerEntity p:server.getPlayerManager().getPlayerList())captureParticipant(p);
        save();forceChunks();save();
    }
    public void captureParticipant(ServerPlayerEntity p) {
        String side=partnerTeam(p);if(side==null)return;
        PlayerState state=players.computeIfAbsent(p.getUuid(),id->new PlayerState(id,p.getName().getString()));
        if(state.playing)return;
        capture(p,state);state.team=side;state.playing=true;state.name=p.getName().getString();
        state.kills=state.deaths=state.assists=state.flightUntil=state.cannonReady=state.earned=0;state.xpRemainder=0;economy.start(p);
        save();
    }
    public void afterPartnerStart() {
        try {for(ServerPlayerEntity p:combatPlayers())prepare(p);spawnBuildings();spawnUtilities();save();}
        catch(RuntimeException e){HexGame.stop(server);throw e;}
    }
    public void partnerPrepared(ServerPlayerEntity p) {
        if(engaged()&&partnerTeam(p)!=null)prepare(p);
    }
    public List<ServerPlayerEntity> participants() {return server.getPlayerManager().getPlayerList().stream().filter(p->players.containsKey(p.getUuid())).toList();}
    public List<ServerPlayerEntity> combatPlayers() {return participants().stream().filter(p->players.get(p.getUuid()).playing).toList();}
    public String team(Entity e) {
        if(e instanceof UnitEntity u)return u.team();
        if(e instanceof ServerPlayerEntity p) {PlayerState s=players.get(p.getUuid());return s!=null&&s.playing?partnerTeam(p):null;}
        return null;
    }
    public boolean activeUnit(UnitEntity u) {return engaged()&&matchId.equals(u.matchId);}
    public boolean targetable(LivingEntity e) {
        if(!e.isAlive()||e.getWorld()!=world())return false;
        if(e instanceof UnitEntity u)return activeUnit(u)&&(u.minion()||(!u.kind().equals("relic")&&!u.kind().equals("cannon")&&buildingVulnerable(u.buildingId)));
        if(e instanceof ServerPlayerEntity p) {PlayerState s=players.get(p.getUuid());return s!=null&&s.playing&&s.flightUntil==0&&!HexRespawn.isDead(p)&&!p.isSpectator()&&!p.isCreative();}
        return false;
    }
    public boolean enemy(Entity a,Entity b) {String x=team(a),y=team(b);return x!=null&&y!=null&&!x.equals(y);}
    public boolean allowDamage(LivingEntity victim,DamageSource source,float amount) {
        boolean unit=victim instanceof UnitEntity u&&activeUnit(u);
        PlayerState state=victim instanceof ServerPlayerEntity p?players.get(p.getUuid()):null;
        if(!unit&&(state==null||!state.playing))return true;
        if(!running()||state!=null&&state.flightUntil!=0)return false;
        Entity attacker=source.getAttacker();
        if(attacker!=null&&!enemy(attacker,victim))return false;
        if(unit&&attacker==null)return false;
        return true;
    }
    public void afterDamage(LivingEntity victim,DamageSource source,float damage,boolean blocked) {
        if(!running()||blocked||damage<=0)return;
        if(source.getAttacker() instanceof ServerPlayerEntity p&&enemy(p,victim)&&players.get(p.getUuid()).playing) {
            assists.computeIfAbsent(victim.getUuid(),id->new HashMap<>()).put(p.getUuid(),ticks);
            lastHit.put(victim.getUuid(),p.getUuid());lastHitTick.put(victim.getUuid(),ticks);
            if(victim instanceof ServerPlayerEntity) for(UnitEntity tower:units) if(tower.isAlive()&&tower.tower()&&tower.team().equals(team(victim))&&tower.squaredDistanceTo(p)<=config.rules.towerRange*config.rules.towerRange) {
                if(!p.getUuid().equals(tower.targetId))tower.ramp=0;
                tower.forcedTargetId=p.getUuid();tower.targetId=p.getUuid();
            }
        }
    }
    private UUID killer(LivingEntity victim,DamageSource source) {
        Entity e=source.getAttacker();
        if(e instanceof ServerPlayerEntity p&&enemy(p,victim))return p.getUuid();
        UUID last=lastHit.get(victim.getUuid());
        if(last!=null&&ticks-lastHitTick.getOrDefault(victim.getUuid(),-999999)<=config.rules.assistWindowSeconds*20) {PlayerState s=players.get(last);if(s!=null&&!s.team.equals(team(victim)))return last;}
        return null;
    }
    private void recordPlayerDeath(ServerPlayerEntity p,DamageSource source) {
        PlayerState s=players.get(p.getUuid());s.deaths++;s.flightUntil=0;
        UUID id=killer(p,source);PlayerState killer=id==null?null:players.get(id);
        if(killer!=null) {killer.kills++;reward(id,config.rules.playerKillXp);}
        Map<UUID,Integer> contributors=assists.remove(p.getUuid());
        economy.combatDeath(p,id,contributors);
        if(contributors!=null) for(var entry:contributors.entrySet()) {
            PlayerState a=players.get(entry.getKey());
            if(!entry.getKey().equals(id)&&a!=null&&a.playing&&!a.team.equals(s.team)&&ticks-entry.getValue()<=config.rules.assistWindowSeconds*20) {a.assists++;reward(entry.getKey(),config.rules.assistXp);}
        }
        lastHit.remove(p.getUuid());lastHitTick.remove(p.getUuid());
    }
    public void afterDeath(LivingEntity entity,DamageSource source) {
        // Observe real deaths for XP only. The partner mod owns death cancellation,
        // drops, countdown, respawn location, health and game mode.
        if(entity instanceof ServerPlayerEntity p) {
            PlayerState state=players.get(p.getUuid());
            if(running()&&state!=null&&state.playing) {recordPlayerDeath(p,source);save();}
            return;
        }
        if(!(entity instanceof UnitEntity u)||!running()||!matchId.equals(u.matchId))return;
        if(u.minion()) {
            UUID id=killer(u,source);if(id!=null)reward(id,config.rules.minionKillXp);
            economy.combatDeath(u,id,assists.get(u.getUuid()));
            for(ServerPlayerEntity p:combatPlayers()) if(!p.getUuid().equals(id)&&enemy(p,u)&&targetable(p)&&p.squaredDistanceTo(u)<=config.rules.nearbyXpRadius*config.rules.nearbyXpRadius) reward(p.getUuid(),config.rules.minionNearbyXp);
        } else if(!u.buildingId.isEmpty()) {
            destroyed.add(u.buildingId);buildings.remove(u.buildingId);
            world().spawnParticles(ParticleTypes.EXPLOSION,u.getX(),u.getY()+1,u.getZ(),8,1,1,1,0);
            if(u.kind().equals("inhibitor"))inhibitorTimers.put(u.buildingId,ticks+config.rules.inhibitorRespawnSeconds*20);
            if(u.kind().equals("nexus"))finish(u.team().equals("blue")?"red":"blue");
        }
        assists.remove(u.getUuid());lastHit.remove(u.getUuid());lastHitTick.remove(u.getUuid());
    }
    public boolean buildingVulnerable(String id) {
        ArenaConfig.Building definition=config.buildings.stream().filter(b->b.id.equals(id)).findFirst().orElse(null);
        return definition!=null&&definition.requires.stream().allMatch(destroyed::contains);
    }
    public boolean enemyMinionNear(UnitEntity tower) {return units.stream().anyMatch(u->u.isAlive()&&u.minion()&&enemy(u,tower)&&u.squaredDistanceTo(tower)<=config.rules.towerVisionRadius*config.rules.towerVisionRadius);}
    private void reward(UUID uuid,int amount) {
        PlayerState state=players.get(uuid);if(state==null||!state.playing||amount<=0)return;
        ServerPlayerEntity p=server.getPlayerManager().getPlayer(uuid);
        if(p!=null) {
            ArenaMath.XpGrant grant=ArenaMath.scaleXp(amount,config.rules.xpMultiplier,state.xpRemainder);
            state.xpRemainder=grant.remainder();
            if(grant.points()>0) {p.addExperience(grant.points());state.earned+=grant.points();}
        } // No offline passive/reward farming; fractional XP is retained per player.
    }
    public void setXpMultiplier(double multiplier) {
        if(!Double.isFinite(multiplier)||multiplier<0||multiplier>100)throw new IllegalArgumentException("经验倍率范围为 0 到 100");
        config.rules.xpMultiplier=multiplier;saveConfig();
    }
    public int xp(ServerPlayerEntity p) {return ArenaMath.xpAtLevel(p.experienceLevel)+Math.round(p.experienceProgress*ArenaMath.xpToNext(p.experienceLevel));}
    private void setXp(ServerPlayerEntity p,int amount) {p.experienceLevel=0;p.experienceProgress=0;p.totalExperience=0;p.addExperience(Math.max(0,amount));}
    public void spend(ServerPlayerEntity p,int amount) {
        if(!running()||!targetable(p))throw new IllegalStateException("只能在存活参战时消费经验");
        setXp(p,ArenaMath.spend(xp(p),amount));save();
    }
    public void tick() {
        if(!engaged()&&server.getTicks()%20==0){for(var p:server.getPlayerManager().getPlayerList())economy.clear(p);}
        if(server.getTicks()%100==0)economy.cleanDropped();
        if(phase.equals("countdown")) {
            if(--countdown<=0)phase="running";
        } else if(running()) {
            ticks++;
            tickPlayers();economy.tick();
            if(ticks>=nextWaveTick){spawnWave();nextWaveTick=ticks+config.rules.waveSeconds*20;}
            units.removeIf(Entity::isRemoved);
            for(UnitEntity u:new ArrayList<>(units))if(u.isAlive()) {if(u.tower())tickTower(u);else if(u.minion())tickMinion(u);}
            List<PendingShot> ready=shots.stream().filter(s->s.at<=ticks).toList();shots.removeAll(ready);
            for(PendingShot shot:ready) {if(!running())break;Entity from=world().getEntity(shot.from),to=world().getEntity(shot.to);if(from instanceof UnitEntity u&&u.isAlive()&&to instanceof LivingEntity victim&&targetable(victim)&&enemy(u,victim)&&u.squaredDistanceTo(victim)<=shot.range*shot.range) {if(shot.ranged){BoltEntity bolt=new BoltEntity(HexArena.BOLT,world());bolt.setup(u,victim,shot.damage,config.rules.boltSpeed);world().spawnEntity(bolt);}else hit(u,victim,shot.damage);}}
            if(!running())return;
            tickInhibitors();tickRelics();
            if(ticks%100==0) {assists.values().forEach(map->map.entrySet().removeIf(e->ticks-e.getValue()>config.rules.assistWindowSeconds*20));save();}
        }
    }
    public void setWaveInterval(int seconds){
        if(seconds<1||seconds>3600)throw new IllegalArgumentException("出兵间隔范围为1到3600秒");
        config.rules.waveSeconds=seconds;
        nextWaveTick=running()?ticks+seconds*20:config.rules.firstWaveSeconds*20;
        saveConfig();
    }
    private void tickPlayers() {
        for(ServerPlayerEntity p:combatPlayers()) {
            PlayerState s=players.get(p.getUuid());p.getHungerManager().setFoodLevel(20);p.getHungerManager().setSaturationLevel(0);
            if(s.flightUntil!=0&&HexRespawn.isDead(p)){s.flightUntil=0;continue;}
            if(s.flightUntil!=0) {
                if(ticks>=s.flightUntil){s.flightUntil=0;p.changeGameMode(GameMode.ADVENTURE);teleport(p,s.flightTo);p.fallDistance=0;}
                else {double fraction=1-(double)(s.flightUntil-ticks)/config.rules.cannonFlightTicks;Vec3d at=s.flightFrom.vec().lerp(s.flightTo.vec(),fraction).add(0,4*config.rules.cannonArcHeight*fraction*(1-fraction),0);p.teleport(world(),at.x,at.y,at.z,s.flightTo.yaw,0);p.setVelocity(Vec3d.ZERO);}
                continue;
            }

        }
    }
    private LivingEntity find(UnitEntity u,double range,Predicate<LivingEntity> filter) {
        return world().getEntitiesByClass(LivingEntity.class,u.getBoundingBox().expand(range),e->e!=u&&targetable(e)&&enemy(u,e)&&filter.test(e)&&u.squaredDistanceTo(e)<=range*range).stream().min(Comparator.comparingInt((LivingEntity e)->priority(u,e)).thenComparingDouble(u::squaredDistanceTo)).orElse(null);
    }
    private int priority(UnitEntity actor,LivingEntity target) {
        if(actor.tower()) {
            if(target instanceof UnitEntity u&&u.minion())return switch(u.kind()){case "siege","super"->0;case "melee"->1;default->2;};
            return 3;
        }
        if(target instanceof UnitEntity u)return u.tower()?0:u.minion()?1:3;
        return 2;
    }
    private LivingEntity current(UnitEntity u,double range) {Entity e=u.targetId==null?null:world().getEntity(u.targetId);return e instanceof LivingEntity l&&targetable(l)&&enemy(u,l)&&u.squaredDistanceTo(l)<=range*range?l:null;}
    private void tickTower(UnitEntity u) {
        LivingEntity target=null;
        if(u.forcedTargetId!=null) {
            Entity forced=world().getEntity(u.forcedTargetId);
            if(forced instanceof ServerPlayerEntity p&&targetable(p)&&enemy(u,p)&&u.squaredDistanceTo(p)<=config.rules.towerRange*config.rules.towerRange)target=p;
            else u.forcedTargetId=null;
        }
        if(target==null)target=find(u,config.rules.towerRange,e->!(e instanceof UnitEntity x&&x.structure()));
        UUID selected=target==null?null:target.getUuid();
        if(!Objects.equals(selected,u.targetId))u.ramp=0;
        u.targetId=selected;
        if(target==null||ticks<u.nextAttackTick)return;
        if(ticks-u.rampTick>config.rules.towerRampResetTicks)u.ramp=0;
        float damage=target.getMaxHealth()*0.2f;
        if(target instanceof ServerPlayerEntity)u.ramp++;else u.ramp=0;
        u.rampTick=ticks;u.nextAttackTick=ticks+config.rules.towerAttackTicks;
        attack(u,target,damage,true,4,config.rules.towerRange);
    }
    private void tickMinion(UnitEntity u) {
        List<ArenaConfig.Point> path=config.lanes.get(u.team());if(path==null||path.isEmpty())return;
        ArenaConfig.Point waypoint=path.get(Math.min(u.pathIndex,path.size()-1));
        LivingEntity target=current(u,config.rules.minionLeash);
        if(target!=null&&target.squaredDistanceTo(waypoint.vec())>config.rules.minionLeash*config.rules.minionLeash)target=null;
        if(target==null||ticks%10==0) {
            LivingEntity candidate=find(u,config.rules.minionAcquireRange,e->true);
            if(target==null||candidate!=null&&priority(u,candidate)<priority(u,target))target=candidate;
            u.targetId=target==null?null:target.getUuid();
        }
        if(target!=null) {
            double range=switch(u.kind()){case "caster"->8;case "siege"->9;default->2.8;};
            if(u.squaredDistanceTo(target)>range*range) {if(ticks%10==0)u.getNavigation().startMovingTo(target,1);}
            else {u.getNavigation().stop();u.getLookControl().lookAt(target,30,30);if(ticks>=u.nextAttackTick){u.nextAttackTick=ticks+30;double source=switch(u.kind()){case "caster"->config.rules.casterSourceDamage;case "siege"->config.rules.siegeSourceDamage;case "super"->config.rules.superSourceDamage;default->config.rules.meleeSourceDamage;};attack(u,target,ArenaMath.mapDamage(source,config.rules.damageScale),u.kind().equals("caster")||u.kind().equals("siege"),6,range);}}
        } else {
            if(u.getPos().squaredDistanceTo(waypoint.vec())<4&&u.pathIndex<path.size()-1){u.pathIndex++;waypoint=path.get(u.pathIndex);}
            if(ticks%10==0)u.getNavigation().startMovingTo(waypoint.x,waypoint.y,waypoint.z,1);
        }
        if(u.getY()<waypoint.y-32)u.discard();
    }
    private void attack(UnitEntity from,LivingEntity victim,float damage,boolean ranged,int windup,double range) {from.triggerAnim("main","attack");shots.add(new PendingShot(from.getUuid(),victim.getUuid(),ticks+windup,damage,ranged,range));}
    public void hit(Entity from,LivingEntity to,float damage) {if(from instanceof LivingEntity attacker&&running()&&targetable(to)&&enemy(from,to))to.damage(from instanceof UnitEntity tower&&tower.tower()
            ?new DamageSource(world().getRegistryManager().get(net.minecraft.registry.RegistryKeys.DAMAGE_TYPE).entryOf(net.minecraft.registry.RegistryKey.of(net.minecraft.registry.RegistryKeys.DAMAGE_TYPE,net.minecraft.util.Identifier.of("hexarena","tower_true"))),from,attacker)
            :world().getDamageSources().mobProjectile(from,attacker),damage);}
    private UnitEntity spawn(String kind,String side,ArenaConfig.Point at,float hp,String id) {
        UnitEntity u=new UnitEntity(HexArena.UNIT,world());float scale=switch(kind){case "melee","caster","siege","super"->config.rules.unitScale;case "cannon"->config.rules.cannonScale;case "relic"->config.rules.relicScale;default->config.rules.buildingScale;};
        u.configure(kind,side,hp,scale,matchId);u.buildingId=id;u.refreshPositionAndAngles(at.x,at.y,at.z,at.yaw,0);u.setBodyYaw(at.yaw);u.setHeadYaw(at.yaw);
        if(u.minion())u.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED).setBaseValue(config.rules.minionSpeed);
        world().spawnEntity(u);units.add(u);return u;
    }
    private void spawnBuildings() {for(ArenaConfig.Building b:config.buildings)spawnBuilding(b);}
    private void spawnBuilding(ArenaConfig.Building b) {float hp=switch(b.kind){case "outer"->config.rules.outerHp;case "inner"->config.rules.innerHp;case "inhibitor"->config.rules.inhibitorHp;case "nexus"->config.rules.nexusHp;default->config.rules.nexusTowerHp;};buildings.put(b.id,spawn(b.kind,b.team,b.position,hp,b.id));}
    private void spawnUtilities() {relicStates.clear();for(ArenaConfig.Point point:config.relics) {Relic relic=new Relic();relic.point=point;relic.unit=spawn("relic","blue",point,1,"");relicStates.add(relic);}for(ArenaConfig.Cannon c:config.cannons)spawn("cannon",c.team,c.position,1,c.id);}
    public float minionHealth(String kind){
        float maximum=switch(kind){case "super"->config.rules.superHp;case "caster"->config.rules.casterHp;case "siege"->config.rules.siegeHp;case "melee"->config.rules.meleeHp;default->throw new IllegalArgumentException("Not a minion kind");};
        return ArenaMath.minionHealth(maximum,ticks,config.rules.minionHpMinRatio,config.rules.minionHpGrowthSeconds,config.rules.minionHpGrowthStepSeconds);
    }
    private void spawnWave() {
        wave++;long count=units.stream().filter(u->u.isAlive()&&u.minion()).count();
        if(count+6>config.rules.maxMinions)return;
        for(String side:List.of("blue","red")) {
            ArenaConfig.Point start=config.minionSpawns.get(side);
            Vec3d direction=config.lanes.get(side).get(0).vec().subtract(start.vec()).normalize();
            Vec3d lateral=new Vec3d(-direction.z,0,direction.x).normalize();
            String enemy=side.equals("blue")?"red":"blue";
            boolean superWave=config.buildings.stream().anyMatch(b->b.team.equals(enemy)&&b.kind.equals("inhibitor")&&destroyed.contains(b.id));
            List<String> kinds=List.of(superWave?"super":"melee","caster","siege");
            for(int i=0;i<3;i++) {
                String kind=kinds.get(i);Vec3d pos=start.vec().add(lateral.multiply((i-1)*1.4));
                float hp=minionHealth(kind);
                spawn(kind,side,new ArenaConfig.Point(pos.x,pos.y,pos.z,start.yaw),hp,"");
            }
        }
    }
    private void tickInhibitors() {for(Iterator<Map.Entry<String,Integer>> it=inhibitorTimers.entrySet().iterator();it.hasNext();) {var e=it.next();if(ticks>=e.getValue()) {String id=e.getKey();it.remove();destroyed.remove(id);config.buildings.stream().filter(b->b.id.equals(id)).findFirst().ifPresent(this::spawnBuilding);}}}
    private void tickRelics() {
        for(Relic relic:relicStates) {
            if(relic.burstAt>0&&ticks>=relic.burstAt) {relic.burstAt=0;world().spawnParticles(ParticleTypes.HEART,relic.point.x,relic.point.y+1,relic.point.z,20,2,0.2,2,0);}
            if(relic.unit==null||!relic.unit.isAlive())continue;
            if(relic.unit.utilityState().equals("pickup")&&ticks>=relic.pickupUntil)relic.unit.setUtilityState("cooldown");
            if(relic.unit.utilityState().equals("cooldown")&&ticks>=relic.readyAt) {
                relic.unit.setUtilityState("respawn");relic.respawnUntil=ticks+24;
            }
            if(relic.unit.utilityState().equals("respawn")&&ticks>=relic.respawnUntil)relic.unit.setUtilityState("idle");
            if(!relic.unit.utilityState().equals("idle"))continue;
            ServerPlayerEntity p=combatPlayers().stream().filter(this::targetable).filter(x->x.getHealth()<x.getMaxHealth()&&x.squaredDistanceTo(relic.point.vec())<2.25).findFirst().orElse(null);
            if(p!=null) {
                p.heal(p.getMaxHealth()*0.25f);relic.unit.setUtilityState("pickup");relic.pickupUntil=ticks+38;
                relic.readyAt=ticks+Math.max(38,config.rules.relicRespawnSeconds*20);relic.burstAt=ticks+config.rules.relicBurstDelayTicks;
            }
        }
    }
    public boolean useCannon(ServerPlayerEntity p,UnitEntity unit) {
        if(!running()||!activeUnit(unit)||!unit.kind().equals("cannon")||!targetable(p)||!Objects.equals(team(p),unit.team())||p.squaredDistanceTo(unit)>16)return false;
        PlayerState s=players.get(p.getUuid());if(s.cannonReady>ticks)return true;
        ArenaConfig.Cannon cannon=config.cannons.stream().filter(c->c.id.equals(unit.buildingId)).findFirst().orElse(null);
        if(cannon==null)return false;
        s.cannonReady=ticks+config.rules.cannonCooldownSeconds*20;s.flightUntil=ticks+config.rules.cannonFlightTicks;
        s.flightFrom=new ArenaConfig.Point(p.getX(),p.getY(),p.getZ(),p.getYaw());s.flightTo=cannon.landing;
        p.changeGameMode(GameMode.SPECTATOR);p.fallDistance=0;
        unit.setUtilityState("fire");unit.utilityUntil=unit.age+20;
        world().spawnParticles(ParticleTypes.FLASH,unit.getX(),unit.getY()+2,unit.getZ(),1,0,0,0,0);
        world().spawnParticles(ParticleTypes.PORTAL,p.getX(),p.getY()+1,p.getZ(),30,0.5,1,0.5,0.1);
        return true;
    }
    public void finish(String side) {winner=side;HexGame.stop(server);}
    public void stop() {if(!engaged()&&!HexGame.isActive(server))throw new IllegalStateException("当前没有对局");HexGame.stop(server);}
    public void partnerStopped() {if(engaged())end(winner.isEmpty()?"lobby":"finished");}
    private void end(String next) {
        phase=next;cleanup();shots.clear();economy.cleanDropped();
        for(ServerPlayerEntity p:participants()){economy.clear(p);restore(p,players.get(p.getUuid()));}
        for(PlayerState s:players.values())s.playing=false;
        save();
    }
    public void shutdown() {if(engaged()||HexGame.isActive(server))HexGame.stop(server);save();}
    public void onJoin(ServerPlayerEntity p) {
        PlayerState s=players.get(p.getUuid());if(s==null)return;
        s.name=p.getName().getString();
        if(engaged()&&s.playing){economy.reapply(p);economy.sync(p,false);}
        if(!engaged()&&!s.snapshot.isEmpty()) {restore(p,s);s.playing=false;save();}
    }
    public void cleanLoadedUnits(ServerWorld w) {for(Entity e:entitySnapshot(w))if(e instanceof UnitEntity u&&!activeUnit(u)||e instanceof BoltEntity b&&(!running()||!matchId.equals(b.matchId)))e.discard();}
    private List<Entity> entitySnapshot(ServerWorld world) {List<Entity> result=new ArrayList<>();world.iterateEntities().forEach(result::add);return result;}
    private void cleanup() {for(ServerWorld w:server.getWorlds())for(Entity e:entitySnapshot(w))if(e instanceof UnitEntity||e instanceof BoltEntity)e.discard();units.clear();buildings.clear();relicStates.clear();releaseChunks();}
    private void forceChunks() {
        List<ArenaConfig.Point> points=new ArrayList<>();points.addAll(config.spawns.values());points.addAll(config.minionSpawns.values());points.addAll(config.relics);for(var b:config.buildings)points.add(b.position);for(var c:config.cannons){points.add(c.position);points.add(c.landing);}
        for(var path:config.lanes.values())for(int i=0;i<path.size();i++){points.add(path.get(i));if(i>0){Vec3d a=path.get(i-1).vec(),b=path.get(i).vec();int steps=Math.max(1,(int)Math.ceil(a.distanceTo(b)/8));for(int j=1;j<steps;j++){Vec3d v=a.lerp(b,(double)j/steps);points.add(new ArenaConfig.Point(v.x,v.y,v.z,0));}}}
        Set<Long> needed=new HashSet<>();for(var p:points){int cx=MathHelper.floor(p.x)>>4,cz=MathHelper.floor(p.z)>>4;for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)needed.add(ChunkPos.toLong(cx+x,cz+z));}
        if(needed.size()>512)throw new IllegalStateException("地图跨度过大，强制加载区块超过512");
        for(long id:needed)if(!world().getForcedChunks().contains(id)){forced.add(id);save();ChunkPos c=new ChunkPos(id);world().setChunkForced(c.x,c.z,true);}
    }
    private void releaseChunks() {if(world()!=null)for(long id:forced){ChunkPos c=new ChunkPos(id);world().setChunkForced(c.x,c.z,false);}forced.clear();}
    private void teleport(ServerPlayerEntity p,ArenaConfig.Point point) {p.teleport(world(),point.x,point.y,point.z,point.yaw,0);}
    private void capture(ServerPlayerEntity p,PlayerState s) {
        NbtCompound n=new NbtCompound();n.put("Inventory",p.getInventory().writeNbt(new NbtList()));n.putInt("Selected",p.getInventory().selectedSlot);n.putInt("Xp",xp(p));n.putFloat("Health",p.getHealth());n.putInt("Food",p.getHungerManager().getFoodLevel());n.putFloat("Saturation",p.getHungerManager().getSaturationLevel());n.putString("Mode",p.interactionManager.getGameMode().getName());n.putString("Dimension",p.getWorld().getRegistryKey().getValue().toString());n.putDouble("X",p.getX());n.putDouble("Y",p.getY());n.putDouble("Z",p.getZ());n.putFloat("Yaw",p.getYaw());n.putFloat("Pitch",p.getPitch());
        BlockPos spawn=p.getSpawnPointPosition();if(spawn!=null)n.putLong("SpawnPos",spawn.asLong());
        n.putString("SpawnDimension",p.getSpawnPointDimension().getValue().toString());n.putFloat("SpawnAngle",p.getSpawnAngle());n.putBoolean("SpawnForced",p.isSpawnForced());s.snapshot=n.toString();
    }
    private void prepare(ServerPlayerEntity p) {
        String side=partnerTeam(p);if(side==null)return;
        p.setFireTicks(0);p.fallDistance=0;p.changeGameMode(GameMode.ADVENTURE);
        ArenaConfig.Point spawn=config.spawns.get(side);teleport(p,spawn);
        p.setSpawnPoint(world().getRegistryKey(),BlockPos.ofFloored(spawn.vec()),spawn.yaw,true,false);
    }
    private void restore(ServerPlayerEntity p,PlayerState s) {
        if(s==null||s.snapshot.isEmpty()||p.isDead())return;
        try {
            economy.clear(p);
            NbtCompound n=StringNbtReader.parse(s.snapshot);
            p.getInventory().clear();p.getInventory().readNbt(n.getList("Inventory",10));p.getInventory().selectedSlot=n.getInt("Selected");p.getInventory().markDirty();setXp(p,n.getInt("Xp"));p.clearStatusEffects();p.setFireTicks(0);p.fallDistance=0;p.setHealth(Math.max(1,n.getFloat("Health")));p.getHungerManager().setFoodLevel(n.getInt("Food"));p.getHungerManager().setSaturationLevel(n.getFloat("Saturation"));p.changeGameMode(GameMode.byName(n.getString("Mode")));
            ServerWorld old=server.getWorld(RegistryKey.of(RegistryKeys.WORLD,Identifier.of(n.getString("Dimension"))));if(old!=null)p.teleport(old,n.getDouble("X"),n.getDouble("Y"),n.getDouble("Z"),n.getFloat("Yaw"),n.getFloat("Pitch"));
            if(n.contains("SpawnDimension"))p.setSpawnPoint(RegistryKey.of(RegistryKeys.WORLD,Identifier.of(n.getString("SpawnDimension"))),n.contains("SpawnPos")?BlockPos.fromLong(n.getLong("SpawnPos")):null,n.getFloat("SpawnAngle"),n.getBoolean("SpawnForced"),false);
            s.snapshot="";s.playing=false;s.flightUntil=0;
        }catch(Exception e){throw new IllegalStateException("玩家快照恢复失败，已保留恢复数据",e);}
    }
    public static String label(String kind) {return switch(kind){case "outer"->"外塔";case "inner"->"内塔";case "inhibitor"->"召唤水晶";case "nexus"->"主水晶";default->"基地塔";};}
    public static final class PlayerState {
        public String uuid,name,team="blue",snapshot="";
        public int kills,deaths,assists,cannonReady,earned,flightUntil;
        public double xpRemainder;
        public ForgeOption.State forge=new ForgeOption.State();
        public ArenaConfig.Point flightFrom,flightTo;
        public boolean playing;
        public PlayerState() {}
        PlayerState(UUID id,String name){uuid=id.toString();this.name=name;}
    }
    private static final class Recovery {List<PlayerState> players;List<Long> forced;}
    private record PendingShot(UUID from,UUID to,int at,float damage,boolean ranged,double range) {}
    private static final class Relic {ArenaConfig.Point point;UnitEntity unit;int readyAt,burstAt,pickupUntil,respawnUntil;}
}
