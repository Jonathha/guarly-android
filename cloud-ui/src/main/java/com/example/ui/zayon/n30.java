package com.example.ui.zayon;

import android.view.LayoutInflater;
import android.os.Handler;
import android.view.animation.PathInterpolator;
import java.util.ArrayList;
import com.example.ui.zayon.gamespace.CloudGameSpaceScreen;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import com.example.guarly.cloud.resources.R;
import com.example.ui.zayon.gamespace.GameEntry;
import com.example.ui.zayon.gamespace.GsCardModel;
import com.example.ui.zayon.gamespace.GsCardView;
import java.util.ArrayList;
import java.util.List;

/* JADX INFO: loaded from: ORIGINAIS/Zayon_v1.0.6(14)_src/smali/n30.smali */
public final class n30 extends RecyclerView.Adapter<m30> {
    public final List c;
    public final GameSpaceActivityBridge d;
    public int e;

    public n30(ArrayList arrayList, GameSpaceActivityBridge x00Var) {
        this.c = arrayList;
        this.d = x00Var;
    }

    @Override // androidx.recyclerview.widget.RecyclerView.Adapter
    public final int getItemCount() {
        return this.c.size();
    }

    @Override // androidx.recyclerview.widget.RecyclerView.Adapter
    public final void onBindViewHolder(m30 m30Var, int i) {
        GsCardView gsCardView = m30Var.u;
        ViewGroup.LayoutParams layoutParams = gsCardView.getLayoutParams();
        int i2 = this.e;
        if (i2 > 0 && layoutParams.width != i2) {
            layoutParams.width = i2;
            gsCardView.setLayoutParams(layoutParams);
        }
        GsCardModel p30Var = (GsCardModel) this.c.get(i);
        GsCardModel p30Var2 = gsCardView.D;
        if (p30Var2 != null && p30Var2.c == gsCardView) {
            p30Var2.c = null;
        }
        gsCardView.D = p30Var;
        p30Var.c = gsCardView;
        GameEntry f00Var = p30Var.a;
        ((TextView) gsCardView.findViewById(com.example.guarly.cloud.resources.R.id.gs_card_name)).setText(f00Var.b);
        gsCardView.E.setText(f00Var.d);
        gsCardView.a();
        gsCardView.setOnClickListener(v -> selectCard(m30Var));
    }

    @Override // androidx.recyclerview.widget.RecyclerView.Adapter
    public final m30 onCreateViewHolder(ViewGroup viewGroup, int i) {
        return new m30((GsCardView) LayoutInflater.from(viewGroup.getContext()).inflate(com.example.guarly.cloud.resources.R.layout.item_gs_card, viewGroup, false));
    }

    @Override // androidx.recyclerview.widget.RecyclerView.Adapter
    public final void onViewRecycled(m30 m30Var) {
        GsCardView gsCardView = m30Var.u;
        GsCardModel p30Var = gsCardView.D;
        if (p30Var != null && p30Var.c == gsCardView) {
            p30Var.c = null;
        }
        gsCardView.D = null;
    }
    private void selectCard(m30 m30Var) {
                int iG = m30Var.getBindingAdapterPosition();
                if (iG != -1) {
                    CloudGameSpaceScreen gameSpaceActivity = this.d.a;
                    Handler handler = gameSpaceActivity.F;
                    ArrayList arrayList = gameSpaceActivity.V;
                    if (iG != gameSpaceActivity.X && iG >= 0 && iG < arrayList.size()) {
                        handler.removeCallbacks(gameSpaceActivity.e0);
                        gameSpaceActivity.X = iG;
                        int i = gameSpaceActivity.Y;
                        if (i >= 0 && i < arrayList.size()) {
                            ((GsCardModel) arrayList.get(gameSpaceActivity.Y)).b();
                        }
                        gameSpaceActivity.Y = iG;
                        GsCardModel p30Var = (GsCardModel) arrayList.get(iG);
                        p30Var.b();
                        int i2 = 0;
                        while (i2 < arrayList.size()) {
                            ((GsCardModel) arrayList.get(i2)).c(i2 == gameSpaceActivity.X, true);
                            i2++;
                        }
                        gameSpaceActivity.w();
                        gameSpaceActivity.M.postOnAnimation(new l10(gameSpaceActivity, iG, p30Var, 0));
                        FloatValueTween xkVar = gameSpaceActivity.c0;
                        PathInterpolator pathInterpolator = AnimInterpolators.h;
                        xkVar.c(0.0f, 160L, pathInterpolator);
                        gameSpaceActivity.d0.c(gameSpaceActivity.G * 8.0f, 250L, AnimInterpolators.a);
                        gameSpaceActivity.b0.c(0.0f, 450L, pathInterpolator);
                        l10 l10Var = new l10(gameSpaceActivity, p30Var, iG);
                        gameSpaceActivity.e0 = l10Var;
                        handler.postDelayed(l10Var, 170L);
                    }
                }
    }
}
