package dev.teffun.calc

import android.app.Application
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewModelScope
import dev.teffun.calc.data.SettingsStore
import dev.teffun.calc.ui.CalcViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.rules.ExternalResource
import java.io.File
import java.util.UUID

class TestStorage : ExternalResource() {
    private val job = SupervisorJob()
    private val models = mutableListOf<CalcViewModel>()

    fun model(app: Application): CalcViewModel {
        val file = File(app.filesDir, "${UUID.randomUUID()}.preferences_pb")
        val data = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
        return CalcViewModel(app, SettingsStore(data)).also { models.add(it) }
    }

    override fun after() {
        models.forEach { it.viewModelScope.cancel() }
        runBlocking { withTimeout(5000) { job.cancelAndJoin() } }
    }
}
