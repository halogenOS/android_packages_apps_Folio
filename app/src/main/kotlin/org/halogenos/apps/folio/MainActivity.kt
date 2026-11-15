// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import org.halogenos.apps.folio.core.library.AccessRequest
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.library.screen.LibraryServices
import org.halogenos.apps.folio.library.screen.toClipData
import org.halogenos.apps.folio.store.library.contentUri
import org.halogenos.apps.folio.ui.AppTheme
import org.halogenos.apps.folio.viewer.ViewerServices

class MainActivity : ComponentActivity() {
    private val services by lazy { appServices }
    private val launch = mutableStateOf<LaunchRequest>(LaunchRequest.Browse)
    private val permissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            services.refreshPermissions(this)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        launch.value = LaunchRequest.of(intent)
        services.refreshPermissions(this)
        val factory = ActionsModel.factory(contentResolver, services.library)
        val actions = ViewModelProvider(this, factory)[ActionsModel::class.java].actions
        val library = with(services) {
            LibraryServices(
                library,
                thumbnails,
                settings,
                descriptions,
                photoDetails,
                actions,
                this::licenseTexts,
                Dispatchers.Default,
            )
        }
        val viewer = with(services) {
            ViewerServices(
                photos = PhotoStills(photos, photoBudget),
                posters = PosterStills(thumbnails),
                motion = MotionPhotoClips(motionClips),
                settings = settings.viewer,
                wallpapers = SystemWallpapers(wallpapers),
                playbackPositions = playbackPositions,
            )
        }
        val requests = ShellRequests(::requestAccess, ::returnSelection, ::finish)
        setContent {
            val appearance by services.settings.appearance.collectAsStateWithLifecycle()
            val permissions by services.permissions.collectAsStateWithLifecycle()
            val dark = appearance.theme.isDark(isSystemInDarkTheme())
            LaunchedEffect(dark) {
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(bars, bars)
            }
            AppTheme(dark) {
                permissions?.let { AppShell(library, viewer, services.resolver, it, launch.value, requests) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        services.refreshPermissions(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        launch.value = LaunchRequest.of(intent)
    }

    private fun requestAccess() {
        when (services.refreshPermissions(this).request) {
            AccessRequest.OPEN_SETTINGS -> startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
            )
            AccessRequest.ASK -> {
                services.settings.markAccessRequested()
                permissionRequest.launch(requestedPermissions.toTypedArray())
            }
        }
    }

    private fun returnSelection(items: List<MediaItem>) {
        val result = Intent().setDataAndType(items.first().contentUri, items.first().type?.value)
        result.clipData = items.toClipData(contentResolver)
        result.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        setResult(RESULT_OK, result)
        finish()
    }
}
