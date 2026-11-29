package dev.hexarena;

import net.minecraft.util.math.Vec3d;
import java.util.*;

public final class ArenaConfig {
    public int schema = 5;
    public String dimension = "minecraft:overworld";
    public boolean configured = false;
    public Map<String, Point> spawns = new LinkedHashMap<>();
    public Map<String, Point> minionSpawns = new LinkedHashMap<>();
    public Map<String, List<Point>> lanes = new LinkedHashMap<>();
    public List<Building> buildings = new ArrayList<>();
    public List<Cannon> cannons = new ArrayList<>();
    public List<Point> relics = new ArrayList<>();
    public Rules rules = new Rules();
    public Economy economy = new Economy();

    /** Upgrade existing tuned HP exactly once; never replace registered map points. */
    public boolean migrate() {
        boolean changed=schema<5;
        if(schema<2) {
            rules.outerHp*=2;rules.innerHp*=2;rules.nexusTowerHp*=2;
            rules.meleeHp*=2;rules.casterHp*=2;rules.siegeHp*=2;rules.superHp*=2;
            rules.xpMultiplier=0.1;
        }
        if(schema<3)rules.waveSeconds*=3;
        if(schema<5){economy.passiveGoldPerSecond=1.5;economy.passiveGoldEverySeconds=2;}
        schema=5;return changed;
    }

    public static final class Point {
        public double x,y,z;
        public float yaw;
        public Point() {}
        public Point(double x,double y,double z,float yaw) { this.x=x; this.y=y; this.z=z; this.yaw=yaw; }
        public Vec3d vec() { return new Vec3d(x,y,z); }
        public boolean valid() { return Double.isFinite(x)&&Double.isFinite(y)&&Double.isFinite(z)&&Float.isFinite(yaw); }
    }
    public static final class Building {
        public String id,team,kind;
        public Point position;
        public List<String> requires = new ArrayList<>();
        public Building() {}
        public Building(String id,String team,String kind,Point p) { this.id=id; this.team=team; this.kind=kind; position=p; }
    }
    public static final class Cannon {
        public String id,team;
        public Point position,landing;
    }
    public static final class Rules {
        public String profile = "minecraft-playable-v1 (adapted, not verified Riot patch values)";
        public double damageScale = 0.02;
        public int countdownSeconds = 10, firstWaveSeconds = 15, waveSeconds = 90;
        public double xpMultiplier = 0.1;
        public int minionKillXp = 12, minionNearbyXp = 4, playerKillXp = 40, assistXp = 15;
        public double nearbyXpRadius = 18;
        public int assistWindowSeconds = 12;
        public double towerRange = 14, towerVisionRadius = 18;
        public double noMinionDamageMultiplier = 0.2;
        public double towerRampStep = 0.4, towerRampCap = 1.2;
        public int towerAttackTicks = 24, towerRampResetTicks = 60;
        public double towerSourceDamage = 150, boltSpeed = 1.25;
        public int inhibitorRespawnSeconds = 180, cannonCooldownSeconds = 15, cannonFlightTicks = 30;
        public double cannonArcHeight = 12;
        public int relicRespawnSeconds = 60, relicBurstDelayTicks = 30;
        public float relicHeal = 6, relicBurstHeal = 4;
        public double relicBurstRadius = 6;
        public float outerHp = 200, innerHp = 240, nexusTowerHp = 200, inhibitorHp = 80, nexusHp = 160;
        public float meleeHp = 72, casterHp = 48, siegeHp = 144, superHp = 240;
        public double minionHpMinRatio = 1.0/3.0;
        public int minionHpGrowthSeconds = 1200, minionHpGrowthStepSeconds = 60;
        public double meleeSourceDamage = 30, casterSourceDamage = 40, siegeSourceDamage = 60, superSourceDamage = 90;
        public double minionSpeed = 0.26, minionAcquireRange = 12, minionLeash = 20;
        public int maxMinions = 160;
        public float unitScale = 1, buildingScale = 1, relicScale = 1, cannonScale = 1;
    }
    public static final class Economy {
        public long startGold=1400,forgeCost=750;
        public double passiveGoldPerSecond=1.5;
        public int passiveGoldEverySeconds=2;
        public int playerKillGold=180,playerAssistGold=90;
        public int meleeGold=21,casterGold=14,siegeGold=60,superGold=60,minionAssistGold=6;
        public double fountainRadius=10;
        public int silverWeight=60,goldWeight=30,prismaticWeight=10;
        public double[] damage={1,2,3},health={4,8,12},attackSpeed={0.10,0.20,0.30},movementSpeed={0.05,0.10,0.15};
        public boolean valid(){
            if(startGold<0||forgeCost<1||!Double.isFinite(passiveGoldPerSecond)||passiveGoldPerSecond<0||passiveGoldEverySeconds<1||passiveGoldEverySeconds>3600||!Double.isFinite(fountainRadius)||fountainRadius<=0)return false;
            if(playerKillGold<0||playerAssistGold<0||meleeGold<0||casterGold<0||siegeGold<0||superGold<0||minionAssistGold<0)return false;
            long total=(long)silverWeight+goldWeight+prismaticWeight;
            if(silverWeight<0||goldWeight<0||prismaticWeight<0||total<1||total>Integer.MAX_VALUE)return false;
            for(double[] values:new double[][]{damage,health,attackSpeed,movementSpeed})if(values==null||values.length!=3||Arrays.stream(values).anyMatch(n->!Double.isFinite(n)||n<=0))return false;
            return true;
        }
    }
    public List<String> errors() {
        List<String> errors = new ArrayList<>();
        if (spawns == null || minionSpawns == null || lanes == null || buildings == null || cannons == null || relics == null || rules == null) return List.of("配置字段不能为 null");
        for (String team : List.of("blue","red")) {
            if (!spawns.containsKey(team)||spawns.get(team)==null||!spawns.get(team).valid()) errors.add(team+" 缺少有效玩家出生点");
            if (!minionSpawns.containsKey(team)||minionSpawns.get(team)==null||!minionSpawns.get(team).valid()) errors.add(team+" 缺少有效兵线出生点");
            List<Point> path=lanes.get(team);
            if (path==null||path.size()<2||path.stream().anyMatch(p->p==null||!p.valid())) errors.add(team+" 兵线路径至少需要两个有效点");
            for (String kind:List.of("outer","inner","inhibitor","nexus_tower_left","nexus_tower_right","nexus")) {
                if (buildings.stream().noneMatch(b->b!=null&&team.equals(b.team)&&kind.equals(b.kind))) errors.add(team+" 缺少建筑 "+kind);
            }
        }
        Set<String> ids = new HashSet<>();
        for (Building b:buildings) {
            if(b==null||b.id==null||!ids.add(b.id)||b.position==null||!b.position.valid()||!("blue".equals(b.team)||"red".equals(b.team))||!List.of("outer","inner","inhibitor","nexus_tower_left","nexus_tower_right","nexus").contains(b.kind)||b.requires==null) errors.add("建筑定义无效或 ID 重复");
        }
        for(Building b:buildings) if(b!=null&&b.requires!=null) for(String dep:b.requires) {
            Building d=buildings.stream().filter(x->x!=null&&Objects.equals(x.id,dep)).findFirst().orElse(null);
            if(d==null||!Objects.equals(d.team,b.team)||Objects.equals(dep,b.id)) errors.add("无效前置建筑: "+dep);
        }
        for(Building b:buildings) if(b!=null&&b.id!=null&&cycle(b.id,new HashSet<>(),new HashSet<>())) {errors.add("建筑依赖存在循环");break;}
        for(Cannon c:cannons) if(c==null||c.id==null||c.position==null||c.landing==null||!c.position.valid()||!c.landing.valid()||!List.of("blue","red").contains(c.team)) errors.add("大炮缺少有效起点、落点或阵营");
        if(relics.stream().anyMatch(p->p==null||!p.valid())) errors.add("血包坐标无效");
        Rules r=rules;
        if(economy==null||!economy.valid())errors.add("经济配置无效：奖励、价格、半径和三级锻造参数必须有效");
        if(!Double.isFinite(r.xpMultiplier)||r.xpMultiplier<0||r.xpMultiplier>100)errors.add("经验倍率必须为 0 到 100 的有限数值");
        if(!Double.isFinite(r.damageScale)||r.damageScale<=0||r.waveSeconds<=0||r.maxMinions<6||r.towerAttackTicks<1||r.cannonFlightTicks<1||r.cannonArcHeight<0||r.towerRange<=0||r.boltSpeed<=0||r.noMinionDamageMultiplier<0||r.noMinionDamageMultiplier>1||r.assistWindowSeconds<1||r.inhibitorRespawnSeconds<1||r.relicRespawnSeconds<1||r.cannonCooldownSeconds<1||r.unitScale<=0||r.buildingScale<=0||r.relicScale<=0||r.cannonScale<=0) errors.add("规则参数超出有效范围");
        if(!Double.isFinite(r.minionHpMinRatio)||r.minionHpMinRatio<=0||r.minionHpMinRatio>1||r.minionHpGrowthSeconds<1||r.minionHpGrowthSeconds>86400||r.minionHpGrowthStepSeconds<1||r.minionHpGrowthStepSeconds>r.minionHpGrowthSeconds)errors.add("小兵生命成长参数无效");
        if(r.outerHp<=0||r.innerHp<=0||r.nexusTowerHp<=0||r.inhibitorHp<=0||r.nexusHp<=0||r.meleeHp<=0||r.casterHp<=0||r.siegeHp<=0||r.superHp<=0||r.minionKillXp<0||r.minionNearbyXp<0||r.playerKillXp<0||r.assistXp<0) errors.add("生命值必须大于零，经验不得为负数");
        return errors;
    }
    private boolean cycle(String id,Set<String> visiting,Set<String> done) {
        if(done.contains(id)) return false;
        if(!visiting.add(id)) return true;
        Building b=buildings.stream().filter(x->x!=null&&id.equals(x.id)).findFirst().orElse(null);
        if(b!=null&&b.requires!=null) for(String dep:b.requires) if(cycle(dep,visiting,done)) return true;
        visiting.remove(id);done.add(id);return false;
    }
}
