package com.example.ui.zayon.touch;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** ASCII diagnostic only; never uses device names, IDs, or touch events. */
final class TouchProbeDiagnostics {
    private static final int FAILURE_MAGIC=0x31465447;
    private static final String[] EVDEV={"unknown","arguments","open","fstat","not-char","ioctl-id",
            "ioctl-name","name-malformed","internal"};
    private static final String[] UINPUT={"not-attempted","open-ok","open","fstat","not-char",
            "version-ioctl","version-unsupported"};
    private TouchProbeDiagnostics() {}
    static String evdev(byte[] data){
        if(data==null||data.length!=12)return "no-detail";
        ByteBuffer b=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        if(b.getInt()!=FAILURE_MAGIC)return "no-detail";
        int stage=b.getInt(),err=b.getInt();
        if(stage<=0||stage>=EVDEV.length||err<0||err>4095)return "no-detail";
        return EVDEV[stage]+":errno="+err;
    }
    private static String uinputPath(int stage,int err,int version){
        if(stage<0||stage>=UINPUT.length||err<0||err>4095||version<0)return "no-detail";
        String result=UINPUT[stage]+":errno="+err;
        if(stage==1||stage==6)result+=":version="+version;
        return result;
    }
    static String uinput(int[] data){
        if(data==null||data.length!=6)return "no-detail";
        return "dev="+uinputPath(data[0],data[1],data[2])+
                ";input-dev="+uinputPath(data[3],data[4],data[5]);
    }
    static String terminalMetadata(String original,String event,byte[] data,String sysfs,int[] uinput){
        // Only append to the original non-transient evdev metadata reason.
        if(original==null||!original.startsWith("evdev-metadata-unavailable")
                ||event==null||!event.matches("event[0-9]{1,5}"))return original;
        return original+";"+event+";native="+evdev(data)+";sysfs="+sysfs+";uinput="+uinput(uinput);
    }
}
