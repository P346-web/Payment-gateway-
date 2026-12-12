package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient

class OkwinApplication : Application(), ImageLoaderFactory {
  override fun newImageLoader(): ImageLoader {
    val imgDispatcher =
      Dispatcher().apply {
        maxRequests = 32
        maxRequestsPerHost = 12
      }
    val imgHttpClient =
      OkHttpClient.Builder()
        .dispatcher(imgDispatcher)
        .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
          val req =
            chain
              .request()
              .newBuilder()
              .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36",
              )
              .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
              .build()
          chain.proceed(req)
        }
        .build()

    return ImageLoader.Builder(this)
      .okHttpClient(imgHttpClient)
      .memoryCache {
        MemoryCache.Builder(this)
          .maxSizePercent(0.25)
          .build()
      }
      .diskCache {
        DiskCache.Builder()
          .directory(File(cacheDir, "okwin_image_cache_v2"))
          .maxSizeBytes(64L * 1024L * 1024L)
          .build()
      }
      .memoryCachePolicy(CachePolicy.ENABLED)
      .diskCachePolicy(CachePolicy.ENABLED)
      .respectCacheHeaders(false)
      .allowHardware(false)
      .crossfade(120)
      .build()
  }
}
