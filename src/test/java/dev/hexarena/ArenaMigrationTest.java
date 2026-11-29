package dev.hexarena;
import com.google.gson.Gson;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ArenaMigrationTest {
    @Test void oldMapUpgradesOnceAndPreservesCoordinatesAndCrystals() {
        ArenaConfig c=new Gson().fromJson("{\"schema\":1,\"spawns\":{\"blue\":{\"x\":-135.5,\"y\":6,\"z\":8,\"yaw\":90}},\"rules\":{\"waveSeconds\":30,\"outerHp\":100,\"innerHp\":120,\"nexusTowerHp\":100,\"meleeHp\":12,\"casterHp\":8,\"siegeHp\":24,\"superHp\":40,\"inhibitorHp\":80,\"nexusHp\":160}}",ArenaConfig.class);
        assertTrue(c.migrate());assertEquals(5,c.schema);assertEquals(0.1,c.rules.xpMultiplier);
        assertEquals(200,c.rules.outerHp);assertEquals(240,c.rules.innerHp);assertEquals(200,c.rules.nexusTowerHp);
        assertEquals(24,c.rules.meleeHp);assertEquals(16,c.rules.casterHp);assertEquals(48,c.rules.siegeHp);assertEquals(80,c.rules.superHp);
        assertEquals(80,c.rules.inhibitorHp);assertEquals(160,c.rules.nexusHp);assertEquals(-135.5,c.spawns.get("blue").x);
        assertEquals(90,c.rules.waveSeconds);assertFalse(c.migrate());assertEquals(90,c.rules.waveSeconds);assertEquals(200,c.rules.outerHp);
    }
}
