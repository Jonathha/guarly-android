package com.example.ui.zayon;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import com.zayon.optimize.core.ZyCore;
import java.util.ArrayList;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.Implementation;
import static org.junit.Assert.*;

/** Captures real profile decisions with simulated native/shell results; not GPU proof. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, application=Application.class, shadows={CloudResourceFixture.ShadowRuntime.class,
        GraphicsNativeCapabilityTest.Core.class,GraphicsNativeCapabilityTest.Backend.class})
public final class GraphicsNativeCapabilityTest {
    private static final String GAME="com.example.testgame";
    static int queryFailure,queries,generated,applyExit,restoreExit,refreshFailure;
    static boolean verified,missingCommand,missingRefreshReadback;
    static int requestedRate,observedRate;
    static int[] arguments;
    static final List<String> commands=new ArrayList<>();
    @Implements(ZyCore.class) public static class Core {
        @Implementation protected static void __staticInitializer__(){}
        @Implementation protected static boolean premiumVerified(){
            queries++;
            if(queryFailure==1)throw new IllegalStateException("simulated native check failure");
            if(queryFailure==2)throw new UnsatisfiedLinkError("simulated missing native method");
            return verified;
        }
        @Implementation protected static String ovCmd(int a,int b,int c,int d,String e,String f){
            if(a==1) {
                if(refreshFailure==1)return null;
                if(refreshFailure==2)return "";
                if(refreshFailure==3)throw new UnsatisfiedLinkError("simulated refresh backend loss");
                requestedRate=b;
                return "refresh; ";
            }
            if(a==20&&b<=2)return "restore-"+b+"; ";
            return a==6?"fixed; ":a==25?"restore-fixed; ":"";
        }
        @Implementation protected static String gfxPremiumCmd(int a,int b,int c){
            generated++;arguments=new int[]{a,b,c};
            return missingCommand?null:"native-controls; ";
        }
    }
    @Implements(PrivilegeManager.class) public static class Backend {
        @Implementation protected void __constructor__(Context context){}
        @Implementation protected static PrivilegeManager e(Context context){return new PrivilegeManager(context);}
        @Implementation protected ShellBackend n(){
            return new ShellBackend(){
                public int a(){return 3;}
                public iu b(String command){return new iu("");}
                public byte[] c(String command){return null;}
                public ShellProcessHandle d(String command,ShellLineCallback cb,Runnable end){return null;}
            };
        }
        @Implementation protected iu l(String command){
            if (command.equals(GfxProfileApplier.REFRESH_READBACK))
                return new iu(missingRefreshReadback ? "null\nnull" : observedRate+".0\n"+observedRate+".0");
            // Durable snapshot reads are independent of dispatch and readback.
            if (command.startsWith("settings get system ") || command.startsWith("settings get global "))
                return new iu("null");
            if (command.contains("refresh; ") && applyExit == 0) observedRate=requestedRate;
            commands.add(command);
            return new iu(command.startsWith("restore-")?restoreExit:applyExit,"");
        }
    }
    Context context;SharedPreferences state;
    @Before public void setup(){
        context=RuntimeEnvironment.getApplication();
        for(String name : new String[]{"zayon_gfx","zayon_gfx_state","zayon_gfx_keep","zayon_hemat_baterai"})
            context.getSharedPreferences(name,0).edit().clear().commit();
        state=context.getSharedPreferences("zayon_gfx_state",0);
        queryFailure=queries=generated=applyExit=restoreExit=refreshFailure=0;verified=false;missingCommand=false;missingRefreshReadback=false;requestedRate=observedRate=0;arguments=null;commands.clear();
    }
    boolean apply(GfxGameConfig profile){
        context.getSharedPreferences("zayon_gfx",0).edit().putString(GAME,profile.e()).commit();
        return GfxProfileApplier.c(context,GAME,()->false);
    }
    @Test public void unrelatedGraphicsDoesNotAskNativePremiumOrGenerateNeutralCommand(){
        queryFailure=2;
        GfxGameConfig p=new GfxGameConfig();p.i=true;
        assertTrue(apply(p));assertEquals(0,queries);assertEquals(0,generated);
        assertEquals(256,state.getInt("mask",0));assertEquals(List.of("fixed; "),commands);
    }
    @Test public void deniedLegacyFlagsAreNeverSentWithSaturation(){
        GfxGameConfig p=new GfxGameConfig();p.f=true;p.j=2;p.b=14;
        assertTrue(apply(p));assertEquals(1,queries);assertEquals(1,generated);
        assertArrayEquals(new int[]{14,0,0},arguments);assertEquals(2,state.getInt("mask",0));
    }
    @Test public void unavailableVerificationDoesNotPreventOtherGraphics(){
        queryFailure=2;GfxGameConfig p=new GfxGameConfig();p.f=true;p.j=2;p.i=true;
        assertTrue(apply(p));assertEquals(1,queries);assertEquals(0,generated);
        assertEquals(256,state.getInt("mask",0));assertEquals(List.of("fixed; "),commands);
    }
    @Test public void actualLegacyAuthorizationRetainsOriginalParametersAndMask(){
        verified=true;GfxGameConfig p=new GfxGameConfig();p.f=true;p.j=2;
        assertTrue(apply(p));assertArrayEquals(new int[]{10,1,2},arguments);
        assertEquals(16|512,state.getInt("mask",0));
    }
    @Test public void absentNativeCommandDoesNotClaimThoseControlsWereApplied(){
        verified=true;missingCommand=true;GfxGameConfig p=new GfxGameConfig();p.f=true;p.j=2;p.i=true;
        assertTrue(apply(p));assertEquals(256,state.getInt("mask",0));
        assertEquals(List.of("fixed; "),commands);
    }
    @Test public void failedApplyAndRestoreRetainBackupUntilSuccessfulCompensation(){
        GfxGameConfig p=new GfxGameConfig();p.i=true;applyExit=1;
        assertFalse(apply(p));assertTrue(state.getBoolean("applied",false));
        assertTrue(state.getBoolean("commandPending",false));
        assertEquals(256,state.getInt("mask",0));
        restoreExit=1;
        GfxProfileApplier.u(context,PrivilegeManager.e(context),state);
        assertTrue(state.getBoolean("applied",false));
        restoreExit=0;
        GfxProfileApplier.u(context,PrivilegeManager.e(context),state);
        assertFalse(state.getBoolean("applied",false));
        assertEquals(List.of("fixed; ","restore-fixed; ","restore-fixed; "),commands);
    }
    @Test public void samePackageRetryRestoresFailedCommandBeforeReapplying(){
        GfxGameConfig p=new GfxGameConfig();p.i=true;
        applyExit=iu.UNKNOWN;assertFalse(apply(p));assertTrue(state.getBoolean("commandPending",false));
        restoreExit=1;applyExit=0;
        assertFalse(apply(p));assertEquals(List.of("fixed; ","restore-fixed; "),commands);
        assertTrue(state.getBoolean("commandPending",false));
        restoreExit=0;assertTrue(apply(p));assertFalse(state.contains("commandPending"));
        assertEquals(List.of("fixed; ","restore-fixed; ","restore-fixed; ","fixed; "),commands);
    }
    @Test public void refreshFailureOrEmptyNativeCommandDoesNotReportSuccess(){
        for(int failure : new int[]{1,2,3}) {
            refreshFailure=failure;
            assertFalse(GfxProfileApplier.updateRefreshRate(context,GAME,90));
            assertFalse(state.getBoolean("applied",false));
            assertTrue(commands.isEmpty());
        }
        refreshFailure=0;
        assertTrue(GfxProfileApplier.updateRefreshRate(context,GAME,90));
        assertEquals(List.of("refresh; "),commands);
        assertEquals(1,state.getInt("mask",0));assertFalse(state.contains("commandPending"));
    }
    @Test public void unavailableRefreshDoesNotAbandonIndependentGraphics() {
        for (int failure : new int[]{1,2,3}) {
            refreshFailure=failure;commands.clear();state.edit().clear().commit();
            GfxGameConfig profile=new GfxGameConfig();profile.a=90;profile.i=true;
            assertTrue(apply(profile));
            assertEquals(List.of("fixed; "),commands);
            assertEquals(256,state.getInt("mask",0));
            assertEquals(0,GfxProfileApplier.confirmedRefreshRate(context,GAME));
        }
    }
    @Test public void directRefreshWithoutCommandDoesNotClaimAnotherControlAsRefresh() {
        GfxGameConfig profile=new GfxGameConfig();profile.i=true;
        context.getSharedPreferences("zayon_gfx",0).edit().putString(GAME,profile.e()).commit();
        refreshFailure=1;
        assertFalse(GfxProfileApplier.updateRefreshRate(context,GAME,90));
        assertEquals(List.of("fixed; "),commands);
        assertEquals(256,state.getInt("mask",0));
        assertEquals(0,GfxProfileApplier.confirmedRefreshRate(context,GAME));
        refreshFailure=0;
        assertTrue(GfxProfileApplier.updateRefreshRate(context,GAME,90));
        assertEquals(90,GfxProfileApplier.confirmedRefreshRate(context,GAME));
        refreshFailure=1;
        assertFalse(GfxProfileApplier.updateRefreshRate(context,GAME,120));
        assertEquals(90,GfxProfileApplier.confirmedRefreshRate(context,GAME));
    }
    @Test public void successfulExitWithoutSettingReadbackDoesNotConfirmRefresh() {
        missingRefreshReadback=true;
        assertFalse(GfxProfileApplier.updateRefreshRate(context,GAME,90));
        assertEquals(0,GfxProfileApplier.confirmedRefreshRate(context,GAME));
        assertEquals(1,state.getInt("mask",0)); // possible write still owns restoration
        assertFalse(state.contains("commandPending"));
    }
    @Test public void batteryLimitRetainsChoiceWithoutClaimingDispatch() {
        context.getSharedPreferences("zayon_hemat_baterai",0).edit().putBoolean("on",true).commit();
        assertTrue(GfxProfileApplier.updateRefreshRate(context,GAME,90));
        assertTrue(commands.isEmpty());
        assertEquals(90,GfxProfileApplier.n(context,GAME).a);
        assertEquals(0,GfxProfileApplier.confirmedRefreshRate(context,GAME));
    }
    @Test public void refreshRestoreFailureRetainsSnapshotAndNextAttemptActuallyRestores(){
        GfxGameConfig p=new GfxGameConfig();p.i=true;assertTrue(apply(p));
        assertTrue(GfxProfileApplier.updateRefreshRate(context,GAME,90));
        state.edit().putString("o_peak","60").putString("o_min","30").putString("o_user","0").commit();
        restoreExit=1;
        assertFalse(GfxProfileApplier.updateRefreshRate(context,GAME,0));
        assertEquals(257,state.getInt("mask",0));assertEquals("60",state.getString("o_peak",null));
        assertTrue(state.getBoolean("commandPending",false));
        restoreExit=0;assertTrue(GfxProfileApplier.updateRefreshRate(context,GAME,0));
        assertEquals(256,state.getInt("mask",0));assertFalse(state.contains("o_peak"));
        assertFalse(state.contains("commandPending"));
        assertEquals(List.of("fixed; ","refresh; ","restore-0; restore-1; restore-2; ",
                "restore-0; restore-1; restore-2; restore-fixed; ","fixed; "),commands);
    }
    @Test public void directRefreshUnknownResultMarksPendingAndDoesNotRetryAutomatically(){
        GfxGameConfig p=new GfxGameConfig();p.i=true;assertTrue(apply(p));
        applyExit=iu.UNKNOWN;assertFalse(GfxProfileApplier.updateRefreshRate(context,GAME,90));
        assertEquals(List.of("fixed; ","refresh; "),commands);assertEquals(257,state.getInt("mask",0));
        assertTrue(state.getBoolean("commandPending",false));
    }
    @Test public void uiCapabilityUsesVerifiedNativeStateAndSurvivesFailures(){
        assertFalse(GfxProfileApplier.legacyGraphicsControlsAvailable());
        verified=true;assertTrue(GfxProfileApplier.legacyGraphicsControlsAvailable());
        queryFailure=1;assertFalse(GfxProfileApplier.legacyGraphicsControlsAvailable());
        queryFailure=2;assertFalse(GfxProfileApplier.legacyGraphicsControlsAvailable());
    }
}
