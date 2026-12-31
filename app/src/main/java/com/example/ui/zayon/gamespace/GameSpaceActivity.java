package com.example.ui.zayon.gamespace;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ResultReceiver;
import android.provider.Settings;
import android.view.Window;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import com.example.MainActivity;
import com.example.cloud.ui.CloudGameSpaceEntry;
import com.example.cloud.ui.CloudGameSpaceLaunchPolicy;
import com.example.cloud.ui.CloudGameSpaceLaunchPolicy.Decision;
import com.example.cloud.ui.CloudGameSpaceLaunchPolicy.Probe;
import com.example.cloud.ui.CloudUiRuntime;
import com.example.data.logs.AppLogStore;
import com.example.license.GameSpaceBilling;
import com.example.license.GameSpaceSession;
import com.example.ui.zayon.GameSpaceActionRunnable;
import com.example.ui.zayon.GameSpaceLaunchPolicyBoundary;
import com.example.ui.zayon.GameSpaceRestartProbe;
import com.example.ui.zayon.GameSpaceRestartStop;
import com.example.ui.zayon.d5;
import com.example.ui.zayon.td1;

/** Android component and native launch owner. The Game Space presentation
 * is created from the same verified cloud generation as Home. */
public class GameSpaceActivity extends AppCompatActivity {
    public static boolean V0;
    public static volatile boolean launchingOverlay;
    public boolean t0, v0, w0;
    private boolean failed;
    private long featureRevision;
    public final Handler F = new Handler(Looper.getMainLooper());
    private long launchSelectionSequence;
    private long activeLaunchSelection;
    private boolean launchSelectionPending;
    private GameSpaceRestartProbe.Request launchRestartProbe;
    private long restartProbeSequence;
    private long activeRestartProbe;
    public final GameSpaceBilling billing = new GameSpaceBilling(this);
    private CloudGameSpaceEntry presentation;
    private volatile CloudGameSpaceLaunchPolicy launchPolicy;
    private View entryDrawView;
    private ViewTreeObserver.OnPreDrawListener entryDrawListener;

    private static final String ENTRY_RESULT = "com.example.guarly.GAME_SPACE_ENTRY";
    public static void D(int i, Activity activity, String str) {
        if (activity instanceof MainActivity) {
            ((MainActivity) activity).showZayonToast(str);
        } else if (activity instanceof GameSpaceActivity) {
            GameSpaceActivity gameSpace = (GameSpaceActivity) activity;
            gameSpace.runOnUiThread(() -> {
                if (gameSpace.presentation == null || gameSpace.failed) {
                    AppLogStore.warn("gamespace", "Game Space não disponível para exibir aviso");
                    if (!gameSpace.isFinishing() && !gameSpace.isDestroyed()) {
                        Toast.makeText(gameSpace.getApplicationContext(), str, Toast.LENGTH_SHORT).show();
                    }
                } else gameSpace.showLaunchIssue(str);
            });
        } else if (activity != null) {
            // Unrelated host Activities retain their original entry-error fallback.
            activity.runOnUiThread(() -> Toast.makeText(activity, str, Toast.LENGTH_SHORT).show());
        }
    }

    public static void open(Activity activity, String pkg, Runnable onStarted) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        if (!GameSpaceSession.activityAccess(GameSpaceSession.activityRevision())) {
            D(0, activity, activity.getString(com.example.R.string.gs_session_unconfirmed));
            return;
        }
        if (!Settings.canDrawOverlays(activity)) {
            D(0, activity, activity.getString(com.example.R.string.gs_overlay_required));
            if (activity instanceof MainActivity) ((MainActivity) activity).requestGameSpaceOverlayPermission();
            return;
        }
        Intent intent = new Intent(activity, GameSpaceActivity.class);
        intent.putExtra("com.zayon.optimize.GAME_ID", pkg);
        // Dispatching the Intent does not mean that the destination was actually created.
        intent.putExtra(ENTRY_RESULT, new ResultReceiver(new Handler(Looper.getMainLooper())) {
            @Override protected void onReceiveResult(int result, Bundle data) {
                if (result == RESULT_OK && !activity.isDestroyed() && !activity.isFinishing()) {
                    onStarted.run();
                }
            }
        });
        try {
            activity.startActivity(intent);
        } catch (android.content.ActivityNotFoundException | SecurityException e) {
            android.util.Log.e("Guarly", "Game Space", e);
            com.example.data.logs.AppLogStore.error("gamespace", "Falha ao abrir Game Space", e);
            D(0, activity, activity.getString(com.example.R.string.gs_open_failed));
            return;
        }
    }

    public final void B(String str, boolean z) {
        // A restart dialog created by a former session may deliver its choice
        // during teardown. Do not hand that stale tap to billing.
        if (!canContinueLaunch()) return;
        if (GameSpaceRestartStop.pending(this, str)) {
            G(str, true);
            return;
        }
        showLaunchProgress();
        billing.authorize(str, () -> applyGraphicsAndLaunch(str, z));
    }

    private void applyGraphicsAndLaunch(String str, boolean z) {
        if (!billing.beginGraphicsPreparation()) {
            billing.cancelPrepared();
            this.w0 = false;
            setStartEnabled(true);
            clearLaunchProgress();
            return;
        }
        this.w0 = true;
        Context applicationContext = getApplicationContext();
        launchingOverlay = true;
        try {
            new Thread(new d5(this, z, applicationContext, str), "zayon-gfx-launch").start();
        } catch (RuntimeException | LinkageError error) {
            this.w0 = false;
            billing.cancelPrepared();
            billing.finishGraphicsPreparation();
            throw error;
        }
    }

    public final void requestLaunch(String str) {
        if (!canContinueLaunch() || this.w0) {
            AppLogStore.warn("gamespace", "Início ignorado: sessão local ou preparação indisponível");
            return;
        }
        long selection = ++launchSelectionSequence;
        activeLaunchSelection = selection;
        launchSelectionPending = true;
        this.w0 = true;
        if (!setStartEnabled(false)) {
            launchSelectionPending = false;
            activeLaunchSelection = 0L;
            this.w0 = false;
            return;
        }
        // Keep local selection and process detection silent until the restart
        // choice has been resolved; the confirmation notice belongs to authorization.
        if (failed || !canContinueLaunch()) {
            cancelLaunchPreflight();
            return;
        }
        AppLogStore.info("gamespace", "Preparando início do jogo (" + str + ")");
        try {
            new Thread(new GameSpaceActionRunnable(this, getApplicationContext(), str, 0, selection),
                    "zayon-play").start();
        } catch (RuntimeException | LinkageError error) {
            if (completeLaunchSelection(selection, str)) {
                AppLogStore.error("gamespace", "Não foi possível iniciar preparação local", error);
                setStartEnabled(true);
                showLaunchIssue("Não foi possível preparar o jogo. Tente novamente.");
            }
        }
    }

    private boolean canContinueLaunch() {
        return this.t0 && !this.v0 && !isFinishing() && !isDestroyed() && hasSessionAccess();
    }

    public final boolean completeLaunchSelection(long selection, String pkg) {
        // The old zero-token constructor survives only for recovered/test callers;
        // it must never consume a live token or a restart probe.
        if ((selection == 0L && (launchSelectionPending || launchRestartProbe != null))
                || (selection != 0L && (!launchSelectionPending || selection != activeLaunchSelection))) {
            AppLogStore.info("gamespace", "Preparação anterior descartada (" + pkg + ")");
            return false;
        }
        launchSelectionPending = false;
        activeLaunchSelection = 0L;
        this.w0 = false;
        if (!canContinueLaunch()) {
            setStartEnabled(true);
            AppLogStore.info("gamespace", "Preparação interrompida: Game Space fora do primeiro plano (" + pkg + ")");
            return false;
        }
        return true;
    }

    private void cancelLaunchPreflight() {
        boolean owned = launchSelectionPending || launchRestartProbe != null;
        launchSelectionPending = false;
        activeLaunchSelection = 0L;
        GameSpaceRestartProbe.Request probe = launchRestartProbe;
        launchRestartProbe = null;
        activeRestartProbe = 0L;
        if (probe != null) probe.cancel();
        // This flag may also belong to a signed billing/graphics attempt.
        if (owned) {
            this.w0 = false;
            setStartEnabled(true);
            AppLogStore.info("gamespace", "Preparação local cancelada ao sair do Game Space");
        }
    }

    public final void G(String str, boolean z) {
        if (!canContinueLaunch()) {
            AppLogStore.info("gamespace", "Início interrompido: Game Space fora do primeiro plano (" + str + ")");
            return;
        }
        if (launchRestartProbe != null) {
            AppLogStore.info("gamespace", "Consulta de reinício anterior ainda em andamento (" + str + ")");
            return;
        }
        if (z || GameSpaceRestartStop.pending(this, str)) {
            this.w0 = true;
            if (!setStartEnabled(false)) {
                this.w0 = false;
                return;
            }
            if (failed || !canContinueLaunch()) {
                this.w0 = false;
                setStartEnabled(true);
                return;
            }
            final long probeToken = ++restartProbeSequence;
            activeRestartProbe = probeToken;
            AppLogStore.info("gamespace", "Consultando se o jogo precisa ser reiniciado (" + str + ")");
            launchRestartProbe = GameSpaceRestartProbe.start(getApplicationContext(), str, this.F, result -> {
                if (activeRestartProbe != probeToken) return;
                activeRestartProbe = 0L;
                launchRestartProbe = null;
                this.w0 = false;
                if (!canContinueLaunch()) {
                    setStartEnabled(true);
                    AppLogStore.info("gamespace", "Consulta descartada: Game Space fora do primeiro plano (" + str + ")");
                    return;
                }
                // The module decides the product path from verified facts; the
                // installed owner retains probe/session checks and all effects.
                final Probe proof = GameSpaceLaunchPolicyBoundary.proof(result);
                final boolean pending = GameSpaceRestartStop.pending(this, str);
                final Decision decision = chooseRestartPolicy(z, proof, pending);
                switch (decision) {
                    case WAIT:
                        setStartEnabled(true);
                        showLaunchIssue("Reinício ainda não confirmado. Aguarde antes de abrir novamente.");
                        return;
                    case PLAY_ONLY:
                        if (z && result == GameSpaceRestartProbe.Result.UNKNOWN) {
                            AppLogStore.warn("gamespace", "Reinício não confirmado; abrindo sem perfil gráfico");
                        }
                        G(str, false);
                        return;
                    case PROMPT:
                        AppLogStore.info("gamespace", "Consulta de reinício concluída: jogo em execução");
                        setStartEnabled(true);
                        showRestartChoice(str);
                        return;
                    case GRAPHICS_START:
                        AppLogStore.info("gamespace", "Consulta de reinício concluída: jogo não iniciado");
                        B(str, false);
                        return;
                }
            });
        } else {
            showLaunchProgress();
            billing.authorize(str, () -> {
                billing.launchGame(str, result -> {
                    if (result != 0 && !isFinishing() && !isDestroyed()) finish();
                });
            });
        }
    }

    /** Called by the installed preflight worker. This is a pure presentation
     * preference, not an admission; the caller still checks real privileges. */
    public boolean chooseGraphicsPolicy(boolean nonNeutral, boolean overlayMode,
                                        boolean supportedTexture, boolean savedProfile) {
        boolean proposed;
        try {
            CloudGameSpaceLaunchPolicy policy = launchPolicy;
            proposed = policy == null
                    ? GameSpaceLaunchPolicyBoundary.hasGraphicsIntent(nonNeutral, overlayMode, supportedTexture, savedProfile)
                    : policy.wantsGraphics(nonNeutral, overlayMode, supportedTexture, savedProfile);
        } catch (RuntimeException | LinkageError error) {
            AppLogStore.warn("gamespace", "Política de perfil Nuvem indisponível; usando decisão original", error);
            proposed = GameSpaceLaunchPolicyBoundary.hasGraphicsIntent(nonNeutral, overlayMode, supportedTexture, savedProfile);
        }
        return GameSpaceLaunchPolicyBoundary.graphics(proposed, nonNeutral, overlayMode, supportedTexture, savedProfile);
    }

    private Decision chooseRestartPolicy(boolean requested, Probe probe, boolean pending) {
        Decision proposed = null;
        try {
            if (launchPolicy != null) proposed = launchPolicy.afterProbe(requested, probe, pending);
        } catch (RuntimeException | LinkageError error) {
            AppLogStore.warn("gamespace", "Política de reinício Nuvem indisponível; usando decisão original", error);
        }
        return GameSpaceLaunchPolicyBoundary.restart(proposed, requested, probe, pending);
    }

    private boolean withPresentation(String stage, java.util.function.Consumer<CloudGameSpaceEntry> action) {
        CloudGameSpaceEntry ui=presentation;
        if(ui==null || failed || v0)return false;
        try { action.accept(ui); return true; }
        catch (Exception | LinkageError error) {
            failed=true;
            AppLogStore.error("gamespace","Falha na apresentação Nuvem do Game Space: "+stage,error);
            runOnUiThread(()->{
                if(!isFinishing() && !isDestroyed()) {
                    D(0,this,getString(com.example.R.string.gs_open_failed));
                    returnToHome();
                }
            });
            return false;
        }
    }

    public boolean setStartEnabled(boolean enabled) {
        return withPresentation("controle de início",ui->ui.setStartEnabled(enabled));
    }

    public void retrySelectedLaunch() {
        if(canContinueLaunch()) withPresentation("repetir escolha",CloudGameSpaceEntry::requestSelectedLaunch);
    }

    public void J() {
        withPresentation("saldo",CloudGameSpaceEntry::refreshBalance);
    }

    public void I(String kind, int color, String message) {
        withPresentation("aviso",ui->ui.showNotice(kind,color,message));
    }

    public boolean showLaunchProgress() {
        return withPresentation("aviso", ui -> ui.showNotice("launch_progress", getColor(com.example.R.color.zy_accent), "Confirmando..."));
    }

    public void clearLaunchProgress() {
        I("launch_clear", 0, "");
    }

    public void showLaunchIssue(String message) {
        if (!isFinishing() && !isDestroyed()) I("launch_issue", getColor(com.example.R.color.zy_accent), message);
    }

    public void showCapabilities(boolean available, com.example.ui.zayon.GfxDeviceCapabilities capabilities) {
        withPresentation("capacidade gráfica",ui->ui.capabilities(available,capabilities));
    }

    public void showRestartChoice(String pkg) {
        if(canContinueLaunch()) withPresentation("escolha de reinício",ui->ui.showRestartChoice(pkg));
    }

    @Override public void attachBaseContext(Context context) {
        super.attachBaseContext(td1.g(context));
    }

    /** A restored standalone task may have lost its original Home process.
     * Go through the normal bootstrap only when there is no activity beneath us. */
    private void returnToHome() {
        if(isTaskRoot() && !isFinishing()) {
            try {
                startActivity(new Intent(this,MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            } catch(RuntimeException error) {
                AppLogStore.error("gamespace","Não foi possível retornar à tela inicial",error);
            }
        }
        finish();
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        featureRevision = GameSpaceSession.activityRevision();
        if (!hasSessionAccess()) {
            failed = true;
            D(0, this, getString(com.example.R.string.gs_session_unconfirmed));
            returnToHome();
            return;
        }
        try {
            presentation = CloudUiRuntime.createFeature("com.example.cloud.features.RealCloudGameSpaceEntry",
                    CloudGameSpaceEntry.class);
            launchPolicy = java.util.Objects.requireNonNull(CloudUiRuntime.gameSpaceLaunchPolicyOrNull(),
                    "Verified Game Space launch policy unavailable");
            presentation.create(this,state);
            GameSpaceSession.watchActivityAccess(this, featureRevision, this::sessionUnavailable);
            AppLogStore.milestone("gamespace","Interface Game Space criada da revisão Nuvem");
        } catch (Exception | LinkageError error) {
            failed = true;
            AppLogStore.error("gamespace","Falha ao abrir a interface Nuvem do Game Space",error);
            D(0,this,getString(com.example.R.string.gs_open_failed));
            returnToHome();
        }
    }

    @Override public void onResume() {
        super.onResume();
        if (failed || presentation == null) return;
        if (!hasSessionAccess()) {
            sessionUnavailable();
            if (isFinishing() || !hasSessionAccess()) return;
        }
        t0=true;
        try {
            presentation.resumed();
            acknowledgeEntryAfterDraw();
            billing.prefetchBilling(getIntent().getStringExtra("com.zayon.optimize.GAME_ID"));
        } catch (RuntimeException | LinkageError error) {
            failed = true;
            AppLogStore.error("gamespace","Falha ao retomar a interface Nuvem do Game Space",error);
            D(0,this,getString(com.example.R.string.gs_open_failed));
            returnToHome();
        }
    }

    public boolean hasSessionAccess() {
        return GameSpaceSession.activityAccess(featureRevision);
    }

    private boolean sessionUnavailable() {
        if (isFinishing() || isDestroyed()) return true;
        if (hasSessionAccess()) return false;
        t0 = false;
        cancelEntryDraw();
        cancelLaunchPreflight();
        billing.cancelBillingPrefetch();
        billing.cancelPrepared();
        AppLogStore.warn("gamespace","Sessão encerrada com Game Space aberto");
        returnToHome();
        return true;
    }

    private void cancelEntryDraw() {
        View view=entryDrawView;
        ViewTreeObserver.OnPreDrawListener listener=entryDrawListener;
        entryDrawView=null;
        entryDrawListener=null;
        if(view!=null && listener!=null && view.getViewTreeObserver().isAlive())
            view.getViewTreeObserver().removeOnPreDrawListener(listener);
    }

    private void acknowledgeEntryAfterDraw() {
        Intent source=getIntent();
        if(source==null || !source.hasExtra(ENTRY_RESULT))return;
        cancelEntryDraw();
        View root=findViewById(android.R.id.content);
        if(root==null)return;
        entryDrawView=root;
        entryDrawListener=()->{
            if(failed || !t0 || isFinishing() || isDestroyed())return true;
            if(!root.isAttachedToWindow() || root.getWidth()<=0 || root.getHeight()<=0)return true;
            cancelEntryDraw();
            ResultReceiver receiver=androidx.core.content.IntentCompat.getParcelableExtra(source,ENTRY_RESULT,ResultReceiver.class);
            source.removeExtra(ENTRY_RESULT);
            if(receiver!=null)receiver.send(RESULT_OK,null);
            return true;
        };
        root.getViewTreeObserver().addOnPreDrawListener(entryDrawListener);
    }

    @Override public void onPause() {
        t0=false;
        billing.cancelBillingPrefetch();
        cancelEntryDraw();
        cancelLaunchPreflight();
        try {
            if (presentation!=null && !failed) presentation.paused();
        } catch (RuntimeException | LinkageError error) {
            AppLogStore.error("gamespace","Falha ao pausar interface Game Space",error);
        } finally { super.onPause(); }
    }

    @Override public void onStop() {
        try {
            if (presentation!=null && !failed) presentation.stopped();
        } catch (RuntimeException | LinkageError error) {
            AppLogStore.error("gamespace","Falha ao parar interface Game Space",error);
        } finally { super.onStop(); }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if(presentation!=null && !failed) try {
            presentation.save(state);
        } catch (RuntimeException | LinkageError error) {
            AppLogStore.error("gamespace","Falha ao salvar estado da interface Game Space",error);
        }
    }

    @Override public void onBackPressed() {
        try {
            if (presentation!=null && !failed && presentation.back()) return;
        } catch (RuntimeException | LinkageError error) {
            AppLogStore.error("gamespace","Falha ao voltar na interface Game Space",error);
        }
        super.onBackPressed();
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        withPresentation("configuração",ui->ui.configurationChanged(config));
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) {
            Window window=getWindow();
            WindowCompat.getInsetsController(window,window.getDecorView()).hide(WindowInsetsCompat.Type.systemBars());
        }
    }

    @Override public void onDestroy() {
        v0=true;
        billing.cancelBillingPrefetch();
        cancelEntryDraw();
        cancelLaunchPreflight();
        billing.cancelPrepared();
        com.example.license.WalletSheet.INSTANCE.dismiss(this);
        try {
            if (presentation!=null) presentation.destroyed();
        } catch (RuntimeException | LinkageError error) {
            AppLogStore.error("gamespace","Falha ao liberar interface Game Space",error);
        } finally {
            presentation=null;
            F.removeCallbacksAndMessages(null);
            super.onDestroy();
        }
    }
}
