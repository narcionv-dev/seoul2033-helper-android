package com.kkabi.seoul2033helper

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.kkabi.seoul2033helper.ui.HelperApp
import com.kkabi.seoul2033helper.ui.HelperState
import com.kkabi.seoul2033helper.ui.theme.Seoul2033Theme

class MainActivity : ComponentActivity() {

    private lateinit var helperState: HelperState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        helperState = HelperState(applicationContext)
        setContent {
            Seoul2033Theme {
                HelperApp(helperState)
            }
        }
    }
}
