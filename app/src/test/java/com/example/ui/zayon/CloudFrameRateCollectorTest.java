package com.example.ui.zayon;

import android.app.Application;
import android.content.Context;
import com.example.cloud.features.RealCloudFrameRatePolicy;
import com.example.cloud.ui.CloudFrameRatePolicy;
import com.example.cloud.ui.CloudUiRuntime;
import com.example.license.GameSpaceSession;
import java.time.Duration;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.Implementation;
import org.robolectric.shadows.ShadowSystemClock;
import static org.junit.Assert.*;

/** Real collector, controlled shell output and protected generation grants; not physical FPS. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, application=Application.class, shadows={
        CloudFrameRateCollectorTest.Backend.class,
        CloudFrameRateCollectorTest.Runtime.class,
        CloudFrameRateCollectorTest.Session.class})
public final class CloudFrameRateCollectorTest {
    private static final String TARGET="com.example.testgame";
    private static CloudFrameRatePolicy policy;
    private static boolean granted, replaceDuringShell;
    private static int reads, invocations;
    private static long revision, newest;
    private mx collector;

    @Implements(CloudUiRuntime.class) public static class Runtime {
        @Implementation protected static CloudFrameRatePolicy frameRatePolicyOrNull() { return policy; }
        private static final CloudGameEffects EFFECTS = new com.example.cloud.features.RealCloudGameEffects();
        @Implementation protected static CloudGameEffects gameEffectsOrNull() { return EFFECTS; }
    }

    @Implements(GameSpaceSession.class) public static class Session {
        @Implementation protected static long activityRevision() { return revision; }
        @Implementation protected static boolean activityAccess(long expected) { return granted && revision==expected; }
    }

    @Implements(PrivilegeManager.class) public static class Backend {
        @Implementation protected void __constructor__(Context context) {}
        @Implementation protected static PrivilegeManager e(Context context) { return new PrivilegeManager(context); }
        @Implementation protected ShellBackend n() {
            return new ShellBackend() {
                public int a(){return 2;}
                public iu b(String command){return new iu("");}
                public byte[] c(String command){return null;}
                public ShellProcessHandle d(String command,ShellLineCallback cb,Runnable end){return null;}
            };
        }
        @Implementation protected iu l(String command) {
            reads++;
            if (command.equals("dumpsys -t 2 SurfaceFlinger --list")) {
                return new iu("SurfaceView[" + TARGET + "/.Game](BLAST)\n");
            }
            assertEquals("dumpsys -t 2 SurfaceFlinger --latency 'SurfaceView[" + TARGET + "/.Game](BLAST)'", command);
            if (replaceDuringShell) revision++;
            StringBuilder data=new StringBuilder("16666666\n");
            for(long time:new long[]{newest-1_000_000_000L,newest-700_000_000L,newest-400_000_000L,newest-200_000_000L,newest}) {
                data.append(time).append(" ").append(time).append(" ").append(time).append("\n");
            }
            return new iu(data.toString());
        }
    }

    @Before public void setup() {
        ShadowSystemClock.advanceBy(Duration.ofSeconds(10));
        newest=System.nanoTime()-10_000_000L;
        granted=true;replaceDuringShell=false; reads=invocations=0;revision=1;
        policy=new RealCloudFrameRatePolicy();
        collector=new mx(RuntimeEnvironment.getApplication(),TARGET);
    }

    @Test public void actualCollectorUsesDelegateSuffixAndRejectsRepeatedFrames() {
        policy=(frames,now)->{invocations++;return new CloudFrameRatePolicy.Result(2,5);};
        assertEquals(5,collector.e());assertEquals(1,invocations);assertEquals(2,reads);
        assertEquals(-1,collector.e());assertEquals(2,invocations);assertEquals(3,reads);
    }

    @Test public void actualCloudImplementationAndMalformedDelegate() {
        assertEquals(4,collector.e());
        policy=(frames,now)->new CloudFrameRatePolicy.Result(2,300);
        newest+=1_000_000L;
        ShadowSystemClock.advanceBy(Duration.ofMillis(1));
        assertEquals(4,collector.e());
    }

    @Test public void absentModuleOrGrantNeverReadsShell() {
        policy=null;
        assertEquals(-1,collector.e());
        granted=false;policy=new RealCloudFrameRatePolicy();
        assertEquals(-1,collector.e());assertEquals(0,reads);
    }

    @Test public void replacedGrantDuringShellOrCalculationRejectsSample() {
        policy=(frames,now)->{invocations++;return new CloudFrameRatePolicy.Result(2,5);};
        replaceDuringShell=true;
        assertEquals(-1,collector.e());assertEquals(0,invocations);
        replaceDuringShell=false;
        policy=(frames,now)->{revision++;return new CloudFrameRatePolicy.Result(2,5);};
        assertEquals(-1,collector.e());
        policy=new RealCloudFrameRatePolicy();
        assertEquals(4,collector.e());
    }
}
