package dev.hexarena;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.arguments.*;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import java.util.*;
import static net.minecraft.server.command.CommandManager.*;

public final class ArenaCommands {
    @FunctionalInterface private interface Operation {int run() throws Exception;}
    private static int safe(CommandContext<ServerCommandSource> c,Operation op) {try{return op.run();}catch(Exception e){c.getSource().sendError(Text.literal(e.getMessage()==null?e.toString():e.getMessage()));return 0;}}
    private static ArenaGame game(CommandContext<ServerCommandSource> c) {ArenaGame g=HexArena.game(c.getSource().getServer());if(g==null)throw new IllegalStateException("对局管理器尚未就绪");return g;}
    private static String str(CommandContext<ServerCommandSource> c,String key) {return StringArgumentType.getString(c,key);}
    private static String side(CommandContext<ServerCommandSource> c) {String s=str(c,"team");if(!List.of("blue","red").contains(s))throw new IllegalArgumentException("队伍必须为 blue 或 red");return s;}
    private static ArenaConfig.Point point(CommandContext<ServerCommandSource> c) {
        ArenaGame g=game(c);if(g.engaged())throw new IllegalStateException("对局中不能编辑点位");
        String dimension=c.getSource().getWorld().getRegistryKey().getValue().toString();
        if(!g.config.spawns.isEmpty()&&!g.config.dimension.equals(dimension))throw new IllegalArgumentException("请在地图维度登记坐标");
        g.config.dimension=dimension;Vec3d p=c.getSource().getPosition();return new ArenaConfig.Point(p.x,p.y,p.z,c.getSource().getRotation().y);
    }
    private static int marked(CommandContext<ServerCommandSource> c,String what) {game(c).saveConfig();c.getSource().sendFeedback(()->Text.literal("已登记 "+what+"；配置保存在存档/hexarena/arena.json"),false);return 1;}
    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        var root=literal("ha").executes(c->{c.getSource().sendFeedback(()->Text.literal("/hex start 打开统一分队大厅；/ha status · stop · validate · mark · xp · wave · gold"),false);return 1;});
        root.then(literal("status").executes(c->safe(c,()->{ArenaGame g=game(c);c.getSource().sendFeedback(()->Text.literal("阶段="+g.phase+" 时间="+g.ticks/20+"s 波次="+g.wave+" 玩家="+g.players.size()+"；地图配置错误="+g.config.errors().size()),false);return 1;})));
        root.then(literal("forge").executes(c->safe(c,()->{game(c).economy.buy(c.getSource().getPlayerOrThrow());return 1;})));
        var gold=literal("gold");
        gold.then(literal("balance").executes(c->safe(c,()->{var s=game(c).economy.state(c.getSource().getPlayerOrThrow());c.getSource().sendFeedback(()->Text.literal("当前金币："+(s==null?0:s.gold)),false);return 1;})));
        gold.then(literal("give").requires(s->s.hasPermissionLevel(2)).then(argument("player",EntityArgumentType.player()).then(argument("amount",IntegerArgumentType.integer(1,10000000)).executes(c->safe(c,()->{var p=EntityArgumentType.getPlayer(c,"player");game(c).economy.credit(p.getUuid(),IntegerArgumentType.getInteger(c,"amount"));game(c).save();game(c).economy.sync(p,false);return 1;})))));
        gold.then(literal("rate").requires(s->s.hasPermissionLevel(2)).then(argument("value",DoubleArgumentType.doubleArg(0,100000)).executes(c->safe(c,()->{game(c).config.economy.passiveGoldPerSecond=DoubleArgumentType.getDouble(c,"value");game(c).saveConfig();return 1;}))));
        gold.then(literal("price").requires(s->s.hasPermissionLevel(2)).then(argument("value",IntegerArgumentType.integer(1,10000000)).executes(c->safe(c,()->{game(c).config.economy.forgeCost=IntegerArgumentType.getInteger(c,"value");game(c).saveConfig();return 1;}))));
        root.then(gold);
        var waves=literal("wave").requires(s->s.hasPermissionLevel(2));
        waves.executes(c->safe(c,()->{ArenaGame g=game(c);c.getSource().sendFeedback(()->Text.literal("当前每 "+g.config.rules.waveSeconds+" 秒一波，每方3只；"+(g.running()?"距下一波 "+Math.max(0,(g.nextWaveTick-g.ticks+19)/20)+" 秒":"尚未开战")),false);return 1;}));
        waves.then(literal("interval").then(argument("seconds",IntegerArgumentType.integer(1,3600)).executes(c->safe(c,()->{int seconds=IntegerArgumentType.getInteger(c,"seconds");game(c).setWaveInterval(seconds);c.getSource().sendFeedback(()->Text.literal("出兵间隔已设为 "+seconds+" 秒，立即生效并保存；开战后调整时从现在重新计时"),false);return 1;}))));
        root.then(waves);
        root.then(literal("start").requires(s->s.hasPermissionLevel(2)).executes(c->safe(c,()->{com.hexmayhem.game.HexLobby.open(c.getSource().getServer(),c.getSource().getPlayerOrThrow());return 1;})).then(literal("training").executes(c->safe(c,()->{com.hexmayhem.game.HexLobby.open(c.getSource().getServer(),c.getSource().getPlayerOrThrow());return 1;}))));
        root.then(literal("stop").requires(s->s.hasPermissionLevel(2)).executes(c->safe(c,()->{game(c).stop();return 1;})));
        root.then(literal("reload").requires(s->s.hasPermissionLevel(2)).executes(c->safe(c,()->{game(c).reload();c.getSource().sendFeedback(()->Text.literal("已重载配置"),false);return 1;})));
        root.then(literal("validate").requires(s->s.hasPermissionLevel(2)).executes(c->safe(c,()->{List<String> errors=game(c).config.errors();if(errors.isEmpty()){c.getSource().sendFeedback(()->Text.literal("地图配置校验通过"),false);return 1;}for(String e:errors)c.getSource().sendError(Text.literal(e));return 0;})));
        var mark=literal("mark").requires(s->s.hasPermissionLevel(2));
        for(String type:List.of("spawn","minion","lane"))mark.then(literal(type).then(argument("team",StringArgumentType.word()).executes(c->safe(c,()->{ArenaConfig.Point p=point(c);String side=side(c);ArenaConfig cfg=game(c).config;if(type.equals("spawn"))cfg.spawns.put(side,p);else if(type.equals("minion"))cfg.minionSpawns.put(side,p);else cfg.lanes.computeIfAbsent(side,x->new ArrayList<>()).add(p);return marked(c,type+" "+side);})))) ;
        mark.then(literal("clear_lane").then(argument("team",StringArgumentType.word()).executes(c->safe(c,()->{point(c);game(c).config.lanes.put(side(c),new ArrayList<>());return marked(c,"清空兵线路径");}))));
        mark.then(literal("building").then(argument("team",StringArgumentType.word()).then(argument("kind",StringArgumentType.word()).suggests((c,b)->{for(String s:List.of("outer","inner","inhibitor","nexus_tower_left","nexus_tower_right","nexus"))b.suggest(s);return b.buildFuture();}).executes(c->safe(c,()->{ArenaConfig.Point p=point(c);String side=side(c),kind=str(c,"kind");if(!List.of("outer","inner","inhibitor","nexus_tower_left","nexus_tower_right","nexus").contains(kind))throw new IllegalArgumentException("未知建筑类型");String id=side+"_"+kind;ArenaConfig cfg=game(c).config;cfg.buildings.removeIf(x->x.id.equals(id));ArenaConfig.Building b=new ArenaConfig.Building(id,side,kind,p);b.requires=switch(kind){case "outer"->new ArrayList<>();case "inner"->new ArrayList<>(List.of(side+"_outer"));case "inhibitor"->new ArrayList<>(List.of(side+"_inner"));case "nexus_tower_left","nexus_tower_right"->new ArrayList<>(List.of(side+"_inhibitor"));default->new ArrayList<>(List.of(side+"_inhibitor",side+"_nexus_tower_left",side+"_nexus_tower_right"));};cfg.buildings.add(b);return marked(c,id);})))));
        mark.then(literal("relic").then(argument("index",IntegerArgumentType.integer(0,31)).executes(c->safe(c,()->{ArenaConfig.Point p=point(c);int i=IntegerArgumentType.getInteger(c,"index");List<ArenaConfig.Point> list=game(c).config.relics;if(i>list.size())throw new IllegalArgumentException("血包编号从0开始，不能跳过编号");if(i==list.size())list.add(p);else list.set(i,p);return marked(c,"血包 "+i);})))) ;
        for(String type:List.of("cannon","landing"))mark.then(literal(type).then(argument("team",StringArgumentType.word()).then(argument("id",StringArgumentType.word()).executes(c->safe(c,()->{ArenaConfig.Point p=point(c);String side=side(c),id=side+"_"+str(c,"id");List<ArenaConfig.Cannon> list=game(c).config.cannons;ArenaConfig.Cannon cannon=list.stream().filter(x->x.id.equals(id)).findFirst().orElse(null);if(cannon==null){cannon=new ArenaConfig.Cannon();cannon.id=id;cannon.team=side;list.add(cannon);}if(type.equals("cannon"))cannon.position=p;else cannon.landing=p;return marked(c,type+" "+id);})))));
        root.then(mark);
        var xp=literal("xp");
        xp.then(literal("balance").executes(c->safe(c,()->{ServerPlayerEntity p=c.getSource().getPlayerOrThrow();c.getSource().sendFeedback(()->Text.literal("经验点余额: "+game(c).xp(p)),false);return game(c).xp(p);}))) ;
        xp.then(literal("spend").then(argument("amount",IntegerArgumentType.integer(1,1000000)).executes(c->safe(c,()->{game(c).spend(c.getSource().getPlayerOrThrow(),IntegerArgumentType.getInteger(c,"amount"));return 1;}))));
        xp.then(literal("try_spend").requires(s->s.hasPermissionLevel(2)).then(argument("player",EntityArgumentType.player()).then(argument("amount",IntegerArgumentType.integer(1,1000000)).executes(c->safe(c,()->{game(c).spend(EntityArgumentType.getPlayer(c,"player"),IntegerArgumentType.getInteger(c,"amount"));return 1;})))));
        xp.then(literal("multiplier").requires(source->source.hasPermissionLevel(2))
            .executes(c->safe(c,()->{c.getSource().sendFeedback(()->Text.literal("当前经验获取倍率: "+game(c).config.rules.xpMultiplier+"（相对原始奖励）"),false);return 1;}))
            .then(argument("value",DoubleArgumentType.doubleArg(0,100)).executes(c->safe(c,()->{
                double value=DoubleArgumentType.getDouble(c,"value");game(c).setXpMultiplier(value);
                c.getSource().sendFeedback(()->Text.literal("经验获取倍率已设为 "+value+"；立即生效，已有经验与小数余量不变"),false);return 1;
            }))));
        root.then(xp);dispatcher.register(root);
    }
}
