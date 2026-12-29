package com.example.ui.zayon.touch;

import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

/** Exact structural equality only. A missing/incomplete stamp is never cached. */
final class TouchTopologyFingerprint {
    private final List<Object> entries=new ArrayList<>();
    private final Map<String,long[]> eventNodes=new HashMap<>();
    void event(String name,long dev,long inode,long rdev,int mode,int uid,int gid,long ctime){
        // A duplicate path cannot establish a unique node identity.
        if(eventNodes.containsKey(name))eventNodes.put(name,null);
        else eventNodes.put(name,new long[]{dev,inode,rdev});
        entries.add("event");entries.add(name);entries.add(dev);entries.add(inode);entries.add(rdev);
        entries.add(mode);entries.add(uid);entries.add(gid);entries.add(ctime);
    }
    void framework(int id,String name,String descriptor,int vendor,int product,int sources,
                   boolean enabled,boolean virtual,int generation,boolean touch,
                   float xmin,float xmax,float ymin,float ymax,int display){
        entries.add("framework");entries.add(id);entries.add(name);entries.add(descriptor);
        entries.add(vendor);entries.add(product);entries.add(sources);entries.add(enabled);
        entries.add(virtual);entries.add(generation);entries.add(touch);
        entries.add(xmin);entries.add(xmax);entries.add(ymin);entries.add(ymax);entries.add(display);
    }
    boolean eventMatches(String path,long dev,long inode,long rdev){
        if(path==null||!path.matches("/dev/input/event[0-9]{1,5}"))return false;
        long[] actual=eventNodes.get(path.substring("/dev/input/".length()));
        return actual!=null&&actual[0]==dev&&actual[1]==inode&&actual[2]==rdev;
    }
    boolean same(TouchTopologyFingerprint other){return other!=null&&entries.equals(other.entries);}
}
