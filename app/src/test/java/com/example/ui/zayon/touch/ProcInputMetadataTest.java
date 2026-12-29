package com.example.ui.zayon.touch;

import org.junit.Test;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static org.junit.Assert.*;

public final class ProcInputMetadataTest {
    private static String row(String name,String vendor,String product,String handlers) {
        return "I: Bus=0018 Vendor="+vendor+" Product="+product+" Version=0100\n"
            +"N: Name=\""+name+"\"\nP: Phys=\nS: Sysfs=/devices/platform/input/input4\nU: Uniq=\n"
            +"H: Handlers="+handlers+" \nB: PROP=2\nB: EV=b\nB: KEY=0 0 ff\nB: ABS=2608000\n\n";
    }
    private static ProcInputMetadata parse(String s){return ProcInputMetadata.parse(s.getBytes(StandardCharsets.UTF_8));}
    private static ProcInputMetadata.Read read(String s){return ProcInputMetadata.Read.fromBytes(s.getBytes(StandardCharsets.UTF_8));}
    private static TouchSourceSelection.Kernel nativeTouch(String name){
        return new TouchSourceSelection.Kernel("/dev/input/event3",name,0x1234,0x5678,true,10,20,30);
    }
    private static List<TouchSourceSelection.Framework> framework(String name){
        return Collections.singletonList(new TouchSourceSelection.Framework(7,name,0x1234,0x5678,true,true,false,0,"d",3));
    }
    private static final String TOUCH=row("sec_touch","1234","5678","mouse0 event3");
    private static final String KEYS=row("gpio-keys","0000","0000","event10");
    private static final String NO_EVENT=row("no event handler","0000","0000","");
    private static final String SNAPSHOT=TOUCH+KEYS+NO_EVENT;
    private static final String[] NAMES={"event3","event10"};

    @Test public void completeExactIdentityNoSubstring() {
        ProcInputMetadata proof=parse(SNAPSHOT);
        assertNotNull(proof);
        assertTrue(proof.coversExactly(new String[]{"event10","event3"}));
        assertFalse(proof.coversExactly(new String[]{"event3"}));
        assertFalse(proof.coversExactly(new String[]{"event3","event10","event9"}));
        assertNull(proof.get("event1"));
        assertNotNull(proof.get("event10"));
        assertFalse(proof.get("event10").compatible);
        assertTrue(proof.agreesWith(nativeTouch("sec_touch")));
        assertFalse(proof.agreesWith(nativeTouch("other")));
    }

    @Test public void requiresExactStableDoubleReadAndKnownIdentity() {
        ProcInputMetadata.Read first=read(SNAPSHOT);
        List<TouchSourceSelection.Kernel> known=Arrays.asList(nativeTouch("sec_touch"),first.metadata.get("event10"));
        assertNull(first.verifyAgainst(read(SNAPSHOT),NAMES,known));
        assertEquals("input-topology-changed",first.verifyAgainst(read(KEYS+TOUCH+NO_EVENT),NAMES,known));
        assertEquals("input-topology-changed",first.verifyAgainst(read(TOUCH+KEYS.replace("gpio-keys","other")+NO_EVENT),NAMES,known));
        assertEquals("evdev-metadata-unavailable:proc-topology-incomplete",first.verifyAgainst(read(SNAPSHOT),new String[]{"event3"},known));
        assertEquals("evdev-metadata-unavailable:proc-identity-conflict",first.verifyAgainst(read(SNAPSHOT),NAMES,Arrays.asList(nativeTouch("wrong"),first.metadata.get("event10"))));
    }

    @Test public void deniedMissingMalformedAndSecondReadFailuresRemainUnavailable() {
        ProcInputMetadata.Read first=read(SNAPSHOT);
        List<TouchSourceSelection.Kernel> known=Arrays.asList(nativeTouch("sec_touch"),first.metadata.get("event10"));
        ProcInputMetadata.Read denied=ProcInputMetadata.Read.unavailable("proc-input-denied");
        assertNull(denied.metadata);
        assertEquals("evdev-metadata-unavailable:proc-input-denied",denied.verifyAgainst(first,NAMES,known));
        assertEquals("evdev-metadata-unavailable:proc-input-denied",first.verifyAgainst(denied,NAMES,known));
        ProcInputMetadata.Read missing=ProcInputMetadata.Read.unavailable("proc-input-missing");
        assertEquals("evdev-metadata-unavailable:proc-input-missing",first.verifyAgainst(missing,NAMES,known));
        assertEquals("evdev-metadata-unavailable:proc-input-read-error",first.verifyAgainst(null,NAMES,known));
        assertEquals("evdev-metadata-unavailable:proc-input-malformed",first.verifyAgainst(read("broken\n\n"),NAMES,known));
    }

    @Test public void duplicateMalformedOrIncompleteKernelRowsRejected() {
        assertNull(parse(TOUCH+row("other","9999","0000","event3")));
        assertNull(parse(row("same","1234","5678","event3 event4")));
        assertNull(parse(row("unknown","1234","5678","event003suffix")));
        assertNull(parse(row("wrong","123x","5678","event3")));
        assertNull(parse(TOUCH.substring(0,TOUCH.length()-1)));
        assertNull(parse(TOUCH.replace("N: Name=\"sec_touch\"","N: Name=\"")));
        assertNull(parse(TOUCH.replace("N: Name=\"sec_touch\"","N: Name=\"\"")));
        assertNull(parse(TOUCH.replace("H: Handlers=mouse0 event3 ","H: Handlers=mouse0 event3 \nH: Handlers=event8 ")));
        assertNull(parse(TOUCH.replace("B: PROP=2\n","")));
        assertNull(parse(TOUCH.replace("B: EV=b","B: EV=b\nB: EV=1")));
        assertNull(ProcInputMetadata.parse(new byte[]{(byte)0xff,'\n','\n'}));
        assertNull(ProcInputMetadata.parse(new byte[ProcInputMetadata.MAX_BYTES+1]));
    }

    @Test public void actualLinuxFormatWithoutEventHandlerDoesNotBecomeCandidate() {
        // Captured /proc/bus/input/devices record on local cloud Linux host.
        // Phys/Sysfs/Uniq omitted (irrelevant to this identity parser).
        String power="I: Bus=0019 Vendor=0000 Product=0001 Version=0000\n"
                +"N: Name=\"Power Button\"\nP: Phys=[redacted]\nS: Sysfs=[redacted]\nU: Uniq=[redacted]\n"
                +"H: Handlers=kbd \nB: PROP=0\nB: EV=3\nB: KEY=8000 10000000000000 0\n\n";
        ProcInputMetadata proof=parse(TOUCH+power);
        assertNotNull(proof);
        assertTrue(proof.coversExactly(new String[]{"event3"}));
        assertNull(proof.get("event0"));
    }

    @Test public void deniedUnrelatedMayDisambiguateButTargetAndAmbiguityAreRejected() {
        ProcInputMetadata proof=parse(SNAPSHOT);
        assertTrue(TouchSourceSelection.choose(Arrays.asList(nativeTouch("sec_touch"),proof.get("event10")),framework("sec_touch"),0).ok());
        ProcInputMetadata collision=parse(TOUCH+row("sec_touch","1234","5678","event10"));
        assertEquals("evdev-identity-ambiguous",TouchSourceSelection.choose(Arrays.asList(nativeTouch("sec_touch"),collision.get("event10")),framework("sec_touch"),0).reason);
        assertEquals("evdev-capability-unavailable",TouchSourceSelection.choose(Collections.singletonList(proof.get("event3")),framework("sec_touch"),0).reason);
        TouchSourceSelection.Kernel explicit=new TouchSourceSelection.Kernel("/dev/input/event3","sec_touch",0x1234,0x5678,false,true,10,20,30);
        assertEquals("evdev-direct-type-b-incompatible",TouchSourceSelection.choose(Collections.singletonList(explicit),framework("sec_touch"),0).reason);
    }
}
