package com.opencheps.capture;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.WindowManager;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.opencheps.R;
import com.opencheps.engine.StockfishEngine;
import com.opencheps.overlay.ArrowOverlayView;
import com.opencheps.overlay.FloatingPanel;
import com.opencheps.overlay.OverlayService;
import com.opencheps.ui.MainActivity;
import com.opencheps.util.LocaleText;
import com.opencheps.util.Prefs;
import com.opencheps.util.Side;
import com.opencheps.vision.BoardDetector;
import com.opencheps.vision.BoardOrientation;
import com.opencheps.vision.FenBuilder;
import com.opencheps.vision.MoveAnalyzer;
import com.opencheps.vision.PieceClassifier;
import com.opencheps.vision.PositionTracker;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class ScreenCaptureService extends Service {

    private static final String TAG = "OC/Capture";
    private static volatile boolean running;
    private static volatile String sessionStatus="Idle";
    private static volatile String sessionMove="";
    public static boolean isRunning(){return running;}
    public static String getSessionStatus(){return sessionStatus;}
    public static String getSessionMove(){return sessionMove;}
    private static final int CAPTURE_NOTIFICATION = 7;
    private static final String LIVE_CHANNEL = "opencheps_live_status";
    private static final String ACTION_MY_TURN = "com.opencheps.MY_TURN";
    private static final String ACTION_OTHER_TURN = "com.opencheps.OTHER_TURN";
    private static final String CHANNEL_ID = "opencheps_capture";

    public static final String EXTRA_RESULT_CODE = "result_code";
    public static final String EXTRA_RESULT_DATA = "result_data";
    public static final String EXTRA_USER_SIDE   = "user_side";
    public static final String ACTION_STOP       = "com.opencheps.STOP";

    private static final int[]   ARROW_COLORS = { 0xFF00C853, 0xFFFFB300, 0xFF29B6F6 };
    private static final float[] ARROW_WIDTHS = { 18f, 13f, 10f };
    private static final long    SAMPLE_PERIOD_MS = 250;
    private static final int     LOST_BOARD_THRESHOLD = 8;

    private MediaProjection projection;
    private VirtualDisplay   virtualDisplay;
    private ImageReader      reader;
    private HandlerThread    workerThread;
    private Handler          worker;

    private StockfishEngine  engine;
    private boolean engineReady;
    private boolean systemStatus;
    private volatile Side sessionTurn;
    private Handler notificationHandler;
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener privacyListener =
            (prefs, key) -> {
                if (Prefs.KEY_STREAM_PRIVACY.equals(key)) scheduleNotification();
            };
    private String lastNotificationContent = "";
    private final java.util.concurrent.atomic.AtomicBoolean notificationPending =
            new java.util.concurrent.atomic.AtomicBoolean();
    private final Runnable publishStatus = () -> {
        notificationPending.set(false);
        publishNotification();
    };
    private PieceClassifier  classifier;

    private int captureW, captureH, density;
    private int screenW, screenH;
    private float capToScreenX = 1f, capToScreenY = 1f;
    private volatile boolean busy = false;
    private volatile boolean paused = false;
    private boolean manualTurnPending = false;
    private PositionTracker.State tracked;
    private PositionTracker.Match pendingMatch;
    private int matchFrames, unknownFrames;
    private Side openingCandidate;
    private int openingFrames;
    private final java.util.ArrayDeque<char[][]> recentFrames = new java.util.ArrayDeque<>();

    private volatile Side userSide;
    private boolean automaticSide;

    private char[][] confirmedGrid;
    private char[][] candidateGrid;
    private int candidateRepeats;
    private Side observedStm = Side.WHITE;
    private String lastEngineFen = "";
    private String lastDisplayedArrowFen = "";
    private int lostBoardCount = 0;
    private BoardDetector.Board lastKnownBoard;
    private List<ArrowOverlayView.Arrow> currentArrows = new ArrayList<>();

    @Nullable @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }

        String action = intent.getAction();
        if (ACTION_MY_TURN.equals(action) || ACTION_OTHER_TURN.equals(action)) {
            if (running && systemStatus) confirmTurn(ACTION_MY_TURN.equals(action));
            return START_NOT_STICKY;
        }
        if (running) return START_NOT_STICKY;
        sessionStatus = "Starting";
        sessionMove = "";
        systemStatus = Prefs.get(this).getBoolean(Prefs.KEY_SYSTEM_STATUS, false);
        notificationHandler = new Handler(getMainLooper());
        startInForeground();

        int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0);
        Intent data = intent.getParcelableExtra(EXTRA_RESULT_DATA);
        String sideStr = intent.getStringExtra(EXTRA_USER_SIDE);
        if (sideStr == null) sideStr = Prefs.userSide(this);
        automaticSide = Prefs.AUTO_SIDE.equals(sideStr);
        userSide = automaticSide ? null : "b".equals(sideStr) ? Side.BLACK : Side.WHITE;

        MediaProjectionManager mpm =
                (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        projection = mpm.getMediaProjection(resultCode, data);
        if (projection == null) {
            Log.e(TAG, "MediaProjection acquisition failed");
            stopSelf();
            return START_NOT_STICKY;
        }
        projection.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() { stopSelf(); }
        }, null);

        running = true;
        Prefs.get(this).registerOnSharedPreferenceChangeListener(privacyListener);
        Prefs.increment(this,Prefs.KEY_SESSIONS,1);
        workerThread = new HandlerThread("oc-worker", Thread.NORM_PRIORITY);
        workerThread.start();
        worker = new Handler(workerThread.getLooper());

        engine = new StockfishEngine();
        classifier = new PieceClassifier();

        worker.post(() -> {
            try {
                engine.start(getApplicationContext());
                engineReady = true;
                panelStatus(userSide == null ? "Looking for board orientation…" : "Engine ready · playing as " + userSide);
            } catch (Exception e) {
                Log.e(TAG, "engine start failed", e);
                panelStatus("Engine error: " + e.getMessage());
            }
        });

        setupVirtualDisplay();
        wirePanel();
        worker.postDelayed(sampleLoop, 1000);
        panelStatus(userSide == null ? "Looking for board orientation…" : "Starting as " + userSide);
        return START_NOT_STICKY;
    }

    private void wirePanel() {
        new Handler(getMainLooper()).postDelayed(() -> {
            FloatingPanel p = OverlayService.panel();
            if (p != null) {
                p.placeBottomLeft(screenW, screenH);
                p.setUserSide(userSide);
                p.setListener(new FloatingPanel.Listener() {
                    @Override public void onPauseToggle(boolean isPaused) {
                        paused = isPaused;
                        if (isPaused) {
                            OverlayService.clearAll();
                            panelEval("");
                            panelStatus("Paused");
                        } else {
                            lastEngineFen = "";
                            lastDisplayedArrowFen = "";
                            candidateGrid = null;
                            candidateRepeats = 0;
                            if (worker != null) worker.post(() -> drainReader());
                            panelStatus("Resumed");
                        }
                    }
                    @Override public void onStop() { stopSelf(); }
                    @Override public void onTurnConfirmed(boolean mine) {
                        confirmTurn(mine);
                    }
                    @Override public void onRecalibrate() {
                        worker.post(() -> {
                            if (automaticSide) updatePlayerSide(null);
                            resetCalibration();
                            panelStatus("Recalibrating · show starting position");
                        });
                    }
                    @Override public void onSideChange(Side newSide) {
                        worker.post(() -> {
                            automaticSide = false;
                            updatePlayerSide(newSide);
                            Prefs.setUserSide(getApplicationContext(),
                                    newSide == Side.BLACK ? "b" : "w");
                            resetCalibration();
                            panelStatus("Switched to " + newSide + " · recalibrate");
                        });
                    }
                });
            }
        }, 400);
    }

    private void updatePlayerSide(Side side) {
        userSide = side;
        FloatingPanel panel = OverlayService.panel();
        if (panel != null) panel.setUserSide(side);
    }

    private void resetCalibration() {
        classifier.reset();
        resetGameState();
        observedStm = Side.WHITE;
        manualTurnPending = false;
        candidateGrid = null;
        candidateRepeats = 0;
        lastEngineFen = "";
        lastDisplayedArrowFen = "";
        currentArrows.clear();
        OverlayService.clearAll();
        panelEval("");
    }

    private void confirmTurn(boolean mine) {
        if (worker == null) return;
        worker.post(() -> {
            if (userSide == null) return;
            observedStm = mine ? userSide : (userSide == Side.WHITE ? Side.BLACK : Side.WHITE);
            manualTurnPending = true;
            candidateGrid = null;
            candidateRepeats = 0;
            lastEngineFen = "";
            currentArrows.clear();
            clearMoveHint();
            panelStatus(mine ? "Your turn confirmed" : "Opponent turn confirmed");
        });
    }

    private void clearMoveHint() {
        OverlayService.clearArrowsOnly();
        if (!sessionMove.isEmpty()) panelEval("");
    }

    private void resetGameState() {
        confirmedGrid = null;
        tracked = null; pendingMatch = null; matchFrames = 0; unknownFrames = 0; openingCandidate = null; openingFrames = 0; recentFrames.clear();
        candidateGrid = null;
        candidateRepeats = 0;
        lastEngineFen = "";
        lastDisplayedArrowFen = "";
        observedStm = Side.WHITE;
        manualTurnPending = false;
        currentArrows.clear();
    }

    private final Runnable sampleLoop = new Runnable() {
        @Override public void run() {
            try { if (!paused) sampleOnce(); else drainReader(); }
            catch (Throwable t) { Log.e(TAG, "sample error", t); }
            if (worker != null) worker.postDelayed(this, SAMPLE_PERIOD_MS);
        }
    };

    private void drainReader() {
        if (reader == null) return;
        while (true) {
            Image im;
            try { im = reader.acquireNextImage(); }
            catch (Exception e) { break; }
            if (im == null) break;
            im.close();
        }
    }

    private void sampleOnce() {
        if (busy || reader == null) return;
        Image img;
        try { img = reader.acquireLatestImage(); }
        catch (Exception e) { return; }
        if (img == null) return;
        busy = true;
        Bitmap bmp = null;
        try {
            bmp = imageToBitmap(img);
            img.close();
            img = null;

            BoardDetector.Board board = BoardDetector.locate(bmp);

            if (board == null) {
                clearMoveHint();
                lostBoardCount++;
                openingCandidate = null;
                openingFrames = 0;
                if (lostBoardCount < LOST_BOARD_THRESHOLD) {
                    if (lostBoardCount == 1) panelStatus("Looking for board…");
                    return;
                }
                panelStatus("Board lost (" + lostBoardCount + ")");
                OverlayService.clearAll();
                return;
            }
            lostBoardCount = 0;
            lastKnownBoard = board;
            Rect screenBounds = boardBoundsOnScreen(board);
            OverlayService.setBoardBounds(screenBounds);

            if (!engineReady) {
                panelStatus("Board found · waiting for engine");
                return;
            }

            if (!classifier.isTrained() && board.duolingo) {
                char[][] detectedGrid = classifier.bootstrapDuolingo(bmp, board, userSide);
                if (detectedGrid == null) {
                    panelStatus(userSide == null ? "Show the starting position or choose a colour" : "Duolingo board found · position unclear");
                    clearMoveHint();
                    return;
                }
                updatePlayerSide(classifier.bootstrapSide());
                confirmedGrid = detectedGrid;
                if (!manualTurnPending) observedStm = gridsEqual(confirmedGrid, BoardOrientation.startingGrid(userSide)) ? Side.WHITE : null;
                manualTurnPending = false;
                tracked = PositionTracker.begin(confirmedGrid, userSide, observedStm);
                pendingMatch = null; matchFrames = 0; unknownFrames = 0; recentFrames.clear();
                candidateGrid = null;
                candidateRepeats = 0;
                OverlayService.setBoardFrameColor(0x6600C853);
                panelStatus("Duolingo dark theme · board recognized");
                if (observedStm == userSide) queryEngineAndRender(board, bmp);
                else if (observedStm == null) panelStatus("Select whose turn below");
                return;
            }

            if (!classifier.isTrained()) {
                boolean ok = classifier.tryBootstrap(bmp, board);
                if (!ok) {
                    panelStatus("Show full starting position · learning board theme");
                    OverlayService.setBoardFrameColor(0x66FFB300);
                    return;
                }
                Side detected = classifier.bootstrapSide();
                if (automaticSide) updatePlayerSide(detected);
                if (detected != userSide) {
                    classifier.reset();
                    panelStatus("Board shows " + detected + " — flip or change colour");
                    OverlayService.setBoardFrameColor(0x66D32F2F);
                    return;
                }
                OverlayService.setBoardFrameColor(0x6600C853);
                confirmedGrid = BoardOrientation.startingGrid(userSide);
                observedStm = Side.WHITE;
                candidateGrid = null;
                candidateRepeats = 0;
                panelStatus("Calibrated · you play " + userSide);
                if (observedStm == userSide) {
                    queryEngineAndRender(board, bmp);
                } else {
                    panelStatus(observedStm == null ? "Select whose turn below" : observedStm + "'s turn — waiting");
                }
                return;
            }

            char[][] grid = classifier.classifyBoard(bmp, board);
            if (grid == null) { clearMoveHint(); return; }
            if (board.duolingo) { trackDuolingo(grid, board, bmp); return; }

            grid = repairWithMoveLogic(confirmedGrid, grid);

            if (gridsEqual(grid, confirmedGrid)) {
                candidateGrid = null;
                candidateRepeats = 0;
                classifier.commitConfirmed(confirmedGrid, bmp, board);

                if (observedStm == userSide && !lastEngineFen.equals(fenOf(confirmedGrid))) {
                    queryEngineAndRender(board, bmp);
                } else if (observedStm == userSide) {
                    repushCurrentArrows(board);
                    panelStatus("Your move (ready)");
                } else {
                    clearMoveHint();
                    panelStatus(observedStm == null ? "Select whose turn below" : observedStm + "'s turn — waiting");
                }
                return;
            }

            if (!gridsEqual(grid, candidateGrid)) {
                candidateGrid = grid;
                candidateRepeats = 1;
                clearMoveHint();
                panelStatus("Saw change…");
                return;
            }
            candidateRepeats++;

            if (candidateRepeats < 2) {
                panelStatus("Saw change… confirming");
                return;
            }

            MoveAnalyzer.Result m = MoveAnalyzer.analyze(confirmedGrid, grid);
            Log.i(TAG, "Move attempt: kind=" + m.kind + " mover=" + m.mover
                    + " changes=" + m.changeCount);

            if ((m.kind == MoveAnalyzer.Kind.UNKNOWN || m.mover == null) && board.duolingo
                    && MoveAnalyzer.twoMoves(confirmedGrid, grid, observedStm)
                    && FenBuilder.validate(userSide == Side.BLACK ? FenBuilder.flip(grid) : grid).ok) {
                confirmedGrid = grid;
                classifier.commitConfirmed(grid, bmp, board);
                candidateGrid = null;
                candidateRepeats = 0;
                lastEngineFen = "";
                currentArrows.clear();
                panelStatus("Two moves detected");
                if (observedStm == userSide) queryEngineAndRender(board, bmp);
                else clearMoveHint();
                return;
            }

            if (m.kind == MoveAnalyzer.Kind.UNKNOWN || m.mover == null || (observedStm != null && m.mover != observedStm)) {
                if (candidateRepeats >= 5) {
                    char[][] forced = forceValidGrid(grid);
                    if (forced != null) {
                        confirmedGrid = forced;
                        classifier.commitConfirmed(confirmedGrid, bmp, board);
                        observedStm = board.duolingo ? null : userSide;
                        candidateGrid = null;
                        candidateRepeats = 0;
                        panelStatus("Forced re-sync");
                        if (observedStm == userSide) queryEngineAndRender(board, bmp);
                        else clearMoveHint();
                    } else {
                        panelStatus("Position unclear · " + m.changeCount + " changed");
                    }
                } else {
                    panelStatus("Unclear change · " + m.changeCount + " sq");
                }
                return;
            }

            FenBuilder.Validation v = FenBuilder.validate(
                    classifier.bootstrapSide() == Side.BLACK ? FenBuilder.flip(grid) : grid);
            if (!v.ok) {
                panelStatus("Position invalid (" + v.reason + ") · keeping previous");
                return;
            }

            confirmedGrid = grid;
            classifier.commitConfirmed(confirmedGrid, bmp, board);
            observedStm = m.mover == Side.WHITE ? Side.BLACK : Side.WHITE;
            candidateGrid = null;
            candidateRepeats = 0;

            panelStatus(m.mover + " played " + m.kind);

            if (observedStm == userSide) {
                queryEngineAndRender(board, bmp);
            } else {
                clearMoveHint();
                currentArrows.clear();
                lastDisplayedArrowFen = "";
                panelStatus(observedStm == null ? "Select whose turn below" : observedStm + "'s turn — waiting");
                panelEval("");
            }
        } catch (Exception e) {
            Log.w(TAG, "loop iter failed: " + e.getMessage(), e);
        } finally {
            if (bmp != null && !bmp.isRecycled()) bmp.recycle();
            if (img != null) try { img.close(); } catch (Exception ignored) {}
            busy = false;
        }
    }

    private void trackDuolingo(char[][] raw, BoardDetector.Board board, Bitmap bitmap) {
        Side opening = BoardOrientation.startingSide(raw);
        if (opening != null) {
            char[][] start = BoardOrientation.startingGrid(opening);
            if (opening != userSide || !gridsEqual(confirmedGrid, start)) {
                if (opening != openingCandidate) {
                    openingCandidate = opening;
                    openingFrames = 0;
                }
                clearMoveHint();
                if (++openingFrames < 3) {
                    panelStatus("Checking new game…");
                    return;
                }
                if (!automaticSide && opening != userSide) {
                    panelStatus("Board shows " + opening + " — flip or change colour");
                    return;
                }
                resetCalibration();
                classifier.acceptDuolingoOpening(opening);
                updatePlayerSide(opening);
                confirmedGrid = start;
                tracked = PositionTracker.begin(start, opening, Side.WHITE);
                renderTracked(board, bitmap);
                return;
            }
            raw = start;
        }
        openingCandidate = null;
        openingFrames = 0;
        if (manualTurnPending) {
            if (!FenBuilder.validate(userSide == Side.BLACK ? FenBuilder.flip(raw) : raw).ok) {
                panelStatus("Position unclear · turn not applied"); return;
            }
            if (tracked == null || !gridsEqual(tracked.grid(userSide), raw) || tracked.turn != observedStm)
                tracked = PositionTracker.begin(raw, userSide, observedStm);
            confirmedGrid = tracked.grid(userSide);
            manualTurnPending = false; pendingMatch = null; matchFrames = 0; unknownFrames = 0;
            recentFrames.clear(); lastEngineFen = ""; currentArrows.clear();
            renderTracked(board, bitmap); return;
        }
        if (tracked == null) tracked = PositionTracker.begin(confirmedGrid, userSide, observedStm);
        recentFrames.addLast(raw); if(recentFrames.size()>3) recentFrames.removeFirst();
        PositionTracker.Match m=PositionTracker.match(tracked,raw,userSide);
        if(m==null && recentFrames.size()==3) m=PositionTracker.match(tracked,majorityFrame(),userSide);
        if(m==null){
            pendingMatch=null;matchFrames=0;unknownFrames++;
            if(unknownFrames>=3){clearMoveHint();}
            panelStatus(unknownFrames>=12?"Check position · use turn controls":"Checking board…");
            return;
        }
        unknownFrames=0;
        if(m.plies==0){
            pendingMatch=null;matchFrames=0;
            renderTracked(board,bitmap);return;
        }
        if(PositionTracker.same(m,pendingMatch))matchFrames++;
        else {pendingMatch=m;matchFrames=1;}
        int required=m.errors==0?2:3;
        if(matchFrames<required){panelStatus("Confirming move…");return;}
        tracked=m.state;confirmedGrid=tracked.grid(userSide);observedStm=tracked.turn;
        Prefs.increment(this,Prefs.KEY_MOVES,m.plies);
        pendingMatch=null;matchFrames=0;recentFrames.clear();
        lastEngineFen="";currentArrows.clear();clearMoveHint();
        renderTracked(board,bitmap);
    }

    private char[][] majorityFrame(){
        char[][][] f=recentFrames.toArray(new char[0][][]);
        char[][] out=new char[8][8];
        for(int r=0;r<8;r++)for(int c=0;c<8;c++){
            char a=f[0][r][c],b=f[1][r][c],d=f[2][r][c];
            out[r][c]=a==b||a==d?a:b==d?b:d;
        }
        return out;
    }

    private void renderTracked(BoardDetector.Board board,Bitmap bitmap){
        if(observedStm==userSide){
            if(!lastEngineFen.equals(fenOf(confirmedGrid))||currentArrows.isEmpty())queryEngineAndRender(board,bitmap);
            else {repushCurrentArrows(board);panelStatus("Your turn");}
        }else{
            clearMoveHint();
            panelStatus(observedStm==null?"Select whose turn below":"Opponent turn");
        }
    }

    private char[][] forceValidGrid(char[][] grid) {
        FenBuilder.Validation v = FenBuilder.validate(
                classifier.bootstrapSide() == Side.BLACK ? FenBuilder.flip(grid) : grid);
        return v.ok ? grid : null;
    }

    private void queryEngineAndRender(BoardDetector.Board board, Bitmap currentBitmap) {
        if (confirmedGrid == null) return;
        FenBuilder.Validation v = FenBuilder.validate(
                classifier.bootstrapSide() == Side.BLACK
                        ? FenBuilder.flip(confirmedGrid) : confirmedGrid);
        if (!v.ok) {
            panelStatus("Invalid: " + v.reason);
            return;
        }
        String fen = board.duolingo && tracked != null && tracked.turn == userSide ? tracked.fen() : FenBuilder.build(confirmedGrid, classifier.bootstrapSide(), userSide);
        if (fen == null) { panelStatus("FEN build failed"); return; }
        if (fen.equals(lastEngineFen) && !currentArrows.isEmpty()) {
            repushCurrentArrows(board);
            return;
        }
        lastEngineFen = fen;

        int think = Prefs.thinkMs(getApplicationContext());
        int multiPv = 1;
        panelStatus("Thinking " + think + " ms…");
        try {
            long t0 = System.currentTimeMillis();
            List<StockfishEngine.Pv> pvs = engine.topMoves(fen, think, multiPv);
            long dt = System.currentTimeMillis() - t0;
            if (pvs.isEmpty()) { currentArrows.clear(); lastEngineFen = ""; clearMoveHint(); panelStatus("No move returned · retrying"); return; }
            currentArrows = buildArrows(pvs, board);
            lastDisplayedArrowFen = fen;
            OverlayService.pushArrows(currentArrows, boardBoundsOnScreen(board));
            StockfishEngine.Pv best = pvs.get(0);
            String evalStr = best.mate
                    ? "M" + Math.abs(plyToMate(best.cp))
                    : String.format("%+.2f", best.cp / 100.0);
            Prefs.increment(this,Prefs.KEY_ANALYSES,1);
            panelEval("Best move: " + formatUci(best.uci));
            panelStatus("Your move (" + dt + " ms)");
        } catch (Exception e) {
            lastEngineFen = "";
            clearMoveHint();
            Log.w(TAG, "engine query failed", e);
            panelStatus("Engine query failed · retrying");
        }
    }

    private void repushCurrentArrows(BoardDetector.Board board) {
        if (currentArrows == null || currentArrows.isEmpty()) return;
        List<ArrowOverlayView.Arrow> rebuilt = rebuildArrowsForNewBounds(board);
        OverlayService.pushArrows(rebuilt, boardBoundsOnScreen(board));
        if (sessionMove.isEmpty()) panelEval("Best move: " + formatUci(
                currentArrows.get(0).label.replace("★ ", "")));
    }

    private List<ArrowOverlayView.Arrow> rebuildArrowsForNewBounds(BoardDetector.Board board) {
        if(currentArrows.isEmpty())return currentArrows;
        String uci=currentArrows.get(0).label.replace("★ ", "");
        return buildArrows(java.util.Collections.singletonList(new StockfishEngine.Pv(uci,0,false)),board);
    }

    private List<ArrowOverlayView.Arrow> buildArrows(
            List<StockfishEngine.Pv> pvs, BoardDetector.Board board) {
        List<ArrowOverlayView.Arrow> out = new ArrayList<>();
        Side persp = classifier.bootstrapSide();
        float cellX = board.square * capToScreenX;
        float cellY = board.square * capToScreenY;
        float cellAvg = (cellX + cellY) * 0.5f;
        float ox = board.left * capToScreenX;
        float oy = board.top  * capToScreenY;
        for (int i = 0; i < Math.min(1, pvs.size()); i++) {
            String uci = pvs.get(i).uci;
            if (uci == null || uci.length() < 4) continue;
            int fx = uci.charAt(0) - 'a', fy = 8 - (uci.charAt(1) - '0');
            int tx = uci.charAt(2) - 'a', ty = 8 - (uci.charAt(3) - '0');
            if (persp == Side.BLACK) {
                fx = 7 - fx; fy = 7 - fy; tx = 7 - tx; ty = 7 - ty;
            }
            float sx = ox + (fx + 0.5f) * cellX, sy = oy + (fy + 0.5f) * cellY;
            float ex = ox + (tx + 0.5f) * cellX, ey = oy + (ty + 0.5f) * cellY;
            String lbl = (i == 0 ? "★ " : "") + uci;
            float width = Math.max(8f, ARROW_WIDTHS[i] * Math.min(1.5f, cellAvg / 60f));
            out.add(new ArrowOverlayView.Arrow(sx, sy, ex, ey, ARROW_COLORS[i], width, lbl));
        }
        return out;
    }

    private char[][] repairWithMoveLogic(char[][] prev, char[][] curr) {
        if (prev == null || curr == null) return curr;
        char emptiedPiece = 0;
        int emptiedCount = 0, filledCount = 0;
        int[] filledPos = null;
        for (int r = 0; r < 8; r++) {
            for (int f = 0; f < 8; f++) {
                char p = prev[r][f] == 0 ? '.' : prev[r][f];
                char c = curr[r][f] == 0 ? '.' : curr[r][f];
                if (p == c) continue;
                if (p != '.' && c == '.') {
                    if (emptiedCount == 0) emptiedPiece = p;
                    emptiedCount++;
                } else if (p == '.' && c != '.') {
                    filledCount++;
                    filledPos = new int[]{r, f};
                }
            }
        }
        if (emptiedCount == 1 && filledCount == 1 && filledPos != null) {
            char arrived = curr[filledPos[0]][filledPos[1]];
            if (Character.isUpperCase(arrived) == Character.isUpperCase(emptiedPiece)
                    && arrived != emptiedPiece) {
                boolean isPromotion = Character.toLowerCase(emptiedPiece) == 'p'
                        && (filledPos[0] == 0 || filledPos[0] == 7);
                if (!isPromotion) {
                    curr[filledPos[0]][filledPos[1]] = emptiedPiece;
                }
            }
        }
        return curr;
    }

    private String fenOf(char[][] grid) {
        if (grid == null) return "";
        String f = tracked != null && tracked.turn == userSide ? tracked.fen() : FenBuilder.build(grid, classifier.bootstrapSide(), userSide);
        return f == null ? "" : f;
    }

    private boolean gridsEqual(char[][] a, char[][] b) {
        if (a == null || b == null) return false;
        for (int r = 0; r < 8; r++) if (!Arrays.equals(a[r], b[r])) return false;
        return true;
    }

    private int plyToMate(int cp) { return cp > 0 ? 100000 - cp : -(100000 + cp); }

    private String formatUci(String uci) {
        if (uci == null || uci.length() < 4) return uci == null ? "?" : uci;
        return uci.substring(0, 2) + "→" + uci.substring(2, 4)
                + (uci.length() > 4 ? "=" + Character.toUpperCase(uci.charAt(4)) : "");
    }

    private Rect boardBoundsOnScreen(BoardDetector.Board board) {
        return new Rect(
                Math.round(board.left * capToScreenX),
                Math.round(board.top  * capToScreenY),
                Math.round((board.left + board.side) * capToScreenX),
                Math.round((board.top  + board.side) * capToScreenY));
    }

    private void panelStatus(String s) {
        sessionStatus=s;
        sessionTurn = confirmedGrid == null || paused || lostBoardCount > 0 ? null : observedStm;
        scheduleNotification();
        FloatingPanel p = OverlayService.panel();
        if (p != null) p.setStatus(s);
    }

    private void panelEval(String s) {
        sessionMove=s==null?"":s;
        scheduleNotification();
        FloatingPanel p = OverlayService.panel();
        if (p != null) p.setEval(s);
    }

    private void setupVirtualDisplay() {
        DisplayMetrics dm = new DisplayMetrics();
        ((WindowManager) getSystemService(WINDOW_SERVICE))
                .getDefaultDisplay().getRealMetrics(dm);
        screenW = dm.widthPixels;
        screenH = dm.heightPixels;

        float maxEdge = Math.max(screenW, screenH);
        float scale = Math.min(1f, 960f / maxEdge);
        captureW = Math.round(screenW * scale);
        captureH = Math.round(screenH * scale);
        density  = dm.densityDpi;
        capToScreenX = (float) screenW / captureW;
        capToScreenY = (float) screenH / captureH;

        Log.i(TAG, "screen=" + screenW + "x" + screenH
                + " capture=" + captureW + "x" + captureH);

        reader = ImageReader.newInstance(captureW, captureH, PixelFormat.RGBA_8888, 4);
        virtualDisplay = projection.createVirtualDisplay(
                "OpenChepsVD", captureW, captureH, density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.getSurface(), null, worker);
    }

    private Bitmap imageToBitmap(Image image) {
        Image.Plane plane = image.getPlanes()[0];
        ByteBuffer buf = plane.getBuffer();
        int rowStride = plane.getRowStride();
        int pixelStride = plane.getPixelStride();
        int w = image.getWidth();
        int h = image.getHeight();
        int rowPadding = rowStride - pixelStride * w;
        int bitmapW = w + rowPadding / pixelStride;

        Bitmap raw = Bitmap.createBitmap(bitmapW, h, Bitmap.Config.ARGB_8888);
        buf.rewind();
        raw.copyPixelsFromBuffer(buf);
        if (bitmapW != w) {
            Bitmap cropped = Bitmap.createBitmap(raw, 0, 0, w, h);
            raw.recycle();
            return cropped;
        }
        return raw;
    }

    private void startInForeground() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(
                CHANNEL_ID, localized(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW));

        if (systemStatus) {
            NotificationChannel live = new NotificationChannel(
                    LIVE_CHANNEL, localized(R.string.live_status), NotificationManager.IMPORTANCE_LOW);
            manager.createNotificationChannel(live);
            systemStatus = manager.areNotificationsEnabled()
                    && (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        == PackageManager.PERMISSION_GRANTED)
                    && manager.getNotificationChannel(LIVE_CHANNEL).getImportance() != NotificationManager.IMPORTANCE_NONE;
        }

        Notification notification = systemStatus ? liveNotification(
                localized(R.string.live_status), localized(R.string.notif_text), null)
                : new NotificationCompat.Builder(this, CHANNEL_ID)
                    .setContentTitle(localized(R.string.notif_title))
                    .setContentText(localized(R.string.notif_text))
                    .setSmallIcon(R.drawable.ic_notification_knight)
                    .setOngoing(true)
                    .addAction(0, localized(R.string.live_stop), serviceAction(ACTION_STOP, 1))
                    .build();

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(CAPTURE_NOTIFICATION, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        } else {
            startForeground(CAPTURE_NOTIFICATION, notification);
        }
        startService(new Intent(this, OverlayService.class)
                .putExtra(OverlayService.EXTRA_HIDE_PANEL, systemStatus));
    }

    private String localized(int stringId) {
        return LocaleText.wrap(this).getString(stringId);
    }

    private PendingIntent serviceAction(String action, int requestCode) {
        return PendingIntent.getService(this, requestCode,
                new Intent(this, ScreenCaptureService.class).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification liveNotification(String title, String detail, String chip) {
        Intent openAnalysis = new Intent(this, MainActivity.class)
                .setAction(MainActivity.ACTION_SHOW_ANALYSIS)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent open = PendingIntent.getActivity(this, 7, openAnalysis,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, LIVE_CHANNEL)
                .setContentTitle(title)
                .setContentText(detail)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(detail))
                .setContentIntent(open)
                .setSmallIcon(R.drawable.ic_notification_knight)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setOngoing(true)
                .addAction(0, localized(R.string.live_my_turn), serviceAction(ACTION_MY_TURN, 2))
                .addAction(0, localized(R.string.live_other_turn), serviceAction(ACTION_OTHER_TURN, 3))
                .addAction(0, localized(R.string.live_stop), serviceAction(ACTION_STOP, 1));
        if (Build.VERSION.SDK_INT >= 36) {
            builder.setRequestPromotedOngoing(true);
            builder.setShortCriticalText(chip);
        }
        return builder.build();
    }

    private void scheduleNotification() {
        if (systemStatus && running && notificationHandler != null
                && notificationPending.compareAndSet(false, true)) {
            notificationHandler.postDelayed(publishStatus, 500);
        }
    }

    private void publishNotification() {
        if (!running || !systemStatus) return;
        if (Prefs.streamPrivacy(this)) {
            String title = localized(R.string.live_status);
            String detail = localized(R.string.stream_privacy_notification);
            if (!detail.equals(lastNotificationContent)) {
                lastNotificationContent = detail;
                getSystemService(NotificationManager.class).notify(CAPTURE_NOTIFICATION,
                        liveNotification(title, detail, null));
            }
            return;
        }
        Side turn = sessionTurn;
        String title = localized(turn == Side.WHITE ? R.string.live_white
                : turn == Side.BLACK ? R.string.live_black : R.string.live_status);
        String move = sessionMove;
        String detail = LocaleText.status(this, sessionStatus);
        if (!move.isEmpty()) detail = LocaleText.status(this, move) + " · " + detail;
        String content = title + "\n" + detail;
        if (content.equals(lastNotificationContent)) return;
        lastNotificationContent = content;
        String chip = turn == null ? null : localized(turn == Side.WHITE ? R.string.live_chip_white : R.string.live_chip_black);
        getSystemService(NotificationManager.class).notify(CAPTURE_NOTIFICATION,
                liveNotification(title, detail, chip));
    }

    @Override public void onDestroy() {
        Prefs.get(this).unregisterOnSharedPreferenceChangeListener(privacyListener);
        running=false; sessionStatus="Idle"; sessionMove="";
        if (notificationHandler != null) notificationHandler.removeCallbacks(publishStatus);
        if (worker != null) worker.removeCallbacksAndMessages(null);
        try { if (engine != null) engine.stop(); } catch (Exception ignored) {}
        if (virtualDisplay != null) virtualDisplay.release();
        if (reader != null) reader.close();
        if (projection != null) projection.stop();
        if (workerThread != null) workerThread.quitSafely();
        stopService(new Intent(this, com.opencheps.overlay.OverlayService.class));
        super.onDestroy();
    }
}
