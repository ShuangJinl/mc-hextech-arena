package dev.hexarena;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EconomyConfigTest {
    @Test void schemaThreeAddsEconomyWithoutRetuningExistingMap(){
        ArenaConfig config=new Gson().fromJson("{\"schema\":3,\"rules\":{\"waveSeconds\":75,\"xpMultiplier\":0.0001,\"meleeHp\":55}}",ArenaConfig.class);
        assertTrue(config.migrate());assertEquals(5,config.schema);assertEquals(75,config.rules.waveSeconds);assertEquals(55,config.rules.meleeHp);assertEquals(.0001,config.rules.xpMultiplier);
        assertEquals(1400,config.economy.startGold);assertEquals(750,config.economy.forgeCost);assertTrue(config.economy.valid());assertFalse(config.migrate());assertEquals(75,config.rules.waveSeconds);
    }
    @Test void schemaFourRetunesIncomeOnce(){
        ArenaConfig config=new ArenaConfig();config.schema=4;config.rules.waveSeconds=37;config.rules.xpMultiplier=.03;
        config.economy.passiveGoldPerSecond=5.5;config.economy.playerKillGold=123;
        config.spawns.put("blue",new ArenaConfig.Point(10,20,30,0));
        assertTrue(config.migrate());assertEquals(1.5,config.economy.passiveGoldPerSecond);assertEquals(2,config.economy.passiveGoldEverySeconds);
        assertEquals(37,config.rules.waveSeconds);assertEquals(.03,config.rules.xpMultiplier);assertEquals(123,config.economy.playerKillGold);assertEquals(10,config.spawns.get("blue").x);
        config.economy.passiveGoldPerSecond=2;assertFalse(config.migrate());assertEquals(2,config.economy.passiveGoldPerSecond);
    }
    @Test void invalidEconomyCannotStartGame(){
        ArenaConfig.Economy rules=new ArenaConfig.Economy();rules.forgeCost=0;assertFalse(rules.valid());
        rules=new ArenaConfig.Economy();rules.passiveGoldPerSecond=Double.NaN;assertFalse(rules.valid());
        rules=new ArenaConfig.Economy();rules.silverWeight=0;rules.goldWeight=0;rules.prismaticWeight=0;assertFalse(rules.valid());
        rules=new ArenaConfig.Economy();rules.silverWeight=Integer.MAX_VALUE;assertFalse(rules.valid());
        rules=new ArenaConfig.Economy();rules.health=null;assertFalse(rules.valid());
        rules=new ArenaConfig.Economy();rules.attackSpeed=new double[]{.1,.2};assertFalse(rules.valid());
    }
}
