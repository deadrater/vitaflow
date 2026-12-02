package com.deadrater.vitaflow.lab

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

class PermissionsRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp)) {
                    Text(stringResource(R.string.health_title), style = MaterialTheme.typography.headlineSmall)
                    Text(stringResource(R.string.health_rationale), modifier = Modifier.padding(vertical = 16.dp))
                    TextButton(onClick = { finish() }) { Text(stringResource(R.string.back)) }
                }
            }
        }
    }
}
