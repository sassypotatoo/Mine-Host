package com.example.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.ui.navigation.Navigation

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MainAppContent()
        }
    }

    @Composable
    fun MainAppContent() {
        // Use a sample server ID for demonstration
        val serverId = "demo_server"
        Navigation(
            serverId = serverId,
            onReload = { /* TODO: implement reload logic */ },
            onHideCoordinates = { /* TODO: implement hide coordinates */ },
            onError = { /* TODO: implement error handling */ }
        )
    }
}