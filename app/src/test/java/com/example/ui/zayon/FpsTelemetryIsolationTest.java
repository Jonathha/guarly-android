package com.example.ui.zayon;

import android.app.Application;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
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
import static org.robolectric.Shadows.shadowOf;

/** Simulated failing telemetry providers exercise the real fg0 poll, not physical FPS. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, application=Application.class, shadows={CloudResourceFixture.ShadowRuntime.class,
        FpsTelemetryIsolationTest.Core.class,
        FpsTelemetryIsolationTest.Backend.class,
        FpsTelemetryIsolationTest.Frames.class})
public final class FpsTelemetryIsolationTest {
    static int cpuFailure, gpuFailure, fpsFailure, reads, opens;
    static int sample, closed;
    static boolean streamAvailable;
    static ShellLineCallback receiver;
    @Implements(ZyCore.class) public static class Core {
        @Implementation protected static void __staticInitializer__() {}
        @Implementation protected static String ovCmd(int a,int b,int c,int d,String e,String f) {
            int failure = b == 2 ? cpuFailure : gpuFailure;
            if(failure==1)return null;
            if(failure==2)throw new IllegalStateException("simulated native failure");
            if(failure==3)throw new UnsatisfiedLinkError("simulated missing native method");
            return b==2?"cpu":"gpu";
        }
    }
    @Implements(PrivilegeManager.class) public static class Backend {
        @Implementation protected void __constructor__(Context context) {}
        @Implementation protected static PrivilegeManager e(Context context) {
            return new PrivilegeManager(context);
        }
        @Implementation protected ShellBackend n() {
            return new ShellBackend(){
                public int a(){return 2;}
                public iu b(String command){return new iu("");}
                public byte[] c(String command){return null;}
                public ShellProcessHandle d(String command,ShellLineCallback cb,Runnable end){return null;}
            };
        }
        @Implementation protected iu l(String command){return new iu("cpu 100 200 300 400");}
        @Implementation protected ShellProcessHandle p(String command,ShellLineCallback cb,Runnable end){
            opens++;
            if(gpuFailure==4)throw new IllegalStateException("simulated remote process creation failure");
            if(!streamAvailable)return null;
            receiver=cb;
            return new ShellProcessHandle() {
                public boolean alive(){return true;}
                public void close(){closed++;}
            };
        }
    }
    @Implements(mx.class) public static class Frames {
        @Implementation protected int e(){
            reads++;
            if(fpsFailure==1)throw new IllegalStateException("simulated frame-query failure");
            if(fpsFailure==2)throw new UnsatisfiedLinkError("simulated sampling backend loss");
            return sample;
        }
    }
    Context context;
    fg0 monitor;
    ik cpu;
    @Before public void setup(){
        cpuFailure=gpuFailure=fpsFailure=reads=opens=closed=0;sample=58;streamAvailable=false;receiver=null;
        context=RuntimeEnvironment.getApplication();
        monitor=new fg0(context,"com.example.testgame",(values,status)->{});
        monitor.j=true;monitor.s=10;
        cpu=new ik(context);
    }
    @Test public void missingGpuCommandDoesNotPreventPeriodicFrameReads(){
        gpuFailure=1;
        monitor.startGameSpaceGpu(10);
        assertEquals(0,opens);
        monitor.pollMetrics(10,7,true,cpu);
        assertEquals(58,monitor.h[5]);
        sample=49;monitor.pollMetrics(10,7,true,cpu);
        assertEquals(49,monitor.h[5]);assertEquals(2,reads);
    }
    @Test public void nativeCpuRuntimeAndGpuLinkageFailuresDoNotKillFrames(){
        cpuFailure=2;gpuFailure=3;
        monitor.startGameSpaceGpu(10);
        monitor.pollMetrics(10,7,true,cpu);
        assertEquals(-1,monitor.h[0]);assertEquals(-1,monitor.h[1]);assertEquals(58,monitor.h[5]);
        cpuFailure=3;gpuFailure=2;sample=42;
        monitor.startGameSpaceGpu(10);
        monitor.pollMetrics(10,7,true,cpu);
        assertEquals(42,monitor.h[5]);assertEquals(2,reads);
    }
    @Test public void nullCpuCommandAndRemoteGpuFailureDoNotKillFrames(){
        cpuFailure=1;gpuFailure=4;
        monitor.startGameSpaceGpu(10);
        assertEquals(1,opens);
        monitor.pollMetrics(10,7,true,cpu);
        assertEquals(-1,monitor.h[0]);assertEquals(58,monitor.h[5]);assertEquals(1,reads);
    }
    @Test public void failedFrameSampleStaysUnknownThenRecoversWithoutRestart(){
        monitor.pollMetrics(10,4,true,cpu);assertEquals(58,monitor.h[5]);
        for(int failure : new int[]{1,2}) {
            fpsFailure=failure;monitor.pollMetrics(10,4,true,cpu);
            assertEquals(-1,monitor.h[5]);
        }
        fpsFailure=0;sample=47;monitor.pollMetrics(10,4,true,cpu);
        assertEquals(47,monitor.h[5]);assertEquals(4,reads);
    }
    @Test public void staleOrStoppedPollDoesNotReadOrPublish(){
        monitor.pollMetrics(9,7,true,cpu);
        monitor.startGameSpaceGpu(9);
        monitor.k=true;monitor.pollMetrics(10,7,true,cpu);
        monitor.k=false;monitor.j=false;monitor.pollMetrics(10,7,true,cpu);
        assertEquals(0,reads);assertEquals(0,opens);assertEquals(-1,monitor.h[5]);
    }
    @Test public void gpuUsesActualStreamAndNeverRelabelsRam() {
        monitor.h[1]=88;
        monitor.pollMetrics(10,2,false,cpu);
        assertEquals(-1,monitor.h[1]);
        streamAvailable=true;
        monitor.n=new Handler(Looper.getMainLooper());
        monitor.startGameSpaceGpu(10);
        assertNotNull(receiver);
        receiver.b("@S");receiver.b("G 61");receiver.b("@E");
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(61,monitor.h[1]);
        receiver.b("@S");receiver.b("G invalid");receiver.b("@E");
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(-1,monitor.h[1]);
        monitor.c();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1,closed);
        receiver.b("@S");receiver.b("G 99");receiver.b("@E");
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(-1,monitor.h[1]);
    }

    @Test public void cpuRejectsMalformedAndCounterResetThenRecovers() {
        assertTrue(Float.isNaN(cpu.measuredCpu("cpu 100 200 300 400 0")));
        assertEquals(0.5f,cpu.measuredCpu("cpu 150 200 300 450 0"),0.001f);
        assertTrue(Float.isNaN(cpu.measuredCpu("cpu 150 bad 300 450 0")));
        assertTrue(Float.isNaN(cpu.measuredCpu("cpu 200 200 300 500 0")));
        assertEquals(0.5f,cpu.measuredCpu("cpu 250 200 300 550 0"),0.001f);
        assertTrue(Float.isNaN(cpu.measuredCpu("cpu 1 2 3 4 0")));
        assertEquals(0.5f,cpu.measuredCpu("cpu 6 2 3 9 0"),0.001f);
        assertNull(ik.counters("cpu 1 2 -3 4"));
        assertNull(ik.counters("cpu 9223372036854775807 1 2 3"));
        assertNull(ik.counters("cpu0 1 2 3 4"));
        assertArrayEquals(new long[]{4,10},ik.counters("cpu 1 2 3 4\ncpu0 2 3 4 5\nintr 99 99"));
        assertNull(ik.counters("cpu 1 2 3 4\ncpu 5 6 7 8"));

    }
}
