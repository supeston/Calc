package dev.teffun.calc.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed interface InstallCallbackEvent {
    data class PendingUserAction(val intent: Intent) : InstallCallbackEvent
    data object Success : InstallCallbackEvent
    data class Aborted(val message: String?) : InstallCallbackEvent
    data class Failure(
        val reason: UpdateErrorReason,
        val message: String?
    ) : InstallCallbackEvent
}

object InstallEvents {
    private val _events = MutableSharedFlow<InstallCallbackEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<InstallCallbackEvent> = _events.asSharedFlow()

    fun hasActiveObserver(): Boolean = _events.subscriptionCount.value > 0

    fun emit(event: InstallCallbackEvent) {
        _events.tryEmit(event)
    }
}

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_RESULT) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val statusMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = extractConfirmIntent(intent)
                if (confirmIntent == null) {
                    InstallEvents.emit(
                        InstallCallbackEvent.Failure(UpdateErrorReason.INSTALL_FAILED, statusMessage)
                    )
                    return
                }
                if (InstallEvents.hasActiveObserver()) {
                    InstallEvents.emit(InstallCallbackEvent.PendingUserAction(confirmIntent))
                } else {
                    try {
                        confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(confirmIntent)
                    } catch (e: Exception) {
                        InstallEvents.emit(
                            InstallCallbackEvent.Failure(UpdateErrorReason.INSTALL_FAILED, e.message)
                        )
                    }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                InstallEvents.emit(InstallCallbackEvent.Success)
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                InstallEvents.emit(InstallCallbackEvent.Aborted(statusMessage))
            }
            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                InstallEvents.emit(
                    InstallCallbackEvent.Failure(UpdateErrorReason.PACKAGE_CONFLICT, statusMessage)
                )
            }
            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                InstallEvents.emit(
                    InstallCallbackEvent.Failure(UpdateErrorReason.INSUFFICIENT_STORAGE, statusMessage)
                )
            }
            PackageInstaller.STATUS_FAILURE_INVALID,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                InstallEvents.emit(
                    InstallCallbackEvent.Failure(UpdateErrorReason.PACKAGE_INVALID, statusMessage)
                )
            }
            else -> {
                InstallEvents.emit(
                    InstallCallbackEvent.Failure(UpdateErrorReason.INSTALL_FAILED, statusMessage)
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun extractConfirmIntent(source: Intent): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            source.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            source.getParcelableExtra(Intent.EXTRA_INTENT)
        }
    }

    companion object {
        const val ACTION_INSTALL_RESULT = "dev.teffun.calc.update.ACTION_INSTALL_RESULT"
    }
}
