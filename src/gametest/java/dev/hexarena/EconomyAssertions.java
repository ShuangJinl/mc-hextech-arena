package dev.hexarena;

import com.hexmayhem.game.*;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.enchantment.*;
import net.minecraft.entity.*;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.*;
import net.minecraft.nbt.NbtOps;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import java.util.*;

final class EconomyAssertions {
    static void run(TestContext ctx,ArenaGame g,ServerPlayerEntity blue,ServerPlayerEntity helper,ServerPlayerEntity red){
        var w=g.world();new ArenaIntegrationTest().lobby(blue,helper,red);g.phase="running";
        for(var p:List.of(blue,helper,red))HexGame.setRole(p,Role.WARRIOR,true);
        var state=g.economy.state(blue);
        ctx.assertEquals(state.gold,1400L,"LoL-scale starting wallet");
        state.gold=0;state.goldRemainder=0;g.ticks=19;g.tick();
        ctx.assertEquals(state.gold,0L,"No income at one second");
        g.ticks=39;g.tick();ctx.assertEquals(state.gold,3L,"Three gold every two seconds");
        g.ticks=79;g.tick();ctx.assertEquals(state.gold,6L,"Three more gold next interval");
        int priorWave=g.wave;
        try {g.server.getCommandManager().getDispatcher().execute("ha wave interval 5",g.server.getCommandSource());}catch(Exception e){throw new RuntimeException(e);}
        ctx.assertEquals(g.nextWaveTick,g.ticks+100,"Live command restarts timer");
        g.ticks=g.nextWaveTick-2;g.tick();ctx.assertEquals(g.wave,priorWave,"No early wave");
        g.tick();ctx.assertEquals(g.wave,priorWave+1,"One wave on new deadline");
        g.setWaveInterval(2);g.ticks=g.nextWaveTick-1;g.tick();ctx.assertEquals(g.wave,priorWave+2,"Second adjustment no burst");
        ctx.assertEquals(g.nextWaveTick,g.ticks+40,"Next wave keeps interval");g.setWaveInterval(90);
        ctx.assertEquals(g.xp(blue),7,"Economy does not enable passive XP (partner starts at level one)");
        UnitEntity caster=null;for(Entity e:w.iterateEntities())if(e instanceof UnitEntity u&&u.team().equals("red")&&u.kind().equals("caster"))caster=u;
        ctx.assertTrue(caster!=null,"Economy test has enemy minion");
        long own=state.gold,assist=g.economy.state(helper).gold;
        g.hit(helper,caster,1);caster.timeUntilRegen=0;g.hit(blue,caster,10000);
        ctx.assertEquals(state.gold-own,14L,"Caster kill grants configured gold");ctx.assertEquals(g.economy.state(helper).gold-assist,6L,"Minion damage assist grants gold");
        own=state.gold;assist=g.economy.state(helper).gold;g.hit(helper,red,1);red.timeUntilRegen=0;g.hit(blue,red,10000);
        ctx.assertEquals(state.gold-own,180L,"Player kill gold");ctx.assertEquals(g.economy.state(helper).gold-assist,90L,"Player assist gold");
        own=state.gold;g.economy.combatDeath(red,blue.getUuid(),Map.of(helper.getUuid(),g.ticks));ctx.assertEquals(state.gold,own,"Duplicate death observation never pays twice");
        red=g.server.getPlayerManager().respawnPlayer(red,false,Entity.RemovalReason.KILLED);HexRespawn.revive(red);
        var fountain=g.config.spawns.get("blue");blue.teleport(w,fountain.x,fountain.y,fountain.z,0,0);
        state.gold=1400;g.ticks+=5;g.economy.buy(blue);String token=state.offer;
        ctx.assertEquals(state.gold,650L,"Buying anvil costs exactly 750");ctx.assertEquals(new HashSet<>(state.choices).size(),3,"Three distinct server-generated choices");state.choices.set(0,"damage");
        g.ticks+=5;g.economy.buy(blue);ctx.assertEquals(state.offer,token,"Reopening paid offer cannot reroll");ctx.assertEquals(state.gold,650L,"Reopen does not charge twice");
        ctx.assertFalse(g.economy.choose(blue,"forged-token",0),"Wrong token rejected");ctx.assertFalse(g.economy.choose(blue,token,3),"Invalid choice rejected");
        blue.teleport(w,fountain.x+11,fountain.y,fountain.z,0,0);ctx.assertFalse(g.economy.choose(blue,token,0),"Cannot choose outside fountain");
        blue.teleport(w,fountain.x+10,fountain.y,fountain.z,0,0);ctx.assertTrue(g.economy.choose(blue,token,0),"Ten-block boundary is included");ctx.assertFalse(g.economy.choose(blue,token,0),"Paid offer can be consumed only once");
        state.gold=749;g.ticks+=5;g.economy.buy(blue);ctx.assertTrue(state.offer.isEmpty(),"Insufficient funds cannot create offer");ctx.assertEquals(state.gold,749L,"Rejected purchase keeps money");
        state.gold=1000000;blue.teleport(w,fountain.x,fountain.y,fountain.z,0,0);
        ItemStack sword=new ItemStack(Items.IRON_SWORD),bow=new ItemStack(Items.BOW),armor=new ItemStack(Items.IRON_CHESTPLATE);
        var registry=w.getRegistryManager().get(RegistryKeys.ENCHANTMENT);EnchantmentHelper.apply(sword,b->b.set(registry.entryOf(Enchantments.SHARPNESS),2));
        blue.getInventory().setStack(0,sword);blue.getInventory().setStack(1,bow);blue.getInventory().selectedSlot=0;blue.equipStack(EquipmentSlot.CHEST,armor);
        double priorDamage=state.damage,priorHealth=state.health,priorSpeed=state.attackSpeed;
        double movementBase=blue.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        var priorEnchant=new LinkedHashMap<>(state.enchantments);
        for(int tier=0;tier<3;tier++)for(ForgeOption option:ForgeOption.values()){
            if(!option.available(tier))continue;
            g.config.economy.silverWeight=tier==0?100:0;g.config.economy.goldWeight=tier==1?100:0;g.config.economy.prismaticWeight=tier==2?100:0;
            g.ticks+=5;long before=state.gold;g.economy.buy(blue);ctx.assertEquals(state.tier,tier,"Configured rarity roll");
            for(String id:state.choices)ctx.assertTrue(ForgeOption.byId(id).available(tier),"Offer pool enforces gold-only enchantments");
            // Force the desired card on the authoritative server to cover all 21 paths.
            state.choices.set(0,option.id);String offer=state.offer;
            ctx.assertTrue(g.economy.choose(blue,offer,0),"Every tier and option can be selected");ctx.assertEquals(state.gold,before-750,"Every purchase has the same cost");
        }
        ctx.assertTrue(Math.abs(state.damage-priorDamage-6)<.001,"Damage upgrades stack additively");
        ctx.assertTrue(Math.abs(state.health-priorHealth-24)<.001,"Health upgrades stack additively");
        ctx.assertTrue(Math.abs(state.attackSpeed-priorSpeed-.6)<.001,"Attack speed upgrades stack additively");
        ctx.assertTrue(Math.abs(state.movementSpeed-.3)<.00001,"All three movement tiers stack five ten fifteen percent");
        ctx.assertTrue(Math.abs(blue.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED)-movementBase*1.3)<.00001,"Native movement attribute increases");
        for(ForgeOption option:ForgeOption.values())if(option.enchantment())ctx.assertEquals(state.level(option)-priorEnchant.getOrDefault(option.id,0),1,"Only gold enchantments add one level");
        ctx.assertEquals(EnchantmentHelper.getLevel(registry.entryOf(Enchantments.SHARPNESS),sword),2+state.level(ForgeOption.SHARPNESS),"Forging preserves existing weapon enchantment");
        ctx.assertEquals(EnchantmentHelper.getLevel(registry.entryOf(Enchantments.POWER),bow),state.level(ForgeOption.POWER),"Power applies to bow in inventory");
        ctx.assertEquals(EnchantmentHelper.getLevel(registry.entryOf(Enchantments.PROTECTION),armor),state.level(ForgeOption.PROTECTION),"Protection applies to worn armor");
        ctx.assertEquals(EnchantmentHelper.getLevel(registry.entryOf(Enchantments.PROJECTILE_PROTECTION),armor),state.level(ForgeOption.PROJECTILE_PROTECTION),"Projectile protection coexists on armor");
        ItemStack passed=sword.copy();ForgeEnchantments.apply(passed,helper,g.economy.state(helper),g.matchId);ctx.assertEquals(EnchantmentHelper.getLevel(registry.entryOf(Enchantments.SHARPNESS),passed),2,"Another player cannot inherit owner's forged enchantment");
        state.enchantments.put("sharpness",300);state.enchantments.put("power",303);g.economy.reapply(blue);
        ctx.assertEquals(EnchantmentHelper.getLevel(registry.entryOf(Enchantments.SHARPNESS),sword),302,"Enchantments exceed vanilla level 255");
        var ops=w.getRegistryManager().getOps(NbtOps.INSTANCE);var encoded=ItemStack.CODEC.encodeStart(ops,sword).getOrThrow();ItemStack decoded=ItemStack.CODEC.parse(ops,encoded).getOrThrow();
        ctx.assertEquals(EnchantmentHelper.getLevel(registry.entryOf(Enchantments.SHARPNESS),decoded),302,"Level above 255 survives actual item NBT codec");
        float forgedDamage=EnchantmentHelper.getDamage(w,sword,red,w.getDamageSources().playerAttack(blue),1);ctx.assertTrue(forgedDamage>100,"High sharpness affects real damage calculations");
        ctx.assertTrue(Enchantment.getName(registry.entryOf(Enchantments.SHARPNESS),302).getString().contains("302"),"High enchantment level has readable numeric tooltip");
        var replacement=new ItemStack(Items.BOW);blue.getInventory().setStack(1,replacement);g.economy.reapply(blue);ctx.assertEquals(EnchantmentHelper.getLevel(registry.entryOf(Enchantments.POWER),replacement),303,"Replacement equipment receives permanent bonus");
        state.enchantments.put("protection",30);g.economy.reapply(blue);blue.setHealth(blue.getMaxHealth());blue.timeUntilRegen=0;float hp=blue.getHealth();g.hit(red,blue,10);float first=hp-blue.getHealth();
        state.enchantments.put("protection",60);g.economy.reapply(blue);blue.setHealth(blue.getMaxHealth());blue.timeUntilRegen=0;hp=blue.getHealth();g.hit(red,blue,10);float second=hp-blue.getHealth();
        ctx.assertTrue(first>0&&second>0&&second<first,"Protection continues improving beyond vanilla reduction cap");
        // Real projectile impact must ignore native armor, forged protection and Resistance V.
        UnitEntity turret=null,creep=null;
        for(Entity e:w.iterateEntities())if(e instanceof UnitEntity u&&u.isAlive()){
            if(u.tower()&&u.team().equals("red"))turret=u;
            if(u.minion()&&u.team().equals("blue"))creep=u;
        }
        ctx.assertTrue(turret!=null&&creep!=null,"True damage test has real tower and minion");
        blue.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.RESISTANCE,200,4));
        blue.getAttributeInstance(EntityAttributes.GENERIC_ARMOR).setBaseValue(30);
        blue.setHealth(blue.getMaxHealth());blue.timeUntilRegen=0;float beforeTrue=blue.getHealth();
        BoltEntity towerBolt=new BoltEntity(HexArena.BOLT,w);towerBolt.setup(turret,blue,blue.getMaxHealth()*.2f,1000);towerBolt.tick();
        ctx.assertTrue(Math.abs(beforeTrue-blue.getHealth()-blue.getMaxHealth()*.2f)<.001,"Tower projectile deals true damage through armor protection and Resistance V");
        blue.removeStatusEffect(net.minecraft.entity.effect.StatusEffects.RESISTANCE);blue.getAttributeInstance(EntityAttributes.GENERIC_ARMOR).setBaseValue(0);
        creep.getAttributeInstance(EntityAttributes.GENERIC_ARMOR).setBaseValue(30);
        creep.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.RESISTANCE,200,4));
        creep.setHealth(creep.getMaxHealth());creep.timeUntilRegen=0;float creepBefore=creep.getHealth();
        BoltEntity creepBolt=new BoltEntity(HexArena.BOLT,w);creepBolt.setup(turret,creep,creep.getMaxHealth()*.2f,1000);creepBolt.tick();
        ctx.assertTrue(Math.abs(creepBefore-creep.getHealth()-creep.getMaxHealth()*.2f)<.001,"Tower projectile also deals true damage to armored resistant minions");
        creep.removeStatusEffect(net.minecraft.entity.effect.StatusEffects.RESISTANCE);
        state.health=2048;state.damage=3000;state.attackSpeed=2000;g.economy.reapply(blue);
        ctx.assertTrue(blue.getMaxHealth()>1024&&blue.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE)>2048&&blue.getAttributeValue(EntityAttributes.GENERIC_ATTACK_SPEED)>1024,"Attribute purchases have no vanilla attribute cap");
        ctx.assertEquals(state.scaleBonus,.5,"Prismatic health increases scale by fifty percent");
        ctx.assertTrue(Math.abs(blue.getAttributeValue(EntityAttributes.GENERIC_SCALE)-1.2)<.001,"Native scale applies to model and dimensions");
        g.ticks+=5;g.economy.buy(blue);state.choices.set(0,"health");ctx.assertTrue(g.economy.choose(blue,state.offer,0),"Second prismatic health purchase");
        ctx.assertEquals(state.scaleBonus,1.0,"Repeated prismatic health adds another fifty percentage points");
        ctx.assertTrue(Math.abs(blue.getAttributeValue(EntityAttributes.GENERIC_SCALE)-1.6)<.001,"Repeated purchase makes native scale two");
        g.ticks+=5;g.economy.buy(blue);state.choices.set(0,"movement");ctx.assertTrue(g.economy.choose(blue,state.offer,0),"Second prismatic movement purchase");
        ctx.assertEquals(state.scaleShrinks,2,"Prismatic movement shrinks on every purchase");
        ctx.assertTrue(Math.abs(blue.getAttributeValue(EntityAttributes.GENERIC_SCALE)-1.28)<.001,"Enlarge and two shrink purchases combine");
        double forgedMovement=blue.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        float max=blue.getMaxHealth();HexGame.refreshAttributes(blue,false);ctx.assertEquals(blue.getMaxHealth(),max,"Partner attribute refresh preserves forging");
        g.save();var copy=ArenaGame.JSON.fromJson(ArenaGame.JSON.toJson(g.players.get(blue.getUuid())),ArenaGame.PlayerState.class);ctx.assertEquals(copy.forge.gold,state.gold,"Wallet persists with player recovery data");ctx.assertEquals(copy.forge.level(ForgeOption.SHARPNESS),300,"Forging counters persist");
        long beforeDeath=state.gold;blue.timeUntilRegen=0;g.hit(red,blue,10000000);ctx.assertTrue(blue.isDead(),"Forged player can still die");
        blue=g.server.getPlayerManager().respawnPlayer(blue,false,Entity.RemovalReason.KILLED);HexRespawn.revive(blue);
        ctx.assertEquals(g.economy.state(blue).gold,beforeDeath,"Death does not remove money");ctx.assertEquals(blue.getMaxHealth(),max,"Respawn restores full forged max health");
        ctx.assertTrue(Math.abs(blue.getAttributeValue(EntityAttributes.GENERIC_SCALE)-1.28)<.001,"Respawn retains scale");
        ctx.assertEquals(EnchantmentHelper.getLevel(registry.entryOf(Enchantments.SHARPNESS),blue.getInventory().getStack(0)),302,"Respawn retains enchantment levels");
        ctx.assertEquals(blue.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED),forgedMovement,"Respawn retains movement bonus");
        g.onJoin(blue);ctx.assertEquals(g.economy.state(blue).gold,beforeDeath,"Reconnect hook preserves wallet");
        g.stop();ctx.assertEquals(blue.getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED),movementBase,"End removes movement bonus");ctx.assertEquals(blue.getAttributeValue(EntityAttributes.GENERIC_SCALE),1.0,"End restores native size");ctx.assertEquals(blue.getMaxHealth(),20f,"End removes forged attributes");ctx.assertEquals(blue.getInventory().count(Items.DIAMOND),3,"End restores original inventory");
        new ArenaIntegrationTest().lobby(blue,helper,red);ctx.assertTrue(g.economy.state(blue).enchantments.isEmpty()&&g.economy.state(blue).damage==0,"New match resets forging");ctx.assertEquals(g.economy.state(blue).gold,1400L,"New match resets wallet");g.stop();
        System.out.println("ARENA_MOVEMENT_OK tiers=5/10/15 prismaticShrink=0.8 stack=true respawn=true cleanup=true");
        System.out.println("ARENA_ECONOMY_OK kills assists passiveGold fountain purchase tokens tiers nativeEnchantsAbove255 nativeDamage protectionBeyondCap respawn persistence cleanup");
    }
}
