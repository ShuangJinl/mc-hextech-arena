package dev.hexarena;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ArenaMathTest {
    @Test void vanillaExperienceBoundaries() {
        assertEquals(0,ArenaMath.xpAtLevel(0));assertEquals(352,ArenaMath.xpAtLevel(16));assertEquals(394,ArenaMath.xpAtLevel(17));assertEquals(1395,ArenaMath.xpAtLevel(30));assertEquals(1507,ArenaMath.xpAtLevel(31));assertEquals(1628,ArenaMath.xpAtLevel(32));
        for(int level=0;level<1000;level++)assertEquals(ArenaMath.xpToNext(level),ArenaMath.xpAtLevel(level+1)-ArenaMath.xpAtLevel(level));
    }
    @Test void consumptionUsesPointsWithoutOverdraft() {assertEquals(332,ArenaMath.spend(352,20));assertThrows(IllegalArgumentException.class,()->ArenaMath.spend(10,11));assertThrows(IllegalArgumentException.class,()->ArenaMath.spend(10,-1));}
    @Test void towerRampHasCapAndMappingUsesVanillaHealth() {assertEquals(3,ArenaMath.mapDamage(150,0.02));assertEquals(3,ArenaMath.towerDamage(3,0,0.4,1.2));assertEquals(6.6,ArenaMath.towerDamage(3,20,0.4,1.2),0.001);assertEquals(0,ArenaMath.mapDamage(Double.NaN,0.02));}
    @Test void allXpSourcesShareOneFractionalBalance() {
        int total=0;double remainder=0;
        for(int base:new int[]{12,4,40,15,2}){var grant=ArenaMath.scaleXp(base,0.1,remainder);total+=grant.points();remainder=grant.remainder();}
        assertEquals(7,total);assertEquals(0.3,remainder,0.000001);
    }
    @Test void smallPassiveRewardsDoNotDisappear() {
        int total=0;double remainder=0;
        for(int i=0;i<5;i++){var grant=ArenaMath.scaleXp(2,0.1,remainder);total+=grant.points();remainder=grant.remainder();}
        assertEquals(1,total);assertEquals(0,remainder);
    }
    @Test void liveRateChangesPreserveExistingFractionsAndZeroDisablesRewards() {
        var before=ArenaMath.scaleXp(4,0.1,0);
        var paused=ArenaMath.scaleXp(40,0,before.remainder());
        assertEquals(0,paused.points());assertEquals(0.4,paused.remainder());
        var after=ArenaMath.scaleXp(12,0.5,paused.remainder());
        assertEquals(6,after.points());assertEquals(0.4,after.remainder());
        assertThrows(IllegalArgumentException.class,()->ArenaMath.scaleXp(2,Double.NaN,0));
    }
}
