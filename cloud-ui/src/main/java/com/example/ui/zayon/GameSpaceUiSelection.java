package com.example.ui.zayon;

import com.example.ui.zayon.gamespace.CloudGameSpaceScreen;
import com.example.ui.zayon.gamespace.GsCardModel;
import java.util.ArrayList;

/** Existing graphics-page selection list, owned by the cloud screen controller. */
public final class GameSpaceUiSelection {
    public final CloudGameSpaceScreen i;
    public GameSpaceUiSelection(CloudGameSpaceScreen screen) { this.i = screen; }
    public ArrayList c() {
        ArrayList arrayList = new ArrayList();
        ArrayList arrayList2 = ((CloudGameSpaceScreen) this.i).V;
        int size = arrayList2.size();
        int i = 0;
        while (i < size) {
            Object obj = arrayList2.get(i);
            i++;
            arrayList.add(((GsCardModel) obj).a);
        }
        return arrayList;
    }
}
