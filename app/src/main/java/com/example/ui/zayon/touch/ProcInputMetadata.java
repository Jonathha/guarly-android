package com.example.ui.zayon.touch;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Strict metadata-only view of Linux /proc/bus/input/devices.
 * It can disambiguate a node that cannot be opened; it never authorizes
 * that node as the physical touch source. */
final class ProcInputMetadata {
    static final int MAX_BYTES = 256 * 1024;
    private static final Pattern IDS = Pattern.compile(
            "I: Bus=[0-9a-fA-F]{4} Vendor=([0-9a-fA-F]{4}) Product=([0-9a-fA-F]{4}) Version=[0-9a-fA-F]{4}");
    private static final Pattern EVENT = Pattern.compile("event[0-9]{1,5}");
    private final byte[] raw;
    private final Map<String,TouchSourceSelection.Kernel> nodes;

    private ProcInputMetadata(byte[] raw, Map<String,TouchSourceSelection.Kernel> nodes) {
        this.raw=raw.clone();
        this.nodes=nodes;
    }

    static final class Read {
        final ProcInputMetadata metadata;
        final String reason;
        private Read(ProcInputMetadata metadata,String reason){this.metadata=metadata;this.reason=reason;}
        static Read fromBytes(byte[] bytes) {
            ProcInputMetadata metadata=parse(bytes);
            return new Read(metadata,metadata==null?"proc-input-malformed":"ok");
        }
        static Read unavailable(String reason) {return new Read(null,reason);}
        String failureCode(){return metadata==null?"evdev-metadata-unavailable:"+reason:null;}
        // Return null only when both reads and all known identities establish
        // the same complete kernel metadata snapshot.
        String verifyAgainst(Read confirmed,String[] names,List<TouchSourceSelection.Kernel> known) {
            if(metadata==null)return failureCode();
            if(!metadata.coversExactly(names))return "evdev-metadata-unavailable:proc-topology-incomplete";
            for(TouchSourceSelection.Kernel kernel:known)
                if(!metadata.agreesWith(kernel))return "evdev-metadata-unavailable:proc-identity-conflict";
            if(confirmed==null)return "evdev-metadata-unavailable:proc-input-read-error";
            if(confirmed.metadata==null)return confirmed.failureCode();
            return metadata.sameSnapshot(confirmed.metadata)?null:"input-topology-changed";
        }
    }

    static ProcInputMetadata parse(byte[] bytes) {
        if(bytes==null||bytes.length==0||bytes.length>MAX_BYTES)return null;
        String source=new String(bytes,StandardCharsets.UTF_8);
        if(!Arrays.equals(bytes,source.getBytes(StandardCharsets.UTF_8))
                ||!source.endsWith("\n\n")||source.indexOf('\r')>=0||source.indexOf('\0')>=0)return null;
        Map<String,TouchSourceSelection.Kernel> result=new HashMap<>();
        for(String block:source.split("\n\n",-1)) {
            if(block.isEmpty())continue;
            String[] lines=block.split("\n",-1);
            // Linux prints the ordered fixed fields before its B: capability bitmaps.
            // Unknown or duplicated fields cannot establish an exact record identity.
            if(lines.length<7)return null;
            Matcher ids=IDS.matcher(lines[0]);
            if(!ids.matches()||lines[1].length()<"N: Name=\"\"".length()||!lines[1].startsWith("N: Name=\"")||!lines[1].endsWith("\"")
                    ||!lines[2].startsWith("P: Phys=")||!lines[3].startsWith("S: Sysfs=")
                    ||!lines[4].startsWith("U: Uniq=")||!lines[5].startsWith("H: Handlers="))return null;
            String name=lines[1].substring("N: Name=\"".length(),lines[1].length()-1);
            String handlers=lines[5].substring("H: Handlers=".length()).trim();
            String event=null;
            for(String handler:handlers.isEmpty()?new String[0]:handlers.split("[ \\t]+")) {
                if(handler.startsWith("event")) {
                    if(!EVENT.matcher(handler).matches()||event!=null)return null;
                    event=handler;
                }
            }
            Set<String> seenBitmaps=new HashSet<>();
            for(int i=6;i<lines.length;i++) {
                String line=lines[i];
                if(!line.matches("B: [A-Z0-9_]+=[0-9a-fA-F]+(?: [0-9a-fA-F]+)*"))return null;
                int equal=line.indexOf('=');
                if(!seenBitmaps.add(line.substring(0,equal)))return null;
            }
            if(!seenBitmaps.contains("B: PROP")||!seenBitmaps.contains("B: EV"))return null;
            if(event==null)continue;
            if(name.isEmpty())return null;
            int vendor=Integer.parseInt(ids.group(1),16),product=Integer.parseInt(ids.group(2),16);
            TouchSourceSelection.Kernel kernel=new TouchSourceSelection.Kernel(
                    "/dev/input/"+event,name,vendor,product,false,0,0,0);
            if(result.put(event,kernel)!=null)return null;
        }
        return result.isEmpty()?null:new ProcInputMetadata(bytes,result);
    }

    TouchSourceSelection.Kernel get(String event) {return nodes.get(event);}
    boolean coversExactly(String[] eventNames) {
        return eventNames!=null&&nodes.keySet().equals(new HashSet<>(Arrays.asList(eventNames)));
    }
    boolean agreesWith(TouchSourceSelection.Kernel known) {
        if(known==null||known.path==null||!known.path.startsWith("/dev/input/"))return false;
        TouchSourceSelection.Kernel actual=nodes.get(known.path.substring("/dev/input/".length()));
        return actual!=null&&actual.path.equals(known.path)&&actual.name.equals(known.name)
                &&actual.vendor==known.vendor&&actual.product==known.product;
    }
    boolean sameSnapshot(ProcInputMetadata other) {
        return other!=null&&Arrays.equals(raw,other.raw);
    }
}
