package dev.hexarena;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.enchantment.*;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.*;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.registry.tag.DamageTypeTags;

/** Recalculate from a saved baseline, never add the same bonus twice. */
public final class ForgeEnchantments {
    private static final String KEY="hexarena_forge";
    public static RegistryKey<Enchantment> key(ForgeOption option){return switch(option){case POWER->Enchantments.POWER;case SHARPNESS->Enchantments.SHARPNESS;case PROTECTION->Enchantments.PROTECTION;case PROJECTILE_PROTECTION->Enchantments.PROJECTILE_PROTECTION;default->throw new IllegalArgumentException();};}
    private static RegistryEntry.Reference<Enchantment> entry(World world,ForgeOption option){return world.getRegistryManager().get(RegistryKeys.ENCHANTMENT).entryOf(key(option));}
    private static NbtCompound tag(ItemStack stack){return stack.getOrDefault(DataComponentTypes.CUSTOM_DATA,NbtComponent.DEFAULT).copyNbt().getCompound(KEY);}
    public static String match(ItemStack stack){return tag(stack).getString("match");}
    public static void applyInventory(ServerPlayerEntity player,ForgeOption.State state,String match){
        for(int i=0;i<player.getInventory().size();i++)apply(player.getInventory().getStack(i),player,state,match);
    }
    public static void apply(ItemStack stack,ServerPlayerEntity player,ForgeOption.State state,String match){
        if(stack.isEmpty())return;NbtCompound previous=tag(stack);
        if(!previous.isEmpty()&&(!previous.getString("owner").equals(player.getUuidAsString())||!previous.getString("match").equals(match))){strip(stack,player.getWorld());previous=new NbtCompound();}
        NbtCompound data=previous.isEmpty()?new NbtCompound():previous.copy();boolean changed=false,any=false;
        for(ForgeOption option:ForgeOption.values())if(option.enchantment()){
            var enchantment=entry(player.getWorld(),option);
            int bonus=enchantment.value().isAcceptableItem(stack)?state.level(option):0;
            if(bonus==0&&!data.contains(option.id))continue;
            any=true;int current=EnchantmentHelper.getLevel(enchantment,stack);
            int base=data.contains(option.id)?data.getInt(option.id):current;
            int wanted=Math.addExact(base,bonus);
            if(current!=wanted){EnchantmentHelper.apply(stack,b->b.set(enchantment,wanted));changed=true;}
            if(!data.contains(option.id)){data.putInt(option.id,base);changed=true;}
        }
        if(any&&(changed||previous.isEmpty())){
            data.putString("owner",player.getUuidAsString());data.putString("match",match);
            NbtCompound root=stack.getOrDefault(DataComponentTypes.CUSTOM_DATA,NbtComponent.DEFAULT).copyNbt();root.put(KEY,data);stack.set(DataComponentTypes.CUSTOM_DATA,NbtComponent.of(root));player.getInventory().markDirty();
        }
    }
    public static void strip(ItemStack stack,World world){
        NbtCompound data=tag(stack);if(data.isEmpty())return;
        for(ForgeOption option:ForgeOption.values())if(option.enchantment()&&data.contains(option.id)){
            var enchantment=entry(world,option);int base=data.getInt(option.id);EnchantmentHelper.apply(stack,b->b.set(enchantment,base));
        }
        NbtCompound root=stack.getOrDefault(DataComponentTypes.CUSTOM_DATA,NbtComponent.DEFAULT).copyNbt();root.remove(KEY);
        if(root.isEmpty())stack.remove(DataComponentTypes.CUSTOM_DATA);else stack.set(DataComponentTypes.CUSTOM_DATA,NbtComponent.of(root));
    }
    public static void stripInventory(ServerPlayerEntity p){for(int i=0;i<p.getInventory().size();i++)strip(p.getInventory().getStack(i),p.getWorld());}
    public static float extendProtection(ServerPlayerEntity player,DamageSource source,float reduced){
        ArenaGame game=HexArena.game(player.getServer());if(game==null||!game.engaged()||!game.players.containsKey(player.getUuid())||!game.players.get(player.getUuid()).playing||source.isIn(DamageTypeTags.BYPASSES_ENCHANTMENTS)||source.isIn(DamageTypeTags.BYPASSES_EFFECTS))return reduced;
        boolean forged=false;
        for(ItemStack stack:player.getArmorItems()){
            NbtCompound data=tag(stack);
            if(data.getString("owner").equals(player.getUuidAsString())&&data.getString("match").equals(game.matchId)&&(data.contains("protection")||data.contains("projectile_protection"))){forged=true;break;}
        }
        if(!forged)return reduced;
        float epf=EnchantmentHelper.getProtectionAmount(player.getServerWorld(),player,source);
        // Keep vanilla through 80% reduction, then continue with diminishing returns.
        return epf>20?(float)(reduced/(1+0.04*(epf-20))):reduced;
    }
}
