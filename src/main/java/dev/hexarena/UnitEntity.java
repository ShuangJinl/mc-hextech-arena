package dev.hexarena;

import net.minecraft.entity.*;
import net.minecraft.entity.attribute.*;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.*;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.*;
import software.bernie.geckolib.util.GeckoLibUtil;

public class UnitEntity extends PathAwareEntity implements GeoEntity {
    private static final TrackedData<String> KIND = DataTracker.registerData(UnitEntity.class,TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<String> TEAM = DataTracker.registerData(UnitEntity.class,TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<Float> SCALE = DataTracker.registerData(UnitEntity.class,TrackedDataHandlerRegistry.FLOAT);
    public String buildingId="", matchId="";
    public int pathIndex, nextAttackTick, ramp, rampTick;
    public java.util.UUID targetId,forcedTargetId;
    public int utilityUntil;
    private static final TrackedData<String> UTILITY = DataTracker.registerData(UnitEntity.class,TrackedDataHandlerRegistry.STRING);
    private final AnimatableInstanceCache cache=GeckoLibUtil.createInstanceCache(this);
    public UnitEntity(EntityType<? extends PathAwareEntity> type,World world) {super(type,world);setPersistent();}
    public static DefaultAttributeContainer.Builder attributes() { return createMobAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH,20).add(EntityAttributes.GENERIC_MOVEMENT_SPEED,0.26).add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE,1).add(EntityAttributes.GENERIC_FOLLOW_RANGE,32); }
    @Override protected void initDataTracker(DataTracker.Builder b) {super.initDataTracker(b);b.add(KIND,"melee");b.add(TEAM,"blue");b.add(SCALE,1f);b.add(UTILITY,"idle");}
    @Override protected void initGoals() {}
    public String utilityState(){return dataTracker.get(UTILITY);}
    public void setUtilityState(String state){dataTracker.set(UTILITY,state);}
    public String kind() {return dataTracker.get(KIND);}
    public String team() {return dataTracker.get(TEAM);}
    public float scale() {return dataTracker.get(SCALE);}
    public boolean minion() {return java.util.List.of("melee","caster","siege","super").contains(kind());}
    public boolean tower() {return java.util.List.of("outer","inner","nexus_tower_left","nexus_tower_right").contains(kind());}
    public boolean structure() {return !minion();}
    public String asset() {return switch(kind()) {case "melee","caster","siege","super" -> "minion_"+kind()+"_"+team();case "inhibitor","nexus" -> kind()+"_"+team();case "relic"->"health_relic";case "cannon"->"hextech_cannon";default->"turret_"+team();};}
    public void configure(String kind,String team,float hp,float scale,String match) {
        dataTracker.set(KIND,kind);dataTracker.set(TEAM,team);dataTracker.set(SCALE,scale);matchId=match;
        getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(hp);setHealth(hp);
        String label=switch(kind){case "melee"->"近战小兵";case "caster"->"法师小兵";case "siege"->"炮车小兵";case "super"->"超级小兵";case "outer"->"外防御塔";case "inner"->"内防御塔";case "nexus_tower_left"->"基地左防御塔";case "nexus_tower_right"->"基地右防御塔";case "inhibitor"->"召唤水晶";case "nexus"->"主水晶";case "relic"->"治疗血包";case "cannon"->"传送大炮";default->"单位";};
        boolean neutral=kind.equals("relic");
        setCustomName(net.minecraft.text.Text.literal((neutral?"":team.equals("blue")?"蓝方 · ":"红方 · ")+label).formatted(neutral?net.minecraft.util.Formatting.GREEN:team.equals("blue")?net.minecraft.util.Formatting.AQUA:net.minecraft.util.Formatting.RED));
        setCustomNameVisible(true);
        setNoGravity(structure());calculateDimensions();
    }
    @Override protected EntityDimensions getBaseDimensions(EntityPose pose) {
        if(dataTracker==null) return super.getBaseDimensions(pose);
        float s=scale();
        return switch(kind()) {case "outer","inner","nexus_tower_left","nexus_tower_right"->EntityDimensions.fixed(2.4f*s,6f*s);case "nexus"->EntityDimensions.fixed(4*s,5*s);case "inhibitor"->EntityDimensions.fixed(2.2f*s,2.8f*s);case "cannon"->EntityDimensions.fixed(2*s,2.5f*s);case "relic"->EntityDimensions.fixed(0.8f*s,1.2f*s);case "siege","super"->EntityDimensions.fixed(0.95f*s,1.6f*s);default->EntityDimensions.fixed(0.6f*s,1.4f*s);};
    }
    @Override public void onTrackedDataSet(TrackedData<?> data) {super.onTrackedDataSet(data);if(data==KIND||data==SCALE)calculateDimensions();}
    @Override public boolean damage(DamageSource source,float amount) {
        if(getWorld().isClient) return false;
        ArenaGame g=HexArena.game(getServer());
        if(g==null||!g.activeUnit(this)||kind().equals("relic")||kind().equals("cannon")) return false;
        if(structure()) {
            if(!g.buildingVulnerable(buildingId)) return false;
            if(tower()&&!g.enemyMinionNear(this)) amount*=g.config.rules.noMinionDamageMultiplier;
        }
        return super.damage(source,amount);
    }
    @Override public void tick() {super.tick();if(!getWorld().isClient&&structure()) {setVelocity(0,0,0);getNavigation().stop();if(kind().equals("cannon")&&utilityState().equals("fire")&&age>=utilityUntil)setUtilityState("idle");}}
    @Override public boolean cannotDespawn() {return true;}
    @Override public boolean canImmediatelyDespawn(double distanceSquared) {return false;}
    @Override public boolean isCollidable() {return false;}
    @Override public boolean collidesWith(Entity other) {return false;}
    @Override public boolean isPushable() {return false;}
    @Override public void pushAwayFrom(Entity other) {}
    @Override protected void dropLoot(DamageSource source,boolean causedByPlayer) {}
    @Override protected void dropXp(Entity attacker) {}
    @Override public void writeCustomDataToNbt(NbtCompound n) {super.writeCustomDataToNbt(n);n.putString("ArenaKind",kind());n.putString("ArenaTeam",team());n.putFloat("ArenaScale",scale());n.putString("ArenaBuilding",buildingId);n.putString("ArenaMatch",matchId);n.putInt("ArenaPath",pathIndex);}
    @Override public void readCustomDataFromNbt(NbtCompound n) {super.readCustomDataFromNbt(n);dataTracker.set(KIND,n.getString("ArenaKind"));dataTracker.set(TEAM,n.getString("ArenaTeam"));dataTracker.set(SCALE,n.getFloat("ArenaScale"));buildingId=n.getString("ArenaBuilding");matchId=n.getString("ArenaMatch");pathIndex=n.getInt("ArenaPath");setNoGravity(structure());calculateDimensions();}
    @Override public AnimatableInstanceCache getAnimatableInstanceCache() {return cache;}
    @Override public void registerControllers(AnimatableManager.ControllerRegistrar r) {
        r.add(new AnimationController<>(this,"main",0,state->{
            if(kind().equals("relic")||kind().equals("cannon")) {
                String phase=utilityState();String animation="animation."+asset()+"."+phase;
                RawAnimation raw=RawAnimation.begin();
                if(phase.equals("idle")||phase.equals("cooldown"))raw.thenLoop(animation);
                else raw.thenPlayAndHold(animation);
                state.setAnimation(raw);return PlayState.CONTINUE;
            }
            if(isDead()) {state.setAnimation(RawAnimation.begin().thenPlay("death"));return PlayState.CONTINUE;}
            if(state.isMoving()&&minion()) {state.setAnimation(RawAnimation.begin().thenLoop("walk"));return PlayState.CONTINUE;}
            if(structure()) {state.setAnimation(RawAnimation.begin().thenLoop("idle"));return PlayState.CONTINUE;}
            return PlayState.STOP;
        }).triggerableAnim("attack",RawAnimation.begin().thenPlay("attack"))
          .setParticleKeyframeHandler(event->{
              if(!getWorld().isClient)return;
              var particle=switch(event.getKeyframeData().getEffect()) {
                  case "heal_burst"->net.minecraft.particle.ParticleTypes.HEART;
                  case "respawn_sparkle"->net.minecraft.particle.ParticleTypes.HAPPY_VILLAGER;
                  case "muzzle_blast"->net.minecraft.particle.ParticleTypes.FLASH;
                  case "smoke_ring"->net.minecraft.particle.ParticleTypes.SMOKE;
                  default->net.minecraft.particle.ParticleTypes.END_ROD;
              };
              for(int i=0;i<8;i++)getWorld().addParticle(particle,getX()+(random.nextDouble()-.5)*scale(),getY()+(kind().equals("cannon")?2:1)*scale(),getZ()+(random.nextDouble()-.5)*scale(),(random.nextDouble()-.5)*.1,.06,(random.nextDouble()-.5)*.1);
          }));
    }
}
