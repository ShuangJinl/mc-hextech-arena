package dev.hexarena.client;

import dev.hexarena.*;
import icyllis.modernui.core.Context;
import icyllis.modernui.fragment.Fragment;
import icyllis.modernui.graphics.drawable.ShapeDrawable;
import icyllis.modernui.mc.MuiModApi;
import icyllis.modernui.mc.MuiScreen;
import icyllis.modernui.mc.ScreenCallback;
import icyllis.modernui.util.DataSet;
import icyllis.modernui.view.*;
import icyllis.modernui.widget.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import java.util.concurrent.atomic.AtomicBoolean;

/** ModernUI cards, independent from the partner's pending Hex offers. */
public final class ForgeMuiScreen {
    public static Screen create(ArenaNetworking.View view){var fragment=new Cards(view);return MuiModApi.get().createScreen(fragment,fragment);}
    public static void refresh(Screen screen,long gold){if(screen instanceof MuiScreen mui&&mui.getFragment() instanceof Cards cards)cards.refreshGold(gold);}
    public static final class Cards extends Fragment implements ScreenCallback {
        private final ArenaNetworking.View data;
        private final AtomicBoolean selected=new AtomicBoolean();
        private volatile TextView balance;
        public Cards(ArenaNetworking.View data){this.data=data;}
        @Override public boolean isPauseScreen(){return false;}
        @Override public boolean shouldBlurBackground(){return true;}
        @Override public View onCreateView(LayoutInflater inflater,ViewGroup container,DataSet saved){
            Context context=requireContext();FrameLayout root=new FrameLayout(context);
            LinearLayout panel=new LinearLayout(context);panel.setOrientation(LinearLayout.VERTICAL);panel.setGravity(Gravity.CENTER);
            panel.setPadding(panel.dp(20),panel.dp(16),panel.dp(20),panel.dp(16));
            root.addView(panel,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
            panel.addView(text(context,"选择一项锻体",26,0xfffaf3e4),wrap());
            TextView subtitle=text(context,ForgeClient.tier(data.tier)+"锻造  ·  已支付 "+data.cost+" 金币",13,ForgeClient.color(data.tier));panel.addView(subtitle,wrap());
            balance=text(context,"剩余金币 "+data.gold+"   ·   三选一，单局永久叠加",12,0xffd9b87a);panel.addView(balance,wrap());
            LinearLayout row=new LinearLayout(context);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER);row.setClipChildren(false);
            row.setPadding(0,row.dp(18),0,row.dp(10));
            for(int i=0;i<data.options.size();i++){
                ForgeOption option=ForgeOption.byId(data.options.get(i));final int index=i;
                LinearLayout card=new LinearLayout(context);card.setOrientation(LinearLayout.VERTICAL);card.setGravity(Gravity.CENTER_HORIZONTAL);
                card.setPadding(card.dp(15),card.dp(16),card.dp(15),card.dp(15));card.setClickable(true);
                card.setTag("forge_choice_"+i);
                ShapeDrawable background=new ShapeDrawable();background.setColor(0xf0111926);background.setCornerRadius(card.dp(14));background.setStroke(card.dp(2),ForgeClient.color(data.tier));card.setBackground(background);
                var size=new LinearLayout.LayoutParams(card.dp(196),card.dp(304));size.leftMargin=card.dp(9);size.rightMargin=card.dp(9);row.addView(card,size);
                card.addView(text(context,ForgeClient.tier(data.tier)+" · 属性锻造",12,ForgeClient.color(data.tier)),wrap());
                TextView icon=text(context,option.symbol,42,ForgeClient.color(data.tier));var iconSize=new LinearLayout.LayoutParams(-1,card.dp(92));card.addView(icon,iconSize);
                TextView name=text(context,option.title,20,0xfff7f4ed);name.setTextStyle(1);card.addView(name,wrap());
                TextView effect=text(context,data.descriptions.get(i),14,ForgeClient.color(data.tier));var effectSize=new LinearLayout.LayoutParams(-1,-2);effectSize.topMargin=card.dp(14);card.addView(effect,effectSize);
                TextView detail=text(context,option.enchantment()?"自动附加到对应装备\n换装、死亡后自动补回":"立即生效\n与职业及海克斯属性共存",12,0xffa4afc1);var detailSize=new LinearLayout.LayoutParams(-1,-2);detailSize.topMargin=card.dp(14);card.addView(detail,detailSize);
                card.addView(new View(context),new LinearLayout.LayoutParams(1,0,1));
                card.addView(text(context,"点击选择",13,0xffe8deca),wrap());
                card.setOnHoverListener((v,event)->{if(event.getAction()==9){v.setTranslationY(-v.dp(6));background.setColor(0xf0223043);}else if(event.getAction()==10){v.setTranslationY(0);background.setColor(0xf0111926);}return false;});
                card.setOnClickListener(v->{if(selected.compareAndSet(false,true))MinecraftClient.getInstance().execute(()->ForgeClient.choose(data.offer,index));});
            }
            panel.addView(row,wrap());
            panel.addView(text(context,"本局锻造累计",12,0xffe3c48a),wrap());
            for(String line:data.summary)panel.addView(text(context,line,11,0xffaeb9ca),wrap());
            TextView hint=text(context,"Esc 暂时关闭 · 回到泉水按 B 继续选择，不会再次扣钱",11,0xff8e9aaf);var hintSize=wrap();hintSize.topMargin=panel.dp(12);panel.addView(hint,hintSize);
            return root;
        }
        void refreshGold(long gold){TextView label=balance;if(label!=null)label.post(()->label.setText("剩余金币 "+gold+"   ·   三选一，单局永久叠加"));}
        private static LinearLayout.LayoutParams wrap(){return new LinearLayout.LayoutParams(-2,-2);}
        private static TextView text(Context context,String value,int size,int color){TextView view=new TextView(context);view.setText(value);view.setTextSize(size);view.setTextColor(color);view.setGravity(Gravity.CENTER);return view;}
    }
}
