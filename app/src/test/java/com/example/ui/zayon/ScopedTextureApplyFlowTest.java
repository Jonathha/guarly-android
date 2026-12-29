package com.example.ui.zayon;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import com.zayon.optimize.core.ZyCore;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.Implementation;
import static org.junit.Assert.*;

/** Real GfxProfileApplier state machine with simulated platform/shell responses, not GPU evidence. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,application=Application.class,shadows={CloudResourceFixture.ShadowRuntime.class,ScopedTextureApplyFlowTest.Core.class,ScopedTextureApplyFlowTest.Shell.class})
public class ScopedTextureApplyFlowTest {
    private static final String GAME="com.example.testgame";
    private static final String[] BEFORE={"com.other.app","native","otherFeature"};
    private static String[] current;
    private static int writes;
    private static boolean skipApply,globalAll;
    @Implements(ZyCore.class) public static class Core {
        @Implementation protected static void __staticInitializer__(){}
        @Implementation protected static boolean vxState(){return true;}
        @Implementation protected static boolean premiumVerified(){return false;}
        @Implementation protected static boolean featureActive(int code){return false;}
        @Implementation protected static void vxHint(int value){}
        @Implementation protected static int vxReason(){return 0;}
        @Implementation protected static String vxCmd(int code,int a,int b,int c,String s,String t){
            throw new AssertionError("API 35 texture must not need old native commands");
        }
    }
    @Implements(PrivilegeManager.class) public static class Shell {
        @Implementation protected void __constructor__(Context context){}
        @Implementation protected iu l(String command){
            if(command.equals("settings get global angle_gl_driver_all_angle"))return new iu(globalAll?"1":"0");
            for(int i=0;i<AngleTextureProfile.KEYS.length;i++){
                if(command.startsWith("v=$(settings get global "+AngleTextureProfile.KEYS[i]+")"))
                    return new iu("@b\n"+current[i]+"\n@e");
            }
            AngleTextureProfile plan=AngleTextureProfile.create(GAME,4,true,true,BEFORE[0],BEFORE[1],BEFORE[2]);
            if(command.equals(AngleTextureProfile.apply(plan.before,plan.after))){
                writes++;if(!skipApply)current=plan.after.clone();return new iu("");
            }
            if(command.equals(AngleTextureProfile.restore(plan.before,plan.after))){
                current=plan.before.clone();return new iu("");
            }
            return new iu(""); // watchdog start/stop
        }
    }
    Context context; SharedPreferences prefs; PrivilegeManager shell;
    @Before public void setup(){
        context=RuntimeEnvironment.getApplication();
        prefs=context.getSharedPreferences("zayon_gfx_keep",0);prefs.edit().clear().commit();
        current=BEFORE.clone();writes=0;skipApply=false;globalAll=false;GfxProfileApplier.i=0;
        shell=new PrivilegeManager(context);
    }
    private GfxGameConfig profile(){GfxGameConfig p=new GfxGameConfig();p.k=true;p.m=4;p.n=true;p.o=true;return p;}
    @Test public void applyWithoutNativeEntitlementAndRollback(){
        GfxProfileApplier.m(context,shell,GAME,profile());
        assertEquals(1,writes);assertTrue(prefs.getBoolean("textureAccepted",false));
        assertEquals("otherFeature,forceTextureLodOffset4:forceNearestFiltering:forceNearestMipFiltering",current[2]);
        GfxProfileApplier.m(context,shell,GAME,profile());assertEquals(1,writes);
        assertTrue(GfxProfileApplier.t(shell,prefs));assertArrayEquals(BEFORE,current);
        assertFalse(prefs.getBoolean("applied",false));
    }
    @Test public void exitZeroWithoutSettingMutationDoesNotConfirm(){
        skipApply=true;GfxProfileApplier.m(context,shell,GAME,profile());
        assertEquals(1,writes);assertFalse(prefs.getBoolean("textureAccepted",false));assertArrayEquals(BEFORE,current);
    }
    @Test public void globalAngleDoesNotPretendPerPackageFeatureApplied(){
        globalAll=true;GfxProfileApplier.m(context,shell,GAME,profile());assertEquals(0,writes);
        assertFalse(prefs.getBoolean("textureAccepted",false));assertArrayEquals(BEFORE,current);
    }
}
