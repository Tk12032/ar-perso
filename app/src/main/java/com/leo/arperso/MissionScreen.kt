package com.leo.arperso

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.android.filament.ColorGrading
import io.github.sceneview.Scene
import io.github.sceneview.math.Position
import io.github.sceneview.node.ModelNode
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberModelLoader
import io.github.sceneview.rememberNodes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/** Une enquête, de l'entrée dans la zone au récapitulatif. */
@Composable
fun MissionScreen(hunt: Hunt, player: Player, onExit: () -> Unit) {
    val context = LocalContext.current
    var hasCamera by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCamera = it }
    LaunchedEffect(Unit) { if (!hasCamera) launcher.launch(Manifest.permission.CAMERA) }
    // Autorisation donnée depuis les réglages : on la voit en revenant.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) hasCamera = hasCamera || ContextCompat.checkSelfPermission(
                context, Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (hasCamera) {
            MissionContent(hunt, player, onExit)
        } else {
            BackHandler(onBack = onExit)
            Hint("L'application a besoin de la caméra.", Modifier.align(Alignment.Center))
            Column(
                Modifier.align(Alignment.BottomCenter).systemBarsPadding().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TopChip("AUTORISER DANS LES RÉGLAGES") {
                    context.startActivity(
                        android.content.Intent(
                            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.fromParts("package", context.packageName, null)
                        )
                    )
                }
                TopChip("◀ CARTE", onExit)
            }
        }
    }
}

@Composable
private fun MissionContent(hunt: Hunt, player: Player, onExit: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val creature = remember { Creature.of(hunt.creature) }
    val tuning = hunt.tuning

    // --- Outils, carnet, fin de mission
    var tool by remember { mutableStateOf(Tool.NONE) }
    var notebookOpen by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(emptySet<Ev>()) }
    var guess by remember { mutableStateOf<Creature?>(null) }
    var undecided by remember { mutableStateOf(false) }
    var ended by remember { mutableStateOf<EndReason?>(null) }
    var sending by remember { mutableStateOf(false) }
    var verdict by remember { mutableStateOf<Verdict?>(null) }
    var ranking by remember { mutableStateOf<List<RankRow>>(emptyList()) }
    var sendError by remember { mutableStateOf<String?>(null) }
    var noticeSeen by remember { mutableStateOf(Progress.noticeSeen(context)) }
    var confirmQuit by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf<String?>(null) }
    var debug by remember { mutableStateOf(false) }
    var inBackground by remember { mutableStateOf(false) }

    // --- Étalonnage du sol : demandé au premier lancement, refaisable depuis le menu.
    var calibration by remember { mutableStateOf(Calibration.load(context)) }
    var calibStep by remember { mutableStateOf(if (calibration.done) CalibStep.NONE else CalibStep.AIM) }
    var markerPos by remember { mutableStateOf(0f to -Calibration.AIM_DISTANCE_M) }
    val calibrating = calibStep != CalibStep.NONE

    // --- Scène 3D, caméra, sons
    val engine = rememberEngine()
    val modelLoader = rememberModelLoader(engine)
    val cameraNode = rememberCameraNode(engine)
    val childNodes = rememberNodes()
    val verticalFovDeg = remember { backCameraVerticalFovDegrees(context) }
    val view = remember { GhoulView(verticalFovDeg) }
    val audio = remember { HorrorAudio() }
    var cameraView by remember { mutableStateOf<FootageCameraView?>(null) }
    fun model(path: String) = ModelNode(modelInstance = modelLoader.createModelInstance(path), autoAnimate = false).also {
        it.isVisible = false
        childNodes += it
    }
    val ghoul = remember {
        // Même teinte pour toutes pendant la mission : la couleur donnerait la réponse.
        model(GHOUL_MODEL).also { tintSkin(it, if (tuning.neutralTint) Creature.PALE.color else creature.color) }
    }
    val shadow = remember { model(SHADOW_MODEL) }
    val marker = remember { model(MARKER_MODEL) }

    // --- Position du joueur
    val fix by rememberLocation(true)
    val compass by rememberHeading(fix)
    val zone = hunt.zone
    val frame = remember { LocalFrame(zone?.lat ?: hunt.lairLat ?: 0.0, zone?.lon ?: hunt.lairLon ?: 0.0) }
    val tracker = remember { PlayerTracker(context, frame, calibration.phoneHeight) }
    DisposableEffect(Unit) {
        tracker.start(
            Build.VERSION.SDK_INT < 29 || ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACTIVITY_RECOGNITION
            ) == PackageManager.PERMISSION_GRANTED
        )
        onDispose { tracker.stop() }
    }
    LaunchedEffect(fix) { fix?.let { tracker.onFix(it) } }
    LaunchedEffect(compass) { tracker.heading = compass }

    // --- La mission
    var mission by remember { mutableStateOf<Mission?>(null) }
    var state by remember { mutableStateOf(MissionState()) }
    var moving by remember { mutableStateOf(false) }
    var asked by remember { mutableStateOf(false) }

    fun torchWanted() = tool == Tool.LAMP && !notebookOpen && !calibrating && !inBackground && state.battery > 0

    LaunchedEffect(Unit) {
        var last = System.nanoTime()
        var yawOffset = 0.0
        var jamUntil = 0L
        var hintUntil = 0L
        var silenced = false
        while (ended == null && verdict == null) {
            delay(100)
            val nowNs = System.nanoTime()
            val dt = (nowNs - last) / 1e9
            last = nowNs
            if (calibrating || inBackground || sending || sendError != null || !noticeSeen) {
                if (!silenced) { audio.hush(); silenced = true }
                continue
            }
            silenced = false
            val p = tracker.position ?: continue
            val m = mission ?: Mission(
                creature = creature,
                behavior = hunt.behavior,
                tuning = tuning,
                inZone = { v -> zone?.let { z -> frame.toLatLon(v).let { (la, lo) -> z.contains(la, lo) } } ?: true },
                zoneRadius = zone?.radiusM ?: 40.0,
                player = p,
                firstMission = !Progress.hasPlayed(context),
                start = if (hunt.lairLat != null && hunt.lairLon != null) frame.toXY(hunt.lairLat, hunt.lairLon) else null,
                immediate = hunt.immediate,
            ).also { mission = it }

            // En rencontre, le gyroscope remplace la boussole : même repère que l'image, et pas de saut.
            val heading = if (m.state.encounter) {
                ((Math.toDegrees(view.localYaw() - yawOffset) % 360 + 360) % 360).toFloat()
            } else compass
            moving = tracker.isMoving()
            val events = m.tick(
                MissionInput(
                    dt = dt, player = p, heading = heading, moving = moving, steps = tracker.steps,
                    speed = tracker.speed(), tool = if (notebookOpen) Tool.NONE else tool,
                    framed = view.framed, ask = asked, notebookOpen = notebookOpen,
                )
            )
            asked = false
            val s = m.state
            state = s

            for (e in events) when (e) {
                is MissionEvent.EncounterStart -> {
                    yawOffset = view.localYaw() - Math.toRadians(compass.toDouble())
                    view.disturb(0.5f)
                    // Perceptible quel que soit l'outil, téléphone baissé compris.
                    audio.glitch()
                    buzz(context, 90)
                }
                is MissionEvent.PhaseChanged -> if (e.phase == Phase.RETREAT && s.encounter) buzz(context, 40, 120, 40)
                is MissionEvent.EncounterEnd, is MissionEvent.Silence -> Unit
                is MissionEvent.TelegraphStart -> audio.telegraph(if (s.cycle <= 1) 0.7f else 1f)
                is MissionEvent.TelegraphCancel -> audio.telegraphStop()
                is MissionEvent.PassThrough -> {
                    audio.telegraphStop()
                    audio.passThrough()
                    buzz(context, 250)
                    view.disturb(0.8f)
                    jamUntil = nowNs + (tuning.jam * 1e9).toLong()
                }
                is MissionEvent.HoldBroken -> view.disturb(0.7f)
                is MissionEvent.Sign -> when (e.ev) {
                    Ev.VOICE -> audio.voiceWord()
                    Ev.STEPS -> audio.steps()
                    Ev.LIGHT -> {
                        audio.cry()
                        // La lampe vacille trois fois (moins de 3 clignotements par seconde).
                        launch {
                            repeat(3) {
                                cameraView?.torch = false; delay(200)
                                cameraView?.torch = torchWanted(); delay(250)
                            }
                        }
                    }
                    Ev.CAMERA -> view.disturb(0.3f)
                    Ev.EMF5, Ev.COLD -> Unit // visibles sur l'appareil
                }
                is MissionEvent.Decoy -> when (e.ev) {
                    Ev.VOICE -> audio.voiceChopped()
                    Ev.STEPS -> audio.crack()
                    Ev.LIGHT -> audio.growl()
                    else -> Unit
                }
                is MissionEvent.Hint -> {
                    hint = Texts.hint(e.id, e.tool)
                    hintUntil = nowNs + if (e.id == HintId.PASSED_THROUGH) 3_000_000_000L else 6_000_000_000L
                }
                is MissionEvent.End -> ended = e.reason
            }
            if (hint != null && nowNs > hintUntil) hint = null

            // La créature dans la scène
            view.present = s.encounter
            if (s.encounter) {
                val rel = s.creature - s.anchor
                val a = yawOffset + Math.toRadians(rel.bearing)
                view.setTarget((sin(a) * rel.length).toFloat(), (-cos(a) * rel.length).toFloat(),
                    moving = s.creatureSpeed > 0.05, travel = s.phase == Phase.RETREAT)
            }

            // Sons continus
            val listening = !notebookOpen && !s.jammed
            audio.jamOn = nowNs < jamUntil && tool != Tool.NONE && !notebookOpen
            audio.staticOn = tool == Tool.CAMCORDER && !notebookOpen
            audio.radioOn = tool == Tool.RADIO && listening
            audio.heartbeatInterval = if (s.telegraph) 0.42f else 0f
            audio.heartbeatVolume = 0.7f
            audio.beepInterval = when {
                tool != Tool.EMF || !listening -> 0f
                s.emfLevel >= 5 -> 0.06f
                s.emf < 0.05 -> 2.5f // tic lent : allumé, mais ne capte rien
                else -> 1.4f - 1.3f * s.emf.pow(0.8).toFloat()
            }
            audio.beepPitch = if (s.emfLevel >= 5) 3000f else 1300f + 1300f * s.emf.toFloat()
        }
        audio.hush()
        view.present = false
        tool = Tool.NONE
        if (verdict == null) notebookOpen = true
    }

    // --- Effets liés à l'outil en main
    val footage = tool == Tool.CAMCORDER && !notebookOpen
    val torch = torchWanted()
    LaunchedEffect(footage, calibrating, cameraView) {
        view.footage = footage && !calibrating
        cameraView?.footageMode = footage || calibrating
        cameraView?.clean = calibrating
    }
    LaunchedEffect(torch, footage, calibrating, cameraView) { cameraView?.torch = torch }
    LaunchedEffect(calibration) {
        view.phoneHeight = calibration.phoneHeight
        view.setFov(verticalFovDeg * calibration.fovScale)
    }

    // Son : coupé et mission en pause quand l'appli passe en arrière-plan.
    DisposableEffect(Unit) {
        audio.start()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> { audio.muted = true; inBackground = true }
                Lifecycle.Event.ON_RESUME -> { audio.muted = false; inBackground = false }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            audio.release()
        }
    }

    // Gyroscope : oriente la caméra 3D comme le téléphone.
    DisposableEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) ?: sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val r = FloatArray(9)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(r, event.values)
                view.setSensorRotation(r)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensor?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        onDispose { sm.unregisterListener(listener) }
    }

    /** [giveUp] : voir le résultat sans attendre le réseau ; le carnet partira à la prochaine enquête. */
    fun conclude(giveUp: Boolean = false) {
        if (sending) return
        sending = true
        sendError = null
        scope.launch {
            val s = state
            val answer = if (undecided) null else guess
            fun local(ranked: Boolean, note: String) =
                Scoring.score(creature, answer, checked, s.shown, s.filmSeconds, s.contacts, ranked, note)
            val v = if (hunt.id <= 0) {
                local(false, "Enquête hors ligne, non classée.")
            } else if (giveUp) {
                PendingNotebook.save(context, hunt.id, Api.notebookBody(answer, checked, s.shown, s.filmSeconds, s.contacts))
                local(false, "Carnet en attente : il sera envoyé à ta prochaine enquête.")
            } else try {
                Api.submitNotebook(player.token, hunt.id, answer, checked, s.shown, s.filmSeconds, s.contacts)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is ApiException && e.code == 409) {
                    local(true, "Ton carnet était déjà arrivé.") // la réponse précédente s'était perdue
                } else {
                    sendError = if (e is ApiException) e.message ?: "Erreur du serveur." else "Pas de réseau ici."
                    sending = false
                    return@launch
                }
            }
            Progress.markPlayed(context)
            verdict = v
            notebookOpen = false
            sending = false
            ranking = runCatching { Api.leaderboard() }.getOrDefault(emptyList()).map { it.copy(me = it.pseudo == player.pseudo) }
        }
    }

    BackHandler {
        when {
            verdict != null || !noticeSeen -> onExit()
            sending -> Unit
            sendError != null -> sendError = null
            confirmQuit -> confirmQuit = false
            notebookOpen && ended == null -> notebookOpen = false
            else -> confirmQuit = true
        }
    }

    Box(Modifier.fillMaxSize()) {
        // 1) Scène 3D (surface transparente, au-dessus de l'image du caméscope)
        Scene(
            modifier = Modifier.fillMaxSize(),
            engine = engine,
            modelLoader = modelLoader,
            cameraNode = cameraNode,
            cameraManipulator = null,
            childNodes = childNodes,
            isOpaque = false,
            onViewCreated = {
                setZOrderOnTop(false)
                setZOrderMediaOverlay(true)
                cameraNode.focalLength = focalLengthFor(verticalFovDeg * calibration.fovScale)
                addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                    if (v.height > 0) view.aspect = v.width.toFloat() / v.height
                }
                // Rendu basse définition et quasi noir et blanc, pour coller à l'image VHS.
                this.view.dynamicResolutionOptions = this.view.dynamicResolutionOptions.apply {
                    enabled = true
                    minScale = 0.4f
                    maxScale = 0.4f
                    quality = com.google.android.filament.View.QualityLevel.LOW
                }
                this.view.colorGrading = ColorGrading.Builder()
                    .saturation(0.15f)
                    .contrast(1.3f)
                    .exposure(-0.4f)
                    .build(engine)
            },
            onFrame = { nanos ->
                val focal = focalLengthFor(verticalFovDeg * calibration.fovScale)
                if (abs(cameraNode.focalLength - focal) > 1e-3) cameraNode.focalLength = focal
                view.update(nanos, ghoul, shadow, cameraNode)
                cameraView?.glitch = view.glitch
                marker.isVisible = calibStep == CalibStep.ADJUST
                marker.position = Position(markerPos.first, -calibration.phoneHeight, markerPos.second)
            }
        )

        // 2) Caméra : aperçu normal, ou image dégradée au caméscope
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx -> FootageCameraView(ctx, lifecycleOwner).also { cameraView = it } },
            onRelease = { it.release() }
        )

        // 3) Interface
        val v = verdict
        if (v != null) {
            RecapScreen(v, ranking, onExit)
        } else if (calibrating) {
            CalibrationOverlay(
                step = calibStep,
                calibration = calibration,
                onAim = {
                    view.aim()?.let { (fx, fz, down) ->
                        val d = Calibration.AIM_DISTANCE_M
                        val h = (d * tan(down)).coerceIn(Calibration.MIN_HEIGHT, Calibration.MAX_HEIGHT)
                        markerPos = fx * d to fz * d
                        calibration = calibration.copy(phoneHeight = h)
                        calibStep = CalibStep.ADJUST
                    }
                },
                onChange = { calibration = it },
                onRestart = { calibStep = CalibStep.AIM },
                onDone = {
                    calibration = calibration.copy(done = true)
                    Calibration.save(context, calibration)
                    calibStep = CalibStep.NONE
                },
            )
        } else if (notebookOpen) {
            NotebookScreen(
                checked = checked,
                guess = guess,
                undecided = undecided,
                forced = ended?.let { Texts.end(it) },
                sending = sending,
                onToggle = { checked = if (it in checked) checked - it else checked + it },
                onGuess = { guess = it; undecided = it == null },
                onConclude = { conclude() },
                onClose = { notebookOpen = false },
            )
        } else {
            when (tool) {
                Tool.CAMCORDER -> FootageOverlay({ view.glitch }, state.tapeSeconds, state.hold, state.jammed)
                Tool.EMF -> EmfScreen(state.emfLevel, state.jammed)
                Tool.LAMP -> LampOverlay(state.battery, state.jammed)
                Tool.RADIO -> RadioScreen(state.questionReady, state.jammed, onAsk = { asked = true })
                Tool.THERMO -> ThermoScreen(state.temperature, state.jammed)
                Tool.NONE -> Unit
            }
            if (mission != null && (moving || state.tooFast)) WalkingVeil(state.tooFast)
            HintBanner(if (mission == null) "Je cherche ta position… Reste à l'air libre." else hint)
            ToolBar(
                current = tool,
                battery = state.battery,
                onSelect = { tool = if (tool == it) Tool.NONE else it },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
            val presence = when {
                state.phase == Phase.RETREAT && state.cycle > 0 -> Texts.LEAVING
                state.encounter -> Texts.HERE
                else -> null
            }
            presence?.let {
                Text(
                    it, color = Color(0xFFF1E6CF), fontFamily = FontFamily.Monospace, fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.TopStart).systemBarsPadding().padding(top = 22.dp, start = 12.dp)
                        .background(Color(0xB3000000), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            Column(
                Modifier.align(Alignment.TopEnd).systemBarsPadding().padding(top = 12.dp, end = 12.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TopChip("✎ CARNET") { menuOpen = false; notebookOpen = true }
                    TopChip("⋮") { menuOpen = !menuOpen }
                }
                if (menuOpen) {
                    TopChip("Réglage du sol") { menuOpen = false; calibStep = CalibStep.AIM }
                    // Il montre les signes et le comportement : en mission de test seulement.
                    if (hunt.test) TopChip("Écran technique") { menuOpen = false; debug = !debug }
                    TopChip("✕ Quitter") { menuOpen = false; confirmQuit = true }
                }
            }
            if (hunt.test && debug) DebugPanel(state, tracker, Modifier.align(Alignment.CenterStart))
        }
        sendError?.let {
            ConfirmPanel(
                Texts.SEND_TITLE, Texts.sendBody(it), Texts.SEND_RETRY, Texts.SEND_LATER,
                onConfirm = { conclude() }, onCancel = { conclude(giveUp = true) },
            )
        }
        if (!noticeSeen) ConfirmPanel(
            Texts.NOTICE_TITLE, Texts.NOTICE_BODY, Texts.NOTICE_YES, Texts.NOTICE_NO,
            onConfirm = { Progress.markNotice(context); noticeSeen = true }, onCancel = onExit,
        )
        if (confirmQuit) ConfirmPanel(
            Texts.QUIT_TITLE, Texts.QUIT_BODY, Texts.QUIT_YES, Texts.QUIT_NO,
            onConfirm = onExit, onCancel = { confirmQuit = false }, confirmIsMain = false,
        )
    }
}

@Composable
private fun DebugPanel(s: MissionState, tracker: PlayerTracker, modifier: Modifier) {
    Text(
        String.format(
            "%s · cycle %d · %.0f s%s\ncréature à %.1f m · %s · %.1f m/s · angle %.0f°\n" +
                "EMF %d (%.2f) · %.1f °C · emprise %.0f %% · contacts %d\nsignes : %s\n" +
                "%d pas (%s) · %.1f m/s · GPS ± %.0f m",
            s.phase, s.cycle, s.elapsed, if (s.encounter) " · RENCONTRE" else "",
            s.distance, s.activity, s.creatureSpeed, s.relDeg,
            s.emfLevel, s.emf, s.temperature, s.hold * 100, s.contacts,
            s.shown.joinToString { it.key }.ifEmpty { "aucun" },
            tracker.steps, if (tracker.usingStepSensor) "podomètre" else "accéléromètre", tracker.speed(), tracker.gpsAccuracy
        ),
        color = Color(0xFF7CFF8A), fontFamily = FontFamily.Monospace, fontSize = 11.sp,
        modifier = modifier.padding(12.dp).background(Color(0xCC000000), RoundedCornerShape(8.dp)).padding(8.dp)
    )
}

/** Ce que le joueur a déjà vécu (pour n'expliquer qu'une fois). */
private object Progress {
    private fun prefs(c: Context) = c.getSharedPreferences("progress", Context.MODE_PRIVATE)
    fun hasPlayed(c: Context) = prefs(c).getBoolean("played", false)
    fun noticeSeen(c: Context) = prefs(c).getBoolean("notice", false)
    fun markNotice(c: Context) = prefs(c).edit().putBoolean("notice", true).apply()
    fun markPlayed(c: Context) = prefs(c).edit().putBoolean("played", true).apply()
}

/** Vibration : durées en ms, alternant vibration et pause. */
private fun buzz(context: Context, vararg ms: Long) {
    val vibrator = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }
    vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, *ms), -1))
}
