package com.example.securedialer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.securedialer.ui.DialerApp
import com.example.securedialer.ui.theme.SecureDialerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge() // system bar icon colors follow the system light/dark setting
        setContent {
            SecureDialerTheme {
                DialerApp()
            }
        }
    }
}
