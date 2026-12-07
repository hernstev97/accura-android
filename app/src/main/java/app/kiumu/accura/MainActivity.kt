package app.kiumu.accura

import android.app.Application
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import app.kiumu.accura.ui.AccuraApp

/** Hält die Abhängigkeiten über die Lebensdauer der Activity hinaus, damit Drehen die Sitzung nicht verliert. */
class AccuraApplication : Application() {
    val graph: AppGraph by lazy { createAppGraph(this) }
}

class MainActivity : FragmentActivity() {
    private val graph: AppGraph
        get() = (application as AccuraApplication).graph

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (graph.requireSecureWindow) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        setContent { AccuraApp(graph) }
    }

    override fun onStart() {
        super.onStart()
        graph.appLock?.onAppForegrounded()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            graph.appLock?.onAppBackgrounded()
        }
    }
}
