package com.example.ui.zayon;

import org.junit.Test;
import static org.junit.Assert.*;

public class OverlayEditorGeometryTest {
    // Android editor bounds in dp: wide landscapes, small phones, cutouts and split-screen.
    private static final float[][] VIEWPORTS = {
            {8,8,792,352}, {8,8,352,632}, {43,8,658,252},
            {8,38,352,600}, {24,18,312,188}, {8,8,128,120},
            {8,8,1272,712}
    };

    @Test public void bothPanelsStayWithinSafeViewport() {
        for (float[] v: VIEWPORTS) {
            for (float[] panel : new float[][]{{264,214,1.25f},{460,296,1f}}) {
                float scale=OverlayEditorGeometry.fitScale(panel[2],panel[0],panel[1],v[2]-v[0],v[3]-v[1]);
                assertTrue(scale>0 && scale<=panel[2]);
                float w=panel[0]*scale, h=panel[1]*scale;
                for (float desired : new float[]{-100,0,36,100,10000}) {
                    float x=OverlayEditorGeometry.anchor(desired,v[0],v[2],w);
                    float y=OverlayEditorGeometry.anchor(desired,v[1],v[3],h);
                    assertTrue(x>=v[0] && y>=v[1]);
                    assertTrue(x+w<=v[2]+.001f && y+h<=v[3]+.001f);
                    // The same inverse transform must position edge controls and sliders.
                    for (float value : new float[]{0,14,panel[0]/2,panel[0],panel[0]-20}) {
                        assertEquals(x+value,OverlayEditorGeometry.local(x+value*scale,x,scale),.001f);
                    }
                    for (float value : new float[]{0,12,panel[1]/2,panel[1],panel[1]-13}) {
                        assertEquals(y+value,OverlayEditorGeometry.local(y+value*scale,y,scale),.001f);
                    }
                }
            }
        }
    }

    @Test public void standardLandscapeRetainsOriginalSizes() {
        assertEquals(1.25f,OverlayEditorGeometry.fitScale(1.25f,264,214,784,344),0f);
        assertEquals(1f,OverlayEditorGeometry.fitScale(1f,460,296,784,344),0f);
    }

    @Test public void statusNeverOverlapsPanelAndFitsViewport() {
        for (float[] v: VIEWPORTS) {
            for (float[] panel : new float[][]{{264,214,1.25f},{460,296,1f}}) {
                float scale=OverlayEditorGeometry.fitScale(panel[2],panel[0],panel[1],v[2]-v[0],v[3]-v[1]);
                float w=panel[0]*scale,h=panel[1]*scale;
                for(float xDesired:new float[]{v[0],v[2]/2,v[2]}) {
                    for(float yDesired:new float[]{v[1],v[3]/2,v[3]}) {
                        float x=OverlayEditorGeometry.anchor(xDesired,v[0],v[2],w);
                        float y=OverlayEditorGeometry.anchor(yDesired,v[1],v[3],h);
                        for(float width:new float[]{60,Math.min(200,v[2]-v[0])}) {
                            float[] pos=OverlayEditorGeometry.status(v[0],v[1],v[2],v[3],x,y,w,h,width,26.5f);
                            if(pos==null) continue; // inline title; no additional overlay
                            assertTrue(pos[0]>=v[0] && pos[1]>=v[1]);
                            assertTrue(pos[0]+width<=v[2] && pos[1]+26.5f<=v[3]);
                            assertTrue(pos[0]+width+6<=x || pos[0]>=x+w+6 ||
                                       pos[1]+26.5f+6<=y || pos[1]>=y+h+6);
                        }
                    }
                }
            }
        }
        assertNull(OverlayEditorGeometry.status(8,8,312,188,8,8,304,180,60,26.5f));
        assertNotNull(OverlayEditorGeometry.status(8,8,792,352,450,8,330,267.5f,60,26.5f));
    }
}
