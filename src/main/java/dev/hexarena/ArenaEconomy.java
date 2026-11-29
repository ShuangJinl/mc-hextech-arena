package dev.hexarena;

import com.hexmayhem.game.HexGame;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.*;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import java.util.*;

/** Server-only wallet, atomic offers and single-match permanent upgrades. */
public final class ArenaEconomy {
    private final ArenaGame game;
    private final Map<UUID,Integer> lastRequest=new HashMap<>();
    private final Set<UUID> paidDeaths=new HashSet<>();
    public ArenaEconomy(ArenaGame game){this.game=game;}
    public ForgeOption.State state(ServerPlayerEntity p){var s=game.players.get(p.getUuid());return s==null?null:s.forge;}
    public void beginMatch(){lastRequest.clear();paidDeaths.clear();}
    public void start(ServerPlayerEntity p){var s=game.players.get(p.getUuid());s.forge=new ForgeOption.State();s.forge.gold=game.config.economy.startGold;lastRequest.remove(p.getUuid());}
    public boolean inFountain(ServerPlayerEntity p){
        if(!game.targetable(p))return false;
        var spawn=game.config.spawns.get(game.team(p));
        return spawn!=null&&p.squaredDistanceTo(spawn.vec())<=game.config.economy.fountainRadius*game.config.economy.fountainRadius;
    }
    private boolean participant(ServerPlayerEntity p){var s=game.players.get(p.getUuid());return s!=null&&s.playing&&game.engaged();}
    public void credit(UUID id,double amount){
        var p=game.server.getPlayerManager().getPlayer(id);if(p==null||!participant(p)||!Double.isFinite(amount)||amount<=0)return;
        ForgeOption.State s=state(p);double value=amount+s.goldRemainder;long whole=(long)Math.floor(value+1e-9);
        s.goldRemainder=Math.max(0,value-whole);s.gold=Math.addExact(s.gold,whole);
    }
    public void tick(){
        for(ServerPlayerEntity p:game.combatPlayers()){
            reapply(p);
            if(game.ticks%(game.config.economy.passiveGoldEverySeconds*20)==0)credit(p.getUuid(),game.config.economy.passiveGoldPerSecond*game.config.economy.passiveGoldEverySeconds);
            if(game.ticks%20==0)sync(p,false);
        }
    }
    public void reapply(ServerPlayerEntity p){
        ForgeOption.State s=state(p);if(s==null||!participant(p))return;
        modifier(p,EntityAttributes.GENERIC_ATTACK_DAMAGE,"forge_damage",s.damage,EntityAttributeModifier.Operation.ADD_VALUE);
        modifier(p,EntityAttributes.GENERIC_MAX_HEALTH,"forge_health",s.health,EntityAttributeModifier.Operation.ADD_VALUE);
        modifier(p,EntityAttributes.GENERIC_ATTACK_SPEED,"forge_speed",s.attackSpeed,EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        modifier(p,EntityAttributes.GENERIC_SCALE,"forge_scale",s.scaleMultiplier()-1,EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        modifier(p,EntityAttributes.GENERIC_MOVEMENT_SPEED,"forge_movement",s.movementSpeed,EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        ForgeEnchantments.applyInventory(p,s,game.matchId);
    }
    private void modifier(ServerPlayerEntity p,net.minecraft.registry.entry.RegistryEntry<EntityAttribute> attribute,String key,double value,EntityAttributeModifier.Operation operation){
        var instance=p.getAttributeInstance(attribute);if(instance==null)return;Identifier id=Identifier.of("hexarena",key);
        var old=instance.getModifier(id);
        if(value==0){if(old!=null)instance.removeModifier(id);return;}
        if(old==null||old.value()!=value){instance.removeModifier(id);instance.addTemporaryModifier(new EntityAttributeModifier(id,value,operation));}
    }
    public void buy(ServerPlayerEntity p){
        if(!game.running()||!inFountain(p)){message(p,"仅能在存活时，于己方泉水 10 格范围内锻体");return;}
        if(HexGame.data(p).role()==null){message(p,"请先选择职业，再进行锻体");return;}
        ForgeOption.State s=state(p);
        if(game.ticks-lastRequest.getOrDefault(p.getUuid(),-100)<5)return;
        lastRequest.put(p.getUuid(),game.ticks);
        if(!s.offer.isEmpty()){sync(p,true);return;}
        long price=game.config.economy.forgeCost;
        if(s.gold<price){message(p,"金币不足，无法购买：需要 "+price+"，当前 "+s.gold);sync(p,false);return;}
        int roll=p.getRandom().nextInt(game.config.economy.silverWeight+game.config.economy.goldWeight+game.config.economy.prismaticWeight);
        int tier=roll<game.config.economy.silverWeight?0:roll<game.config.economy.silverWeight+game.config.economy.goldWeight?1:2;
        List<ForgeOption> options=new ArrayList<>(Arrays.stream(ForgeOption.values()).filter(o->o.available(tier)).toList());
        Collections.shuffle(options,new Random(p.getRandom().nextLong()));
        s.gold-=price;s.paidCost=price;s.offer=UUID.randomUUID().toString();s.tier=tier;s.choices=new ArrayList<>(options.subList(0,3).stream().map(o->o.id).toList());s.purchases++;
        game.save();sync(p,true);
    }
    public boolean choose(ServerPlayerEntity p,String offer,int index){
        ForgeOption.State s=state(p);
        if(s==null||s.offer.isEmpty()||!s.offer.equals(offer)||index<0||index>=s.choices.size())return false;
        if(!game.running()||!inFountain(p)){message(p,"请回到己方泉水，再完成已购买的锻体选择");sync(p,false);return false;}
        ForgeOption option=ForgeOption.byId(s.choices.get(index));float oldMax=p.getMaxHealth();
        if(!option.available(s.tier))return false;
        switch(option){
            case DAMAGE->s.damage+=game.config.economy.damage[s.tier];
            case HEALTH->{s.health+=game.config.economy.health[s.tier];if(s.tier==2)s.scaleBonus+=0.5;}
            case MOVEMENT->{s.movementSpeed+=game.config.economy.movementSpeed[s.tier];if(s.tier==2)s.scaleShrinks=Math.addExact(s.scaleShrinks,1);}
            case SPEED->s.attackSpeed+=game.config.economy.attackSpeed[s.tier];
            default->s.enchantments.put(option.id,Math.addExact(s.level(option),1));
        }
        String description=option.description(game.config.economy,s.tier);
        s.offer="";s.choices.clear();reapply(p);
        if(p.getMaxHealth()>oldMax)p.heal(p.getMaxHealth()-oldMax);
        game.save();sync(p,false);message(p,"锻体成功："+description+"；剩余金币 "+s.gold);return true;
    }
    public void combatDeath(LivingEntity victim,UUID killer,Map<UUID,Integer> contributors){
        if(!game.running()||!(victim instanceof ServerPlayerEntity)&&!(victim instanceof UnitEntity u&&u.minion()))return;
        if(!paidDeaths.add(victim.getUuid()))return;
        ArenaConfig.Economy rules=game.config.economy;
        boolean player=victim instanceof ServerPlayerEntity;
        double kill=player?rules.playerKillGold:switch(((UnitEntity)victim).kind()){case "caster"->rules.casterGold;case "siege"->rules.siegeGold;case "super"->rules.superGold;default->rules.meleeGold;};
        if(killer!=null)reward(killer,kill,player?"击杀玩家":"击杀小兵");
        if(contributors!=null)for(var entry:contributors.entrySet()){
            if(entry.getKey().equals(killer)||game.ticks-entry.getValue()>game.config.rules.assistWindowSeconds*20)continue;
            var helper=game.server.getPlayerManager().getPlayer(entry.getKey());
            if(helper!=null&&game.enemy(helper,victim))reward(helper.getUuid(),player?rules.playerAssistGold:rules.minionAssistGold,"助攻");
        }
        for(var p:game.combatPlayers())sync(p,false);
    }
    public void respawn(ServerPlayerEntity p){paidDeaths.remove(p.getUuid());reapply(p);sync(p,false);}
    public void sync(ServerPlayerEntity p,boolean open){ArenaNetworking.sync(game,p,open);}
    public void clear(ServerPlayerEntity p){
        for(var attribute:List.of(EntityAttributes.GENERIC_ATTACK_DAMAGE,EntityAttributes.GENERIC_MAX_HEALTH,EntityAttributes.GENERIC_ATTACK_SPEED,EntityAttributes.GENERIC_SCALE,EntityAttributes.GENERIC_MOVEMENT_SPEED)){
            var instance=p.getAttributeInstance(attribute);if(instance==null)continue;
            for(String key:List.of("forge_damage","forge_health","forge_speed","forge_scale","forge_movement"))instance.removeModifier(Identifier.of("hexarena",key));
        }
        ForgeEnchantments.stripInventory(p);ArenaNetworking.close(p);
    }
    public void cleanDropped(){for(var world:game.server.getWorlds())for(Entity e:world.iterateEntities())if(e instanceof ItemEntity item&&(!game.engaged()||!ForgeEnchantments.match(item.getStack()).equals(game.matchId)))ForgeEnchantments.strip(item.getStack(),world);}
    private void message(ServerPlayerEntity p,String text){p.sendMessage(Text.literal(text),true);}
    private void reward(UUID id,double amount,String reason){credit(id,amount);var p=game.server.getPlayerManager().getPlayer(id);if(p!=null&&participant(p))message(p,reason+" +"+(long)amount+" 金币｜余额 "+state(p).gold);}
}
