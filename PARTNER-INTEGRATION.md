# hexmayhem 0.1.0 对接说明（0.4.8）

唯一队伍来源是 HexLobby 创建的计分板队伍 hex_blue / hex_red。本模组不创建队伍、不重新分队、不改写队伍成员。旧 hexarena_blue / hexarena_red 在升级启动时退役。

HexLobby.start HEAD 先验证地图，失败保持大厅；HexGame.start HEAD 保存背包、经验等快照并建立地图对局，RETURN 生成设施与建筑。preparePlayer 前后接入新加入参战玩家的快照与出生点。职业装备仍只由 HexMayhem 发放。

HexGame.stop RETURN 统一移除地图实体并恢复快照。主水晶死亡和 /ha stop 调用同一个 HexGame.stop，因此职业、海克斯、临时属性、队伍、游戏规则及地图设施一起结束。死亡和重生完全由 HexRespawn 管理；地图仅设置本队原版出生点供其重生使用，不额外执行死亡倒计时。

HexGame.tickLevel 中每100 tick添加3经验的 addExperience 调用参数改为0（精确修改参数，保留升级提示格式化数组），不改升级提供的海克斯选择和属性成长。HexStats.onPlayerDeath 中40/15经验奖励改为0，保留KDA、播报、复活流程；实际击杀/助攻经验由 ArenaGame 按可调 xpMultiplier 统一结算。小兵经验也由同一接口发放，没有第二份被动奖励。

兼容层要求 hexmayhem 0.1.0 的上述方法与常量保持一致。合作者更新时应优先提供显式生命周期和经验奖励事件，随后替换 Mixin。注入必须匹配，避免静默退回重复经验或两套开局。

测试使用双方实际模组，覆盖大厅座位→共同开局→三兵/超级兵替换→塔索敌→唯一经验→HexRespawn→立即发炮→血包动画状态→共同停止/水晶胜负→背包经验恢复。

## 经济与永久锻造

PlayerState.forge随玩家UUID存于同一players.json，包含金币、小数余量、三级属性累计、附魔累计及已付费待选项。新局captureParticipant初始化；死亡不删除。AFTER_RESPAWN重施加属性和装备附魔，onJoin重连时同步。单局重启恢复策略不变：中止旧局，恢复局前背包。

锻造属性使用hexarena:forge_damage、forge_health、forge_speed、forge_scale临时属性修饰符。HexGame.refreshAttributes仅移除hexmayhem命名空间，因此不会清除锻造。结束时移除本模块修饰符，再恢复局前背包和经验；不直接改写海克斯原始JAR。

金币只在ArenaEconomy结算，与原版经验无关；同一死亡UUID只结算一次，实际重生后清除该玩家的死亡去重标记。小兵助攻复用实际伤害贡献记录。原先双方被动经验禁用逻辑继续生效。

ForgeEnchantments保存每件装备的原始附魔基底及锻造拥有者/对局标记。每tick按玩家全局计数重算合适装备；换装和重生自动应用，转移装备不带走他人的锻造收益。结束时还原装备基底，清理掉落装备的旧锻造数据。ItemEnchantmentsComponent/Builder的255级限制与存储codec同步扩大，高等级在客户端、服务端都能保存和读取。高于10级的附魔名称显示数字，避免缺失本地化键。

LivingEntity.modifyAppliedDamage仅对拥有锻造保护的参战玩家扩展原版EPF20之后的减伤；绕过效果/附魔的伤害不受影响。曲线：原版80%之后，剩余伤害再除以1+0.04*(EPF-20)。属性钳制扩展仅针对攻击伤害、最大生命、攻速，普通范围数值不变。

请求payload只包含选择编号和下标，属性、金币、价格、随机级别都由服务端决定。ModernUI页面有独立offer，不加入HexData.offers，不消耗海克斯次数，不覆盖职业和海克斯页面。金币快照每秒同步，选择后必须收到服务器确认。

0.4.1 使用目标游戏目录内现有 hexmayhem-0.1.0.jar 测试，SHA256：80ea664f1e7546a53872251428db1ecdcde07596bbc6e35f7629b7dba0b015cb。测试连续真实升级、局内命令改变出兵间隔，以及每40 tick精确3金币。安装不改动该合作模组。

0.4.2：附魔仅黄金候选每次+1；棱彩生命增加forge_scale，每次累加0.5，以原版GENERIC_SCALE同步尺寸并在重生重施加、结束清除。血包只在拾取时回复25%最大生命值，爆发动画不再回血。塔基础伤害20%目标最大生命，无递增；保留原版减伤。塔关闭实体碰撞但保留canHit受击判定，方块地形不受影响。

0.4.3：塔弹独立DamageType（hexarena:tower_true），scaling=never，加入bypasses_armor/enchantments/effects/resistance/shield标签。正常mobProjectile仅用于其他攻击。通过真实BoltEntity.tick命中检查高护甲、保护60、抗性V的玩家与小兵，实际扣血等于最大生命20%。仍走原版受伤/死亡事件，不直接setHealth。

0.4.4：UnitEntity所有类型统一isCollidable=false、collidesWith=false、isPushable=false、pushAwayFrom无操作。模型和canHit/可交互边界保留，未设置noClip，正常方块碰撞/重力保留。合作者模组不改动。

0.4.5 新增双向Entity推挤/碰撞适配，避免LivingEntity.pushAway调用玩家.pushAwayFrom(UnitEntity)时仍移动玩家。箭的canHit先排除己方UnitEntity，从源头避免伤害拒绝后反弹；服务器以ArenaGame.team取队，客户端以hex_blue/hex_red计分板队同步判断。

0.4.6：可选@Pseudo适配Lithium WorldHelper.getEntitiesForCollision/getOtherEntitiesForCollision，仅从物理候选列表中过滤UnitEntity。Lithium类分组把重写isCollidable的单位视作可能硬碰撞实体，getOtherEntitiesForCollision快捷路径没有继续应用传入谓词，导致原版EntityView.getEntityCollisions建立单位形状。已用真实客户端复现旧版失败（CLIENT hard collision shape near outer），新回归直接调用客户端碰撞查询、move与tickMovement。

0.4.7：小兵出生HP按ArenaGame.ticks经ArenaMath.minionHealth计算；不使用玩家经验/原版日夜时间。小兵对玩家的damage内takeKnockback调用按DamageSource.getAttacker筛选，跳过击退但不改写现有速度，不影响普通玩家攻击或防御塔。

0.4.8：新增hexarena:forge_movement临时属性修饰符，movementSpeed持久化累计。体型统一在forge_scale中用(1+scaleBonus)*pow(0.8,scaleShrinks)计算，原角色/海克斯属性不改写。死亡重施加、结束移除；所有选项ID稳定，新增movement放在非附魔区域。
