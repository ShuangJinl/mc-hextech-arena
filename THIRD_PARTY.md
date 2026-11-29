# Third-party components (0.4.8)

Runtime dependencies:
- GeckoLib 4.5.8: https://github.com/bernie-g/geckolib
- Fabric API 0.102.0+1.21: https://github.com/FabricMC/fabric

ModernUI-MC 3.13.0.1 renders the new forging cards: https://github.com/BloCamLimb/ModernUI-MC . Forge Config API Port 21.0.8 is its dependency. Existing installations are preserved. An ordinary Minecraft screen is provided only when ModernUI is absent. Development dependencies retain their original license metadata.

Models and textures were supplied by the user from E:/ToolHub/tools/blockbench-mcp/models/lol. Original files were read without modification; runtime cube models, material atlases and animation files were generated for integration.

HexMayhem 0.1.0 is supplied by the user for local interoperability. The installed original is preserved. The development dependency differs only by removal of its Loom-version manifest attribute; class bytecode is unchanged. Its source is not redistributed here.

Lithium Fabric 0.13.1（用户现有版本）用于本地兼容性测试，开发运行依赖保留原始 JAR；安装器不替换或关闭用户的 Lithium。物理碰撞修复通过本模组的可选适配实现。
