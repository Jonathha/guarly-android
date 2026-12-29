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

/** Actual GfxProfileApplier with simulated shell/driver replies; not a physical game test. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=Application.class,shadows={CloudResourceFixture.ShadowRuntime.class,TextureApplyFlowTest.Core.class,TextureApplyFlowTest.Shell.class})
public class TextureApplyFlowTest {
    static final String GAME="com.dts.freefireth";
    static final String PROPERTY="debug.angle.feature_overrides_enabled";
    static final String ORIGINAL="oldFeature", LEVEL4="oldFeature:forceTextureLodOffset4";
    static String override, pkgs, values;
    static boolean supported, authorization, failInitial, failApply, skipMutation, failRestore, ignoreRestore, missingLegacy, nativeRestoreMissing;
    static int applyCount, restoreCount;
    @Implements(ZyCore.class)
    public static class Core {
        @Implementation protected static void __staticInitializer__() {}
        @Implementation protected static boolean vxState(){return supported;}
        @Implementation protected static int vxReason(){return 0;}
        @Implementation protected static void vxHint(int i){}
        @Implementation protected static boolean premiumVerified(){return authorization;}
        @Implementation protected static boolean featureActive(int i){return authorization;}
        @Implementation protected static String vxCmd(int code,int a,int b,int c,String s,String ignored){
            switch(code){
                case 0:return "echo @c; getprop "+PROPERTY+"; echo @z";
                case 1:return "settings put global angle_gl_driver_selection_pkgs "+s+"; settings put global angle_gl_driver_selection_values angle; ";
                case 3:return "setprop "+PROPERTY+" '"+(a==4?LEVEL4:"oldFeature:forceTextureLodOffset3")+"'; ";
                case 4:return nativeRestoreMissing?"":"setprop "+PROPERTY+" '"+(s==null?"":s)+"'; ";
                default:return "";
            }
        }
    }

    @Implements(PrivilegeManager.class)
    public static class Shell {
        @Implementation protected void __constructor__(Context context){}
        @Implementation protected iu l(String command){
            if(command.startsWith("echo @c;")||command.startsWith("v=$(getprop"))return failInitial?new iu(3,"@c\n"+override+"\n@z"):new iu("@c\n"+override+"\n@z");
            if(command.startsWith("v=$(settings get global angle_gl_driver_selection_pkgs"))return new iu("@b\n"+pkgs+"\n@e");
            if(command.startsWith("v=$(settings get global angle_gl_driver_selection_values"))return new iu("@b\n"+values+"\n@e");
            if(command.startsWith("if [ -f /data/local/tmp/zayon_oa")&&command.contains("echo @b"))
                return missingLegacy?new iu(""):new iu("@b\n"+(command.contains("zayon_oap")?"com.previous":"native")+"\n@e");
            if(command.startsWith("(setprop")||command.startsWith("(settings")){
                restoreCount++;
                if(!ignoreRestore&&!failRestore){override=ORIGINAL;pkgs="com.previous";values="native";}
                return new iu(failRestore?1:0,"");
            }
            if(command.contains("settings put global angle_gl_driver_selection_pkgs "+GAME+";")){
                applyCount++;
                if(!skipMutation&&!failApply){override=command.contains("forceTextureLodOffset4")?LEVEL4:"oldFeature:forceTextureLodOffset3";pkgs=GAME;values="angle";}
                return new iu(failApply?2:0,"");
            }
            return new iu("");
        }
    }
    private Context ctx;
    private PrivilegeManager p;
    private SharedPreferences keep;
    @Before public void setup(){
        ctx=RuntimeEnvironment.getApplication();
        keep=ctx.getSharedPreferences("zayon_gfx_keep",0);
        keep.edit().clear().commit();
        override=ORIGINAL;pkgs="com.previous";values="native";
        supported=true;authorization=true;failInitial=false;failApply=false;skipMutation=false;failRestore=false;ignoreRestore=false;missingLegacy=false;nativeRestoreMissing=false;
        applyCount=restoreCount=0;
        GfxProfileApplier.i=0;
        p=new PrivilegeManager(ctx);
    }
    private GfxGameConfig config(int level){GfxGameConfig c=new GfxGameConfig();c.k=true;c.m=level;return c;}
    @Test public void extremeConfirmsOnlyWithActualReadback(){
        GfxProfileApplier.m(ctx,p,GAME,config(4));
        assertEquals(1,applyCount);assertTrue(keep.getBoolean("textureAccepted",false));
        assertEquals(ORIGINAL,keep.getString("o_c",null));
        assertEquals("com.previous",keep.getString("o_a",null));
        assertEquals("native",keep.getString("o_b",null));
    }
    @Test public void exitZeroButNoMutationDoesNotConfirm(){
        skipMutation=true;GfxProfileApplier.m(ctx,p,GAME,config(4));
        assertEquals(1,applyCount);assertFalse(keep.getBoolean("textureAccepted",false));
        assertTrue(keep.getBoolean("applied",false));
    }
    @Test public void cacheDriftRepeatsAfterConfirmedRestore(){
        GfxProfileApplier.m(ctx,p,GAME,config(4));
        assertTrue(keep.getBoolean("textureAccepted",false));
        override="different";GfxProfileApplier.m(ctx,p,GAME,config(4));
        assertEquals(2,applyCount);assertEquals(1,restoreCount);assertTrue(keep.getBoolean("textureAccepted",false));
    }
    @Test public void cachedReadbackMatchingDoesNotApplyAgain(){
        GfxProfileApplier.m(ctx,p,GAME,config(4));GfxProfileApplier.m(ctx,p,GAME,config(4));
        assertEquals(1,applyCount);assertEquals(0,restoreCount);
    }
    @Test public void failedRestoreRetainsBackupAndInvalidatesAccepted(){
        GfxProfileApplier.m(ctx,p,GAME,config(4));failRestore=true;
        assertFalse(GfxProfileApplier.t(p,keep));assertTrue(keep.getBoolean("applied",false));
        assertFalse(keep.getBoolean("textureAccepted",false));assertEquals(ORIGINAL,keep.getString("o_c",null));
    }
    @Test public void exitZeroButRestoreMismatchesRetainsBackup(){
        GfxProfileApplier.m(ctx,p,GAME,config(4));ignoreRestore=true;
        assertFalse(GfxProfileApplier.t(p,keep));assertEquals("com.previous",keep.getString("o_a",null));
    }
    @Test public void successfulRestoreClearsOnlyAfterReadback(){
        GfxProfileApplier.m(ctx,p,GAME,config(4));
        assertTrue(GfxProfileApplier.t(p,keep));assertFalse(keep.getBoolean("applied",false));
        assertFalse(keep.contains("o_c"));assertEquals(ORIGINAL,override);assertEquals("com.previous",pkgs);
    }
    @Test public void failedInitialQueryDoesNotApply(){failInitial=true;GfxProfileApplier.m(ctx,p,GAME,config(4));assertEquals(0,applyCount);assertFalse(keep.getBoolean("applied",false));}
    @Test public void supportFailureDoesNotApply(){supported=false;GfxProfileApplier.m(ctx,p,GAME,config(4));assertEquals(0,applyCount);}
    @Test public void blockModeAuthorizationPreserved(){authorization=false;GfxProfileApplier.m(ctx,p,GAME,config(3));assertEquals(0,applyCount);}
    @Test public void legacyMissingBackupDoesNotDeleteGlobals(){
        keep.edit().putBoolean("applied",true).putBoolean("textureAccepted",true).putInt("mask",3).putString("o_c",ORIGINAL).commit();
        missingLegacy=true;
        assertFalse(GfxProfileApplier.t(p,keep));assertEquals(0,restoreCount);assertTrue(keep.getBoolean("applied",false));
    }
    @Test public void restoreAvailableWithoutNativeGenerator(){
        GfxProfileApplier.m(ctx,p,GAME,config(4));nativeRestoreMissing=true;
        assertTrue(GfxProfileApplier.t(p,keep));assertEquals(1,restoreCount);
    }
}
