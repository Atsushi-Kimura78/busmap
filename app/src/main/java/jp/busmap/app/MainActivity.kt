package jp.busmap.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import org.maplibre.android.MapLibre
import jp.busmap.app.ui.BusMapApp
import jp.busmap.app.ui.BusViewModel
import jp.busmap.app.ui.theme.BusMapTheme

class MainActivity : ComponentActivity() {

    private val viewModel: BusViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        MapLibre.getInstance(this)
        setContent {
            BusMapTheme {
                BusMapApp(viewModel)
            }
        }
    }
}
