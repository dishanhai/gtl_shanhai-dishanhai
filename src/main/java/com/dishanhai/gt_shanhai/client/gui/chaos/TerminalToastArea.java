package com.dishanhai.gt_shanhai.client.gui.chaos;
import java.lang.reflect.Field;
import java.util.BitSet;
import java.util.List;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;

/** Forge 1.20.1 exposes no public occupied-slot query. A single read-only layout adapter;
 * never add, remove or alter toasts. Read on the render thread while the screen is visible only. */
final class TerminalToastArea {
    static final TerminalLayout.SceneRect EMPTY=new TerminalLayout.SceneRect(0,0,0,0);
    private static Field field(Class<?> type,String dev,String game){
        try{Field f;try{f=type.getDeclaredField(dev);}catch(NoSuchFieldException e){f=type.getDeclaredField(game);}return f.trySetAccessible()?f:null;}
        catch(ReflectiveOperationException|SecurityException ex){return null;}
    }
    private static final Field SLOTS=field(ToastComponent.class,"occupiedSlots","f_242998_"),VISIBLE=field(ToastComponent.class,"visible","f_94915_");
    private static final ClassValue<Field> TOAST=new ClassValue<>(){protected Field computeValue(Class<?> c){return field(c,"toast","f_94931_");}};
    static TerminalLayout.SceneRect viewport(ToastComponent manager,int sw){
        try{
            int slots=SLOTS==null?5:((BitSet)SLOTS.get(manager)).length();if(slots==0)return EMPTY;int width=160;
            if(VISIBLE!=null)for(Object i:(List<?>)VISIBLE.get(manager)){var handle=TOAST.get(i.getClass());if(handle!=null)width=Math.max(width,((Toast)handle.get(i)).width());}
            return new TerminalLayout.SceneRect(Math.max(0,sw-width),0,Math.min(sw,width),Math.min(5,slots)*32);
        }catch(ReflectiveOperationException|ClassCastException ex){return new TerminalLayout.SceneRect(Math.max(0,sw-160),0,Math.min(160,sw),160);}
    }
    private TerminalToastArea(){}
}
