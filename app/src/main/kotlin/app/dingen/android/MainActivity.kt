package app.dingen.android

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.dingen.android.ui.DingenRoot
import app.dingen.android.ui.theme.DingenTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) takeTask(intent)
        setContent {
            DingenTheme {
                DingenRoot()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeTask(intent)
    }

    /** A reminder notification opens its task. */
    private fun takeTask(intent: Intent?) {
        val id = intent?.getStringExtra(EXTRA_TASK_ID) ?: return
        (application as DingenApplication).taskToOpen.value = id
    }

    companion object {
        const val EXTRA_TASK_ID = "taskId"
    }
}
