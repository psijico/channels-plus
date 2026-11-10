package app.channelsplus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import app.channelsplus.ui.MainScreen
import app.channelsplus.ui.MainViewModel
import app.channelsplus.ui.theme.ChannelsPlusTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            ChannelsPlusTheme {
                MainScreen(viewModel(factory = MainViewModel.Factory))
            }
        }
    }
}
