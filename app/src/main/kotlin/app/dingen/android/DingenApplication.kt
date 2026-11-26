package app.dingen.android

import android.app.Application
import app.dingen.android.data.Repository

class DingenApplication : Application() {
    /** The one repository of the app: the session, the replica and sync. */
    val repository: Repository by lazy { Repository(this) }
}
