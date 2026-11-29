package dev.hexarena;
import org.junit.jupiter.api.Test;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;
class ForgePoolTest {
 @Test void enchantmentsAreGoldOnly(){
  for(int tier=0;tier<3;tier++){
   final int current=tier;
   assertEquals(tier==1?8:4,Arrays.stream(ForgeOption.values()).filter(o->o.available(current)).count());
   for(ForgeOption option:ForgeOption.values())if(option.enchantment()){
    assertEquals(tier==1,option.available(tier));
    assertTrue(option.description(new ArenaConfig.Economy(),tier).contains("+1"));
   }
  }
 }
 @Test void movementAndSizeCombineAcrossPurchases(){
  for(int tier=0;tier<3;tier++)assertTrue(ForgeOption.MOVEMENT.available(tier));
  assertFalse(ForgeOption.MOVEMENT.enchantment());assertTrue(ForgeOption.MOVEMENT.description(new ArenaConfig.Economy(),2).contains("20%"));
  ForgeOption.State s=new ForgeOption.State();s.scaleBonus=.5;s.scaleShrinks=1;assertEquals(1.2,s.scaleMultiplier(),.0001);
  s.scaleShrinks=2;assertEquals(.96,s.scaleMultiplier(),.0001);
 }
 @Test void prismaticHealthAdvertisesSize(){
  assertTrue(ForgeOption.HEALTH.description(new ArenaConfig.Economy(),2).contains("50%"));
  assertFalse(ForgeOption.HEALTH.description(new ArenaConfig.Economy(),1).contains("50%"));
 }
}
