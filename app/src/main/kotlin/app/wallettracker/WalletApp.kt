package app.wallettracker

import android.app.Application
import app.wallettracker.data.Prefs
import app.wallettracker.data.Repository
import app.wallettracker.data.WalletDb

/** Creates the database, repository and settings once for the whole app. */
class WalletApp : Application() {
    lateinit var repo: Repository
        private set
    lateinit var prefs: Prefs
        private set

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        repo = Repository(this, WalletDb(this))
    }
}
