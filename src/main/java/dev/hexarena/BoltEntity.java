package dev.hexarena;

import net.minecraft.entity.*;
import net.minecraft.entity.data.*;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;
import java.util.UUID;

public class BoltEntity extends Entity implements GeoEntity {
    private static final TrackedData<String> ASSET=DataTracker.registerData(BoltEntity.class,TrackedDataHandlerRegistry.STRING);
    public UUID source,target;
    private Entity owner;
    public String matchId="";
    public float amount;
    public double speed=1;
    private final AnimatableInstanceCache cache=GeckoLibUtil.createInstanceCache(this);
    public BoltEntity(EntityType<?> type,World world) {super(type,world);setNoGravity(true);}
    @Override protected void initDataTracker(DataTracker.Builder b) {b.add(ASSET,"orb_caster_blue");}
    public String asset() {return dataTracker.get(ASSET);}
    public void setup(UnitEntity from,LivingEntity to,float damage,double velocity) {
        source=from.getUuid();owner=from;target=to.getUuid();amount=damage;speed=velocity;matchId=from.matchId;
        dataTracker.set(ASSET,"orb_"+(from.tower()?"turret":"caster")+"_"+from.team());
        setPosition(from.getX(),from.getY()+Math.min(from.getHeight()*0.7,4),from.getZ());
    }
    @Override public void tick() {
        super.tick();
        if(getWorld().isClient) return;
        ArenaGame g=HexArena.game(getServer());
        if(g==null||!g.running()||!g.matchId.equals(matchId)||age>200) {discard();return;}
        ServerWorld w=(ServerWorld)getWorld();Entity victim=w.getEntity(target);
        if(!(victim instanceof LivingEntity living)||!g.targetable(living)) {discard();return;}
        Vec3d delta=living.getPos().add(0,Math.min(1,living.getHeight()*0.5),0).subtract(getPos());
        if(delta.length()<=speed) {
            if(owner==null)owner=w.getEntity(source);
            // Resolve an already-fired shot even when its turret/minion has died.
            if(owner!=null) g.hit(owner,living,amount);
            discard();return;
        }
        Vec3d motion=delta.normalize().multiply(speed);setVelocity(motion);setPosition(getPos().add(motion));
    }
    @Override protected void writeCustomDataToNbt(NbtCompound n) {if(source!=null)n.putUuid("Source",source);if(target!=null)n.putUuid("Target",target);n.putFloat("Amount",amount);n.putDouble("Speed",speed);n.putString("Asset",asset());n.putString("Match",matchId);}
    @Override protected void readCustomDataFromNbt(NbtCompound n) {if(n.containsUuid("Source"))source=n.getUuid("Source");if(n.containsUuid("Target"))target=n.getUuid("Target");amount=n.getFloat("Amount");speed=n.getDouble("Speed");dataTracker.set(ASSET,n.getString("Asset"));matchId=n.getString("Match");}
    @Override public AnimatableInstanceCache getAnimatableInstanceCache() {return cache;}
    @Override public void registerControllers(AnimatableManager.ControllerRegistrar r) {}
}
