package com.pwfauth.demo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.runtime.remember
import com.pwfauth.demo.ui.EndedDialog
import com.pwfauth.demo.ui.HomeScreen
import com.pwfauth.demo.ui.PwfTheme
import com.pwfauth.demo.ui.SignInScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            PwfTheme {
                val auth = remember { (application as? DemoApp)?.auth ?: AuthController(applicationContext) }
                val current = auth.session
                if (current == null) SignInScreen(auth) else HomeScreen(auth, current)
                auth.ended?.let { EndedDialog(it) { auth.dismissEnded() } }
            }
        }
    }
}
