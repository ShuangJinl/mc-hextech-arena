package dev.hexarena;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class MinionGrowthTest {
 @Test void minuteStepsReachConfiguredCapAtTwentyMinutes(){
  for(float maximum:new float[]{72,48,144,240}){
   float start=ArenaMath.minionHealth(maximum,0,1.0/3,1200,60);
   assertEquals(maximum/3,start,.0001);assertEquals(start,ArenaMath.minionHealth(maximum,1199,1.0/3,1200,60));
   assertTrue(ArenaMath.minionHealth(maximum,1200,1.0/3,1200,60)>start);
   assertEquals(maximum*2/3,ArenaMath.minionHealth(maximum,12000,1.0/3,1200,60),.0001);
   assertEquals(maximum,ArenaMath.minionHealth(maximum,24000,1.0/3,1200,60));
   assertEquals(maximum,ArenaMath.minionHealth(maximum,240000,1.0/3,1200,60));
  }
 }
 @Test void customDurationAndPartialFinalStep(){
  assertEquals(90,ArenaMath.minionHealth(90,6500,.5,325,60));
  assertEquals(45,ArenaMath.minionHealth(90,-20,.5,325,60));
  assertThrows(IllegalArgumentException.class,()->ArenaMath.minionHealth(90,0,.5,0,60));
 }
}
