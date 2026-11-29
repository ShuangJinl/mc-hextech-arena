param(
    [string]$GameDirectory = 'E:\game\mc\map\.minecraft\versions\1.21',
    [string]$WorldName = '海克斯大乱斗'
)
$ErrorActionPreference = 'Stop'
$arenaRoot = $PSScriptRoot
$arenaGame = (Resolve-Path -LiteralPath $GameDirectory).Path
$arenaMods = Join-Path $arenaGame 'mods'
$arenaWorld = Join-Path (Join-Path $arenaGame 'saves') $WorldName
if (-not (Test-Path -LiteralPath (Join-Path $arenaWorld 'level.dat'))) { throw '找不到指定世界，请检查路径。' }
$arenaSessionLock = Join-Path $arenaWorld 'session.lock'
if (Test-Path -LiteralPath $arenaSessionLock) {
    try {
        $arenaLock = [IO.File]::Open($arenaSessionLock,[IO.FileMode]::Open,[IO.FileAccess]::Read,[IO.FileShare]::None)
        $arenaLock.Dispose()
    } catch { throw '世界仍在使用或无法访问，请先退出地图再安装。' }
}
if (-not (Test-Path -LiteralPath $arenaMods)) { throw '找不到 mods 文件夹。' }
$arenaJar = Join-Path $arenaRoot 'release\hextech-arena-0.4.8.jar'
$arenaDatapack = Join-Path $arenaRoot 'release\hexarena-api.zip'
if (-not (Test-Path -LiteralPath (Join-Path $arenaMods 'hexmayhem-0.1.0.jar'))) { throw '需要保留合作者的 hexmayhem-0.1.0.jar。' }
if (-not (Test-Path -LiteralPath $arenaJar)) { throw '缺少发行模组，请先构建。' }
$arenaBackup = Join-Path $arenaRoot ('installation-backups\' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
New-Item -ItemType Directory -Path $arenaBackup -Force | Out-Null
function Copy-ArenaArtifact([string]$Source,[string]$Destination) {
    if (Test-Path -LiteralPath $Destination) {
        $arenaOldHash = (Get-FileHash -LiteralPath $Destination).Hash
        $arenaNewHash = (Get-FileHash -LiteralPath $Source).Hash
        if ($arenaOldHash -eq $arenaNewHash) { return }
        Copy-Item -LiteralPath $Destination -Destination (Join-Path $arenaBackup ([IO.Path]::GetFileName($Destination)))
    }
    Copy-Item -LiteralPath $Source -Destination $Destination -Force
}
$arenaCurrentName = [IO.Path]::GetFileName($arenaJar)
foreach ($arenaOld in @(Get-ChildItem -LiteralPath $arenaMods -File -Filter 'hextech-arena-*.jar')) {
    if ($arenaOld.Name -ne $arenaCurrentName) {
        Move-Item -LiteralPath $arenaOld.FullName -Destination (Join-Path $arenaBackup $arenaOld.Name)
    }
}
Copy-ArenaArtifact $arenaJar (Join-Path $arenaMods $arenaCurrentName)
$arenaGecko = @(Get-ChildItem -LiteralPath $arenaMods -File -Filter '*geckolib*.jar')
if ($arenaGecko.Count -eq 0) {
    $arenaGeckoJar = Join-Path $arenaRoot 'release\dependencies\geckolib-fabric-1.21-4.5.8.jar'
    if (-not (Test-Path -LiteralPath $arenaGeckoJar)) { throw '缺少 GeckoLib 4.5.8，请先补齐依赖。' }
    Copy-ArenaArtifact $arenaGeckoJar (Join-Path $arenaMods 'geckolib-fabric-1.21-4.5.8.jar')
}
# Use existing ModernUI and its dependency; never replace partner or UI jars.
if (@(Get-ChildItem -LiteralPath $arenaMods -File -Filter '*ModernUI*.jar').Count -eq 0) {
    Copy-ArenaArtifact (Join-Path $arenaRoot 'libs\ModernUI-Fabric-1.21.1-3.13.0.1-universal.jar') (Join-Path $arenaMods 'ModernUI-Fabric-1.21.1-3.13.0.1-universal.jar')
}
if (@(Get-ChildItem -LiteralPath $arenaMods -File -Filter '*ForgeConfigAPIPort*.jar').Count -eq 0) {
    Copy-ArenaArtifact (Join-Path $arenaRoot 'libs\ForgeConfigAPIPort-v21.0.8-1.21-Fabric.jar') (Join-Path $arenaMods 'ForgeConfigAPIPort-v21.0.8-1.21-Fabric.jar')
}
$arenaPacks = Join-Path $arenaWorld 'datapacks'
New-Item -ItemType Directory -Path $arenaPacks -Force | Out-Null
Copy-ArenaArtifact $arenaDatapack (Join-Path $arenaPacks 'hexarena-api.zip')
$arenaConfigPath = Join-Path $arenaWorld 'hexarena\arena.json'
if (Test-Path -LiteralPath $arenaConfigPath) {
    Copy-Item -LiteralPath $arenaConfigPath -Destination (Join-Path $arenaBackup 'arena.before-0.4.8.json')
    $arenaConfig = Get-Content -LiteralPath $arenaConfigPath -Raw -Encoding UTF8 | ConvertFrom-Json
    if ($arenaConfig.schema -lt 2) {
        foreach ($arenaHp in @('outerHp','innerHp','nexusTowerHp','meleeHp','casterHp','siegeHp','superHp')) {
            $arenaConfig.rules.$arenaHp = [double]$arenaConfig.rules.$arenaHp * 2
        }
        $arenaConfig.rules | Add-Member -NotePropertyName xpMultiplier -NotePropertyValue 0.1 -Force
    }
    if ($arenaConfig.schema -lt 3) { $arenaConfig.rules.waveSeconds = [int]$arenaConfig.rules.waveSeconds * 3 }
    foreach ($arenaRemoved in @('deathBaseSeconds','deathMaxSeconds','passiveXp','passiveXpEverySeconds','cannonChannelTicks','siegeEveryWaves','starterKit')) {
        $arenaConfig.rules.PSObject.Properties.Remove($arenaRemoved)
    }
    if (-not $arenaConfig.economy) {
        $arenaEconomyDefaults = Get-Content -LiteralPath (Join-Path $arenaRoot 'release\economy-defaults.json') -Raw -Encoding UTF8 | ConvertFrom-Json
        $arenaConfig | Add-Member -NotePropertyName economy -NotePropertyValue $arenaEconomyDefaults -Force
    }
    if ($arenaConfig.schema -lt 5) {
        $arenaConfig.economy | Add-Member -NotePropertyName passiveGoldPerSecond -NotePropertyValue 1.5 -Force
        $arenaConfig.economy | Add-Member -NotePropertyName passiveGoldEverySeconds -NotePropertyValue 2 -Force
    }
    foreach ($arenaGrowth in @(@{Name='minionHpMinRatio';Value=(1.0/3.0)},@{Name='minionHpGrowthSeconds';Value=1200},@{Name='minionHpGrowthStepSeconds';Value=60})) {
        if (-not $arenaConfig.rules.PSObject.Properties[$arenaGrowth.Name]) { $arenaConfig.rules | Add-Member -NotePropertyName $arenaGrowth.Name -NotePropertyValue $arenaGrowth.Value }
    }
    if (-not $arenaConfig.economy.PSObject.Properties['movementSpeed']) { $arenaConfig.economy | Add-Member -NotePropertyName movementSpeed -NotePropertyValue @(0.05,0.10,0.15) }
    $arenaConfig.schema = 5
    $arenaConfigTemporary = $arenaConfigPath + '.update.tmp'
    $arenaConfig | ConvertTo-Json -Depth 64 | Set-Content -LiteralPath $arenaConfigTemporary -Encoding utf8NoBOM
    Move-Item -LiteralPath $arenaConfigTemporary -Destination $arenaConfigPath -Force
}
Write-Output '0.4.8 已安装：小兵索敌塔兵人，新增三级移速与棱彩缩小体型。请重启游戏后使用 /hex start 开局。'
