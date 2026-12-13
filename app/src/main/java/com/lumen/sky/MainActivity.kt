package com.lumen.sky

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.lumen.sky.model.Place
import com.lumen.sky.model.Places
import com.lumen.sky.ui.LumenApp
import com.lumen.sky.ui.LumenTheme
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

class MainActivity : ComponentActivity() {

    private val prefs by lazy { getSharedPreferences("lumen", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        setContent {
            LumenTheme {
                var device by remember { mutableStateOf(savedDevicePlace()) }
                var place by remember {
                    mutableStateOf(
                        prefs.getString("place", null)?.let { key ->
                            if (key == "device") device else Places.byKey(key)
                        } ?: Places.default
                    )
                }

                fun choose(p: Place) {
                    place = p
                    prefs.edit().putString("place", p.key).apply()
                }

                fun locate() {
                    fetchLocation { loc ->
                        val p = devicePlaceFrom(loc.latitude, loc.longitude)
                        prefs.edit()
                            .putFloat("dev_lat", loc.latitude.toFloat())
                            .putFloat("dev_lon", loc.longitude.toFloat())
                            .apply()
                        device = p
                        choose(p)
                    }
                }

                val permission = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted -> if (granted) locate() }

                LumenApp(
                    place = place,
                    devicePlace = device,
                    onPlaceChosen = ::choose,
                    onRequestLocation = {
                        if (hasLocationPermission()) locate()
                        else permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    },
                )
            }
        }
    }

    private fun hasLocationPermission() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun savedDevicePlace(): Place? {
        if (!prefs.contains("dev_lat")) return null
        return devicePlaceFrom(prefs.getFloat("dev_lat", 0f).toDouble(), prefs.getFloat("dev_lon", 0f).toDouble())
    }

    private fun devicePlaceFrom(lat: Double, lon: Double): Place {
        val ns = if (lat >= 0) "N" else "S"
        val ew = if (lon >= 0) "E" else "W"
        return Place(
            name = "My location",
            region = String.format(Locale.US, "%.2f° %s, %.2f° %s", abs(lat), ns, abs(lon), ew),
            lat = lat,
            lon = lon,
            zoneId = TimeZone.getDefault().id,
            isDevice = true,
        )
    }

    @SuppressLint("MissingPermission")
    private fun fetchLocation(onResult: (Location) -> Unit) {
        if (!hasLocationPermission()) return
        val lm = getSystemService(LocationManager::class.java) ?: return
        val last = lm.getProviders(true)
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        if (last != null) {
            onResult(last)
            return
        }
        val provider = when {
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> return
        }
        LocationManagerCompat.getCurrentLocation(
            lm, provider, null as android.os.CancellationSignal?, ContextCompat.getMainExecutor(this)
        ) { loc: Location? -> if (loc != null) onResult(loc) }
    }
}
