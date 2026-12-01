package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.example.control.Command
import com.example.control.BindingsStore
import com.example.control.ClickTuning
import com.example.gesture.CameraFacing
import com.example.gesture.ClickTrigger
import com.example.control.ScrollTuning
import com.example.control.CommandList
import com.example.power.PowerMode
import com.example.service.StarkAccessibilityService
import com.example.service.StarkVisionService
import com.example.ui.EngineStatus
import com.example.ui.SetupStep
import com.example.ui.StarkControlCenter
import com.example.ui.theme.StarkHUDTheme
import kotlinx.coroutines.delay

/**
 * Écran de configuration du contrôleur gestuel.
 *
 * L'application n'est pas un lanceur. Il l'a été, et c'était une erreur de périmètre : présenter une
 * grille d'applications en faisait un candidat au rôle d'écran d'accueil, ce qui entrait en
 * conflit avec le lanceur de l'utilisateur et rendait ambiguë l'action « Accueil » du contrôle
 * gestuel — elle pouvait y ramener. L'écran ne sert donc plus qu'à configurer,
 * allumer et observer le contrôleur.
 *
 * L'activité ne pilote plus la caméra elle-même. Toute la vision vit désormais dans
 * [StarkVisionService], pour deux raisons : le contrôle gestuel doit survivre à la sortie de
 * l'application, et deux clients caméra simultanés seraient de toute façon refusés par le système.
 * L'activité se contente donc de configurer, d'allumer, et d'observer.
 */
class MainActivity : ComponentActivity() {

    private var cameraGranted by mutableStateOf(false)
    private var overlayGranted by mutableStateOf(false)
    private var accessibilityGranted by mutableStateOf(false)
    private var notificationsGranted by mutableStateOf(true)

    private var status by mutableStateOf(
        EngineStatus(isRunning = false, confidence = 0f, fps = 0, latencyMs = 0, visionError = null)
    )
    private lateinit var bindingsStore: BindingsStore
    private var commands by mutableStateOf(CommandList())
    private var clickTuning by mutableStateOf(ClickTuning.DEFAULT)
    private var clickTrigger by mutableStateOf(ClickTrigger.DEFAULT)
    private var cameraFacing by mutableStateOf(CameraFacing.DEFAULT)
    private var scrollTuning by mutableStateOf(ScrollTuning.DEFAULT)

    private val requestCamera = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> cameraGranted = granted }

    private val requestNotifications = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> notificationsGranted = granted }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        bindingsStore = BindingsStore(this)
        commands = bindingsStore.loadCommands()
        clickTuning = bindingsStore.loadClickTuning()
        clickTrigger = bindingsStore.loadClickTrigger()
        cameraFacing = bindingsStore.loadCameraFacing()
        scrollTuning = bindingsStore.loadScrollTuning()
        refreshPermissions()

        setContent {
            StarkHUDTheme {
                // Rafraîchissement de la télémétrie. 5 Hz suffit à l'affichage : le service, lui,
                // traite les gestes à la cadence de la caméra.
                LaunchedEffect(Unit) {
                    while (true) {
                        val state = StarkVisionService.latestState
                        status = EngineStatus(
                            isRunning = StarkVisionService.isRunning,
                            isPressed = StarkVisionService.pinchTelemetry.progress >= 1f,
                            confidence = state?.confidence ?: 0f,
                            fps = state?.fps ?: 0,
                            latencyMs = state?.latencyMs ?: 0,
                            visionError = state?.visionError,
                            powerMode = state?.powerMode ?: PowerMode.IDLE,
                            savingsRatio = state?.savingsRatio ?: 0f,
                            pinch = StarkVisionService.pinchTelemetry
                        )
                        delay(200)
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    StarkControlCenter(
                        status = status,
                        setupSteps = buildSetupSteps(),
                        commands = commands,
                        clickTuning = clickTuning,
                        clickTrigger = clickTrigger,
                        cameraFacing = cameraFacing,
                        scrollTuning = scrollTuning,
                        onToggleEngine = ::toggleEngine,
                        onClickTriggerChange = ::applyClickTrigger,
                        onCameraFacingChange = ::applyCameraFacing,
                        onClickTuningChange = ::applyClickTuning,
                        onScrollTuningChange = ::applyScrollTuning,
                        onToggleCommand = ::toggleCommand
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Les autorisations de superposition et d'accessibilité se règlent dans les paramètres
        // système : leur état ne peut être constaté qu'au retour dans l'application.
        refreshPermissions()
    }

    private fun refreshPermissions() {
        cameraGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        overlayGranted = Settings.canDrawOverlays(this)
        accessibilityGranted = isAccessibilityServiceEnabled()
        notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * Détermine si le service d'accessibilité est activé.
     *
     * `StarkAccessibilityService.isConnected` ne suffirait pas : le service n'est instancié
     * qu'une fois activé, or l'activité doit connaître l'état *avant* cela pour afficher l'étape
     * de configuration. On interroge donc le réglage système.
     */
    private fun isAccessibilityServiceEnabled(): Boolean {
        val expected = "$packageName/${StarkAccessibilityService::class.java.name}"
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabled)
        while (splitter.hasNext()) {
            if (splitter.next().equals(expected, ignoreCase = true)) return true
        }
        return false
    }

    private fun buildSetupSteps(): List<SetupStep> = listOf(
        SetupStep(
            title = "Accès à la caméra",
            explanation = "La caméra frontale suit votre main. Les images ne quittent jamais " +
                "l'appareil : l'analyse est entièrement locale.",
            isDone = cameraGranted,
            actionLabel = "Autoriser la caméra",
            onAction = { requestCamera.launch(Manifest.permission.CAMERA) }
        ),
        SetupStep(
            title = "Affichage par-dessus les applications",
            explanation = "Nécessaire pour dessiner le curseur au-dessus des autres applications. " +
                "Sans cette autorisation, vous piloteriez sans voir où vous pointez.",
            isDone = overlayGranted,
            actionLabel = "Ouvrir le réglage",
            onAction = {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        ),
        SetupStep(
            title = "Service d'accessibilité",
            explanation = "Seul ce service permet à une application d'agir en dehors d'elle-même : " +
                "appuyer, faire défiler, revenir en arrière. Sans lui, les gestes resteront " +
                "sans effet hors de cette application.",
            isDone = accessibilityGranted,
            actionLabel = "Activer dans les réglages",
            onAction = {
                startActivity(
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        ),
        SetupStep(
            title = "Notifications",
            explanation = "Android impose une notification permanente tant que la caméra est " +
                "utilisée en arrière-plan. Elle sert aussi à arrêter le contrôle gestuel.",
            isDone = notificationsGranted,
            actionLabel = "Autoriser les notifications",
            onAction = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        )
    )

    /**
     * Fait entrer ou sortir une commande du panneau, et transmet le changement au service.
     *
     * Le service relit sa configuration à chaque démarrage ; on le relance donc s'il tourne, pour
     * que le changement prenne effet immédiatement plutôt qu'au prochain lancement.
     */
    private fun toggleCommand(command: Command) {
        commands = commands.toggled(command)
        bindingsStore.saveCommands(commands)
        if (StarkVisionService.isRunning) StarkVisionService.start(this)
    }

    /**
     * Enregistre la fermeté du clic et l'applique immédiatement.
     *
     * Comme pour les associations, le service relit ses préférences à chaque démarrage : le
     * relancer est ce qui rend le changement perceptible tout de suite, au moment même où
     * l'utilisateur va l'essayer.
     */
    /**
     * Enregistre le geste qui enfonce le bouton.
     *
     * Le service est redémarré, et c'est voulu : la course apprise appartient au signal précédent.
     * La garder après un changement de geste ferait juger une ouverture de main contre la
     * référence d'un pincement, ce qui ne déclencherait rien.
     */
    /**
     * Enregistre la caméra qui capte la main.
     *
     * Le service est redémarré : l'analyseur porte le miroir, qui dépend de la caméra, et la
     * liaison doit être défaite pour que l'autre objectif soit choisi.
     */
    private fun applyCameraFacing(facing: CameraFacing) {
        cameraFacing = facing
        bindingsStore.saveCameraFacing(facing)
        if (StarkVisionService.isRunning) StarkVisionService.start(this)
    }

    private fun applyClickTrigger(trigger: ClickTrigger) {
        clickTrigger = trigger
        bindingsStore.saveClickTrigger(trigger)
        if (StarkVisionService.isRunning) StarkVisionService.start(this)
    }

    private fun applyClickTuning(tuning: ClickTuning) {
        clickTuning = tuning
        bindingsStore.saveClickTuning(tuning)
        if (StarkVisionService.isRunning) StarkVisionService.start(this)
    }

    /**
     * Enregistre la vivacité du défilement.
     *
     * Aucun redémarrage de service n'est nécessaire : le service d'accessibilité relit ce réglage
     * au début de chaque tracé, précisément pour que le changement prenne effet au geste suivant.
     */
    private fun applyScrollTuning(tuning: ScrollTuning) {
        scrollTuning = tuning
        bindingsStore.saveScrollTuning(tuning)
    }

    private fun toggleEngine(enabled: Boolean) {
        if (enabled) StarkVisionService.start(this) else StarkVisionService.stop(this)
    }
}
