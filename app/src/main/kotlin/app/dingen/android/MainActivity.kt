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
        (application as DingenApplication).prepareCompletionSound()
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

    /** A reminder notification opens its task; text shared from another app becomes a task. */
    private fun takeTask(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()
            if (text.isNotEmpty() || subject.isNotEmpty()) (application as DingenApplication).shared.value = subject to text
            return
        }
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.dataString?.let { app.dingen.android.ui.TaskLinks.idOf(it) }?.let { (application as DingenApplication).taskToOpen.value = it }
            return
        }
        val id = intent?.getStringExtra(EXTRA_TASK_ID) ?: return
        (application as DingenApplication).taskToOpen.value = id
    }

    companion object {
        const val EXTRA_TASK_ID = "taskId"
    }
}
