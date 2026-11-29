package dev.hexarena;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Pure rules shared by gameplay and regression tests. */
public final class ArenaMath {
    private ArenaMath() {}
    public static int xpToNext(int level) {
        return level >= 30 ? 9 * level - 158 : level >= 15 ? 5 * level - 38 : 2 * level + 7;
    }
    public static int xpAtLevel(int level) {
        long l = Math.max(0, level);
        long result = l <= 16 ? l*l+6*l : l <= 31 ? (5*l*l-81*l+720)/2 : (9*l*l-325*l+4440)/2;
        return (int)Math.min(Integer.MAX_VALUE, result);
    }
    public static int spend(int balance, int cost) {
        if (cost < 0 || balance < cost) throw new IllegalArgumentException("Not enough experience");
        return balance - cost;
    }
    public static float mapDamage(double sourceDamage, double scale) {
        if (!Double.isFinite(sourceDamage) || !Double.isFinite(scale) || scale <= 0) return 0;
        return (float)Math.max(0, Math.min(100000, sourceDamage * scale));
    }
    public static float towerDamage(float base, int consecutive, double step, double cap) {
        return (float)(base * (1 + Math.min(Math.max(0, consecutive) * step, cap)));
    }
    public static float minionHealth(float maximum,int ticks,double minimumRatio,int durationSeconds,int stepSeconds){
        if(!Float.isFinite(maximum)||maximum<=0||!Double.isFinite(minimumRatio)||minimumRatio<=0||minimumRatio>1||durationSeconds<1||stepSeconds<1)throw new IllegalArgumentException("Invalid minion health growth");
        long seconds=Math.min(Math.max(0L,ticks/20L),durationSeconds);
        long stepped=seconds==durationSeconds?seconds:(seconds/stepSeconds)*stepSeconds;
        return (float)(maximum*(minimumRatio+(1-minimumRatio)*stepped/durationSeconds));
    }
    public record XpGrant(int points,double remainder) {}
    public static XpGrant scaleXp(int base,double multiplier,double remainder) {
        if(base<0||!Double.isFinite(multiplier)||multiplier<0||multiplier>100||!Double.isFinite(remainder)||remainder<0||remainder>=1)throw new IllegalArgumentException("Invalid XP reward parameters");
        BigDecimal total=BigDecimal.valueOf(base).multiply(BigDecimal.valueOf(multiplier)).add(BigDecimal.valueOf(remainder));
        BigDecimal whole=total.setScale(0,RoundingMode.FLOOR);
        return new XpGrant(whole.intValueExact(),total.subtract(whole).doubleValue());
    }
}
