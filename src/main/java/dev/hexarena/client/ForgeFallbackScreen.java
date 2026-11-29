package dev.hexarena.client;

import dev.hexarena.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Accessible fallback for clients without ModernUI; installed game uses ModernUI. */
final class ForgeFallbackScreen extends Screen {
    private final ArenaNetworking.View data;
    ForgeFallbackScreen(ArenaNetworking.View data){super(Text.literal("选择一项锻体"));this.data=data;}
    void updateGold(long value){data.gold=value;}
    @Override public boolean shouldPause(){return false;}
    @Override protected void init(){
        int widthCard=Math.min(155,(width-48)/3),left=(width-3*widthCard-24)/2,top=Math.max(44,(height-185)/2);
        for(int i=0;i<3;i++){int index=i;addDrawableChild(ButtonWidget.builder(Text.literal("选择"),b->ForgeClient.choose(data.offer,index)).dimensions(left+i*(widthCard+12)+8,top+143,widthCard-16,20).build());}
    }
    @Override public void render(DrawContext c,int mouseX,int mouseY,float delta){
        super.render(c,mouseX,mouseY,delta);int cardWidth=Math.min(155,(width-48)/3),left=(width-3*cardWidth-24)/2,top=Math.max(44,(height-185)/2);
        c.drawCenteredTextWithShadow(textRenderer,title,width/2,top-29,0xfff7f1e3);
        c.drawCenteredTextWithShadow(textRenderer,"金币 "+data.gold+" · "+ForgeClient.tier(data.tier)+"锻造 · 已支付 "+data.cost,width/2,top-15,ForgeClient.color(data.tier));
        for(int i=0;i<3;i++){
            int x=left+i*(cardWidth+12);ForgeOption option=ForgeOption.byId(data.options.get(i));c.fill(x,top,x+cardWidth,top+170,0xee111a29);c.drawBorder(x,top,cardWidth,170,ForgeClient.color(data.tier));
            c.drawCenteredTextWithShadow(textRenderer,option.title,x+cardWidth/2,top+18,ForgeClient.color(data.tier));
            c.drawTextWrapped(textRenderer,Text.literal(data.descriptions.get(i)),x+12,top+56,cardWidth-24,0xffeee4cf);
            c.drawTextWrapped(textRenderer,Text.literal("单局永久叠加，死亡不丢失"),x+12,top+88,cardWidth-24,0xffb0bdd0);
        }
        c.drawCenteredTextWithShadow(textRenderer,"Esc 暂时关闭，泉水按 B 免费继续选择",width/2,top+182,0xffbcc7d6);
    }
}
