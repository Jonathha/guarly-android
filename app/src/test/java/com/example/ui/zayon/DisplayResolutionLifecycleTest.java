package com.example.ui.zayon;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Looper;
import com.zayon.optimize.core.ZyCore;
import com.zayon.optimize.overlay.OverlayService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.Implementation;
import static org.junit.Assert.*;

/** Actual resolution transaction owner with deterministic shell observations, not a real device. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, application=Application.class, shadows={DisplayResolutionLifecycleTest.Runtime.class,DisplayResolutionLifecycleTest.Backend.class,
        DisplayResolutionLifecycleTest.Core.class, DisplayResolutionLifecycleTest.Admission.class})
public class DisplayResolutionLifecycleTest {
    private static final String A="com.example.gamea", B="com.example.gameb";
    private static final String OWNER_A="fixture-a", OWNER_B="fixture-b";
    private static final int[] ORIGINAL={720,1600,300}, TARGET_A={648,1440,270}, TARGET_B={720,1600,330};
    private static final Pattern TARGET=Pattern.compile("wm size (reset|[0-9]+x[0-9]+) && wm density (reset|[0-9]+)");
    private static final Pattern RESTORE=Pattern.compile("wm size (reset|[0-9]+x[0-9]+); rs=\\$\\?; wm density (reset|[0-9]+)");
    private static volatile int[] state;
    private static volatile boolean unavailable, authorised, revokeOnRead, cloudAvailable;
    private static volatile Object admission;
    private static volatile String admittedTarget;
    private Context context;
    private SharedPreferences prefs;

    @Implements(className = "com.example.cloud.ui.CloudUiRuntime")
    public static class Runtime {
        private static final CloudGameEffects EFFECTS = new com.example.cloud.features.RealCloudGameEffects();
        @Implementation protected static CloudGameEffects gameEffectsOrNull() {
            return cloudAvailable ? EFFECTS : null;
        }
    }
    @Implements(ZyCore.class) public static class Core {
        @Implementation protected static void __staticInitializer__(){}
    }
    @Implements(OverlayService.class) public static class Admission {
        @Implementation protected static Object captureGameResolutionAccess(String target){
            return authorised && target.equals(admittedTarget) ? admission : null;
        }
        @Implementation protected static boolean gameResolutionAccessAllowed(String target, Object token){
            return authorised && target.equals(admittedTarget) && token == admission;
        }
    }
    private static final ShellBackend SHELL=new ShellBackend(){
        public int a(){return 3;}
        public iu b(String command){
            if(unavailable)return new iu(iu.UNAVAILABLE,"");
            if(command.equals(ResolutionShellState.QUERY)){
                if(revokeOnRead){authorised=false;revokeOnRead=false;}
                return new iu(observation());
            }
            // Only a mutation worker or explicit rollback may change the fixture, never a watchdog registration.
            if(command.startsWith("umask 022")){
                Matcher m=TARGET.matcher(command);
                if(!m.find())return new iu(1,"");
                change(m.group(1),m.group(2));
            } else if(command.startsWith("wm size ")){
                Matcher m=RESTORE.matcher(command);
                if(!m.find())return new iu(1,"");
                change(m.group(1),m.group(2));
            } else if(command.contains("then echo CHANGED; else echo UNCHANGED"))return new iu("CHANGED");
            else if(command.startsWith("cat ")&&command.endsWith(".actual"))return new iu(observation());
            return new iu("");
        }
        public byte[] c(String command){return null;}
        public ShellProcessHandle d(String command,ShellLineCallback cb,Runnable end){return null;}
    };
    private static void change(String size,String dpi){
        int[] s=ORIGINAL.clone();
        if(!size.equals("reset")){String[] dimensions=size.split("x");s[0]=Integer.parseInt(dimensions[0]);s[1]=Integer.parseInt(dimensions[1]);}
        if(!dpi.equals("reset"))s[2]=Integer.parseInt(dpi);
        state=s;
    }
    private static String observation(){
        int[] s=state;
        return "Physical size: 720x1600\n"+(s[0]==720&&s[1]==1600?"":"Override size: "+s[0]+"x"+s[1]+"\n")
                +"Physical density: 300\n"+(s[2]==300?"":"Override density: "+s[2]+"\n");
    }
    @Implements(PrivilegeManager.class) public static class Backend {
        @Implementation protected void __constructor__(Context context){}
        @Implementation protected static PrivilegeManager e(Context context){return new PrivilegeManager(context);}
        @Implementation protected ShellBackend n(){return unavailable?null:SHELL;}
        @Implementation protected ArrayList<ShellBackend> c(){ArrayList<ShellBackend> entries=new ArrayList<>();if(!unavailable)entries.add(SHELL);return entries;}
        @Implementation protected void b(PrivilegeStateListener listener){}
    }
    private void drain() throws Exception {
        DisplayResolutionApplier.d.submit(()->{}).get(20,TimeUnit.SECONDS);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }
    private static void clearProcessScope() throws Exception {
        Field field=DisplayResolutionApplier.class.getDeclaredField("desiredGame");field.setAccessible(true);field.set(null,null);
    }
    @Before public void setup() throws Exception {
        context=RuntimeEnvironment.getApplication();prefs=DisplayResolutionApplier.i(context);
        drain();clearProcessScope();prefs.edit().clear().commit();state=ORIGINAL.clone();unavailable=false;authorised=true;revokeOnRead=false;cloudAvailable=true;
    }
    @After public void teardown() throws Exception {
        drain();clearProcessScope();prefs.edit().clear().commit();unavailable=false;cloudAvailable=true;
    }
    private void enter(String pkg,String owner) throws Exception {
        if (!pkg.equals(admittedTarget) || admission == null) { admittedTarget=pkg;admission=new Object(); }
        authorised=true;
        DisplayResolutionApplier.enterGameSession(context,pkg,owner);drain();
    }
    private void leave(String owner) throws Exception {DisplayResolutionApplier.leaveGameSession(context,owner);drain();}
    private void preview(int[] target,String owner,String token) throws Exception {
        AtomicReference<Boolean> answer=new AtomicReference<>();
        DisplayResolutionApplier.previewGame(target[0],target[1],target[2],token,owner,(ok,missing)->answer.set(ok),context);
        drain();assertEquals(Boolean.TRUE,answer.get());assertArrayEquals(target,state);
    }
    private void keep(String owner,String token) throws Exception {
        AtomicReference<Boolean> answer=new AtomicReference<>();
        DisplayResolutionApplier.confirmGamePreview(context,token,owner,(ok,missing)->answer.set(ok));
        drain();assertEquals(Boolean.TRUE,answer.get());
    }
    @Test public void confirmedChoicesAreIndependentAndRestoreOnLeaveOrSwitch() throws Exception {
        enter(A,OWNER_A);preview(TARGET_A,OWNER_A,"trial-a");keep(OWNER_A,"trial-a");
        assertNotNull(prefs.getString("guarly_wm_profile:"+A,null));leave(OWNER_A);
        assertArrayEquals(ORIGINAL,state);assertFalse(DisplayResolutionApplier.needsRecovery(context));
        enter(A,OWNER_A);assertArrayEquals(TARGET_A,state);
        enter(B,OWNER_B);assertArrayEquals(ORIGINAL,state);
        preview(TARGET_B,OWNER_B,"trial-b");keep(OWNER_B,"trial-b");
        leave(OWNER_A);assertArrayEquals(TARGET_B,state); // stale controller cannot restore B
        leave(OWNER_B);assertArrayEquals(ORIGINAL,state);
        enter(A,OWNER_A);assertArrayEquals(TARGET_A,state);
        enter(B,OWNER_B);assertArrayEquals(TARGET_B,state);
    }
    @Test public void abandonedPreviewAndExplicitResetDoNotSaveAFalseProfile() throws Exception {
        enter(A,OWNER_A);preview(TARGET_A,OWNER_A,"unconfirmed");leave(OWNER_A);
        assertArrayEquals(ORIGINAL,state);assertNull(prefs.getString("guarly_wm_profile:"+A,null));
        enter(A,OWNER_A);preview(TARGET_A,OWNER_A,"confirmed");keep(OWNER_A,"confirmed");
        AtomicReference<Boolean> answer=new AtomicReference<>();
        DisplayResolutionApplier.resetGameResolution(context,OWNER_A,(ok,missing)->answer.set(ok));drain();
        assertEquals(Boolean.TRUE,answer.get());assertArrayEquals(ORIGINAL,state);
        assertNull(prefs.getString("guarly_wm_profile:"+A,null));leave(OWNER_A);
        enter(A,OWNER_A);assertArrayEquals(ORIGINAL,state);
    }
    @Test public void abandonedProcessRestoresFromOriginalAndReentryReapplies() throws Exception {
        enter(A,OWNER_A);preview(TARGET_A,OWNER_A,"process");keep(OWNER_A,"process");
        clearProcessScope();DisplayResolutionApplier.recover(context,null);drain();
        assertArrayEquals(ORIGINAL,state);assertFalse(DisplayResolutionApplier.needsRecovery(context));
        enter(A,"new-process");assertArrayEquals(TARGET_A,state);
    }
    @Test public void revokedAdmissionCannotMutateAndCanStillRestore() throws Exception {
        enter(A,OWNER_A);revokeOnRead=true;
        AtomicReference<Boolean> answer=new AtomicReference<>();
        DisplayResolutionApplier.previewGame(TARGET_A[0],TARGET_A[1],TARGET_A[2],"revoked",OWNER_A,
                (ok,missing)->answer.set(ok),context);drain();
        assertEquals(Boolean.FALSE,answer.get());assertArrayEquals(ORIGINAL,state);
        assertNull(prefs.getString("guarly_wm_profile:"+A,null));
        leave(OWNER_A);enter(A,OWNER_A);preview(TARGET_A,OWNER_A,"allowed");keep(OWNER_A,"allowed");
        authorised=false;leave(OWNER_A);assertArrayEquals(ORIGINAL,state);
        assertFalse(DisplayResolutionApplier.needsRecovery(context));
    }
    @Test public void replacedAdmissionCannotUseOldScope() throws Exception {
        enter(A,OWNER_A);admission=new Object();
        AtomicReference<Boolean> answer=new AtomicReference<>();
        DisplayResolutionApplier.previewGame(TARGET_A[0],TARGET_A[1],TARGET_A[2],"stale",OWNER_A,
                (ok,missing)->answer.set(ok),context);drain();
        assertEquals(Boolean.FALSE,answer.get());assertArrayEquals(ORIGINAL,state);
        DisplayResolutionApplier.enterGameSession(context,A,OWNER_A);drain();
        preview(TARGET_A,OWNER_A,"fresh");keep(OWNER_A,"fresh");
    }
    @Test public void hostEndRestoresEvenWithoutCloudCloseAndIgnoresOldAdmission() throws Exception {
        enter(A,OWNER_A);preview(TARGET_A,OWNER_A,"host-a");keep(OWNER_A,"host-a");
        Object old = admission;
        authorised=false;DisplayResolutionApplier.endHostGameSession(context,old);drain();
        assertArrayEquals(ORIGINAL,state);
        enter(B,OWNER_B);preview(TARGET_B,OWNER_B,"host-b");keep(OWNER_B,"host-b");
        DisplayResolutionApplier.endHostGameSession(context,old);drain();
        assertArrayEquals(TARGET_B,state);
        Object current=admission;authorised=false;
        DisplayResolutionApplier.endHostGameSession(context,current);drain();
        assertArrayEquals(ORIGINAL,state);
    }
    @Test public void missingCloudFeatureDoesNotReapplyButHostRestoresWithoutIt() throws Exception {
        enter(A,OWNER_A);preview(TARGET_A,OWNER_A,"cloud-profile");keep(OWNER_A,"cloud-profile");
        String profile = prefs.getString("guarly_wm_profile:"+A,null);
        assertNotNull(profile);
        cloudAvailable=false;
        leave(OWNER_A);
        assertArrayEquals(ORIGINAL,state);
        assertFalse(DisplayResolutionApplier.needsRecovery(context));
        enter(A,"without-cloud");
        assertArrayEquals(ORIGINAL,state);
        assertFalse(DisplayResolutionApplier.needsRecovery(context));
        assertEquals(profile,prefs.getString("guarly_wm_profile:"+A,null));
        leave("without-cloud");
        cloudAvailable=true;
        enter(A,"verified-cloud");
        assertArrayEquals(TARGET_A,state);
    }

    @Test public void matchingExternalSavedProfileIsNeverClaimedAsAppOwned() throws Exception {
        enter(A,OWNER_A);preview(TARGET_A,OWNER_A,"profile");keep(OWNER_A,"profile");
        leave(OWNER_A);state=TARGET_A.clone(); // another actor now controls display
        enter(A,"external-matching-profile");
        assertArrayEquals(TARGET_A,state);
        assertFalse(DisplayResolutionApplier.needsRecovery(context));
        leave("external-matching-profile");
        assertArrayEquals(TARGET_A,state);
    }

    @Test public void unavailableTransportKeepsOldOriginalUntilRecovery() throws Exception {
        enter(A,OWNER_A);preview(TARGET_A,OWNER_A,"offline");keep(OWNER_A,"offline");
        unavailable=true;leave(OWNER_A);assertTrue(DisplayResolutionApplier.needsRecovery(context));
        assertNotNull(prefs.getString("guarly_wm_original_v1",null));
        enter(B,OWNER_B);assertArrayEquals(TARGET_A,state);
        assertEquals(OWNER_A,prefs.getString("guarly_wm_game_owner",null));
        unavailable=false;leave(OWNER_B);DisplayResolutionApplier.recover(context,null);drain();
        assertArrayEquals(ORIGINAL,state);assertFalse(DisplayResolutionApplier.needsRecovery(context));
    }
}
