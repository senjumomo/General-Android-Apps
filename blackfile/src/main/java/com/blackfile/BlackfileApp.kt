package com.blackfile

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import com.blackfile.data.Library
import com.blackfile.data.NetSource
import com.blackfile.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class BlackfileApp : Application(), SingletonImageLoader.Factory {
    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .addInterceptor { chain -> chain.proceed(chain.request().newBuilder().header("User-Agent", "Blackfile/1.5.1 (Android)").build()) }
            .build()
    }

    val library by lazy {
        Library(
            Store(File(filesDir, "library").apply { mkdirs() }),
            NetSource(http),
            getSharedPreferences("blackfile", Context.MODE_PRIVATE),
            CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            readBriefs = { assets.open("briefs.txt").bufferedReader().use { it.readText() } },
        ).also { it.start() }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { http }))
                add(SvgDecoder.Factory())
                add(if (android.os.Build.VERSION.SDK_INT >= 28) AnimatedImageDecoder.Factory() else GifDecoder.Factory())
            }
            .crossfade(220)
            .build()
}
