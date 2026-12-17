package com.bestiastv

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.bestiastv.data.network.NetworkModule

class BestiasTVApplication : Application(), ImageLoaderFactory {

    companion object {
        lateinit var instance: BestiasTVApplication
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(NetworkModule.getOkHttpClient())
            .allowHardware(false)
            .crossfade(true)
            .build()
    }
}

