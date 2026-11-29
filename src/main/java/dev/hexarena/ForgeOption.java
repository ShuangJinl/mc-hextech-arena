package dev.hexarena;

import java.util.*;

/** Stable saved IDs; the client sends only an offer token and selected index. */
public enum ForgeOption {
    DAMAGE("damage","攻击伤害","⚔"), HEALTH("health","最大生命","♥"), SPEED("speed","攻击速度","»"),
    MOVEMENT("movement","移动速度","足"),
    POWER("power","力量附魔","弓"), SHARPNESS("sharpness","锋利附魔","剑"),
    PROTECTION("protection","保护附魔","盾"), PROJECTILE_PROTECTION("projectile_protection","弹射物保护","甲");
    public final String id,title,symbol;
    ForgeOption(String id,String title,String symbol){this.id=id;this.title=title;this.symbol=symbol;}
    public boolean enchantment(){return ordinal()>=POWER.ordinal();}
    public boolean available(int tier){return !enchantment()||tier==1;}
    public static ForgeOption byId(String id){return Arrays.stream(values()).filter(o->o.id.equals(id)).findFirst().orElseThrow();}
    public String description(ArenaConfig.Economy rules,int tier) {
        return switch(this){
            case DAMAGE->"攻击伤害 +"+number(rules.damage[tier]);
            case HEALTH->"最大生命 +"+number(rules.health[tier])+"（"+number(rules.health[tier]/2)+" 颗心）"+(tier==2?"；体型 +50%":"");
            case MOVEMENT->"移动速度 +"+number(rules.movementSpeed[tier]*100)+"%"+(tier==2?"；当前体型缩小20%":"");
            case SPEED->"攻击速度 +"+number(rules.attackSpeed[tier]*100)+"%";
            default->title+" +1 级";
        };
    }
    private static String number(double n){return n==Math.rint(n)?Long.toString((long)n):String.format(Locale.ROOT,"%.2f",n);}
    public static final class State {
        public long gold;
        public double goldRemainder,damage,health,attackSpeed,scaleBonus,movementSpeed;
        public int scaleShrinks;
        public double scaleMultiplier(){return Math.max(0.0625,(1+scaleBonus)*Math.pow(.8,scaleShrinks));}
        public Map<String,Integer> enchantments=new LinkedHashMap<>();
        public long purchases,paidCost;
        public String offer="";
        public int tier;
        public List<String> choices=new ArrayList<>();
        public int level(ForgeOption option){return enchantments.getOrDefault(option.id,0);}
    }
}
