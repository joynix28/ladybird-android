// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import io.github.joynix28.browser.engine.EngineCommands
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.Position
import io.github.joynix28.browser.engine.Question

/** Tells the engine where the device is, from the system alone: nothing goes to a service for it. */
class LocationSource(private val context: Context, private val commands: EngineCommands) {
    private val manager = context.getSystemService(LocationManager::class.java)
    private val watches = mutableMapOf<Long, LocationListener>()

    val hasPermission: Boolean
        get() = PERMISSIONS.any { permission ->
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        }

    private fun provider(): String? {
        val providers = manager.getProviders(true)
        return listOf(LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .firstOrNull { it in providers }
    }

    @SuppressLint("MissingPermission")
    fun answer(question: Question.Position) {
        if (!hasPermission) return commands.answer(question, position = null, isDenied = true)
        val provider = provider() ?: return commands.answer(question, position = null, isDenied = false)
        manager.getCurrentLocation(provider, CancellationSignal(), ContextCompat.getMainExecutor(context)) { location ->
            commands.answer(question, location?.let(::positionOf), isDenied = false)
        }
    }

    fun handle(event: EngineEvent) {
        when (event) {
            is EngineEvent.PositionWatchStarted -> watch(event.watch)
            is EngineEvent.PositionWatchStopped -> watches.remove(event.watch)?.let(manager::removeUpdates)
            EngineEvent.Stopped -> {
                watches.values.forEach(manager::removeUpdates)
                watches.clear()
            }
            else -> {}
        }
    }

    @SuppressLint("MissingPermission")
    private fun watch(watch: Long) {
        val provider = provider()
        if (!hasPermission || provider == null) {
            commands.sendPosition(watch, position = null, isDenied = !hasPermission)
            return
        }
        val listener = LocationListener { location -> commands.sendPosition(watch, positionOf(location), false) }
        watches[watch] = listener
        manager.requestLocationUpdates(
            provider,
            INTERVAL_IN_MILLISECONDS,
            0f,
            ContextCompat.getMainExecutor(context),
            listener,
        )
    }

    companion object {
        val PERMISSIONS = arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
        private const val INTERVAL_IN_MILLISECONDS = 2000L

        fun positionOf(location: Location) = Position(
            latitude = location.latitude,
            longitude = location.longitude,
            accuracy = location.accuracy.toDouble(),
            altitude = location.altitude.takeIf { location.hasAltitude() },
            altitudeAccuracy = location.verticalAccuracyMeters.toDouble().takeIf { location.hasVerticalAccuracy() },
            heading = location.bearing.toDouble().takeIf { location.hasBearing() },
            speed = location.speed.toDouble().takeIf { location.hasSpeed() },
        )
    }
}
