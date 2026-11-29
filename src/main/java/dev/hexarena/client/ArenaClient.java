package dev.hexarena.client;

import dev.hexarena.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Models and the requested B-key forge selection. */
public final class ArenaClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        ForgeClient.register();
        EntityRendererRegistry.register(HexArena.UNIT,UnitRenderer::new);
        EntityRendererRegistry.register(HexArena.BOLT,BoltRenderer::new);
    }
    private static class Model<T extends Entity & GeoEntity> extends GeoModel<T> {
        private String asset(T e){return e instanceof UnitEntity u?u.asset():((BoltEntity)e).asset();}
        @Override public Identifier getModelResource(T e){return Identifier.of("hexarena","geo/"+asset(e)+".geo.json");}
        @Override public Identifier getTextureResource(T e){return Identifier.of("hexarena","textures/entity/"+asset(e)+".png");}
        @Override public Identifier getAnimationResource(T e){return Identifier.of("hexarena","animations/"+asset(e)+".animation.json");}
    }
    private static class UnitRenderer extends GeoEntityRenderer<UnitEntity> {
        UnitRenderer(EntityRendererFactory.Context ctx){super(ctx,new Model<>());shadowRadius=0.4f;}
        @Override public void render(UnitEntity e,float yaw,float tick,net.minecraft.client.util.math.MatrixStack stack,net.minecraft.client.render.VertexConsumerProvider buffers,int light) {withScale(e.scale());super.render(e,yaw,tick,stack,buffers,light);}
    }
    private static class BoltRenderer extends GeoEntityRenderer<BoltEntity> {BoltRenderer(EntityRendererFactory.Context ctx){super(ctx,new Model<>());shadowRadius=0;}}
}
