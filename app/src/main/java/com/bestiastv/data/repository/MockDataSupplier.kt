package com.bestiastv.data.repository

import com.bestiastv.model.Category
import com.bestiastv.model.Episode
import com.bestiastv.model.EpgProgram
import com.bestiastv.model.LiveChannel
import com.bestiastv.model.Series
import com.bestiastv.model.SportsEvent
import com.bestiastv.model.VodMovie

object MockDataSupplier {

    val liveCategories: List<Category> = emptyList()

    val vodCategories: List<Category> = emptyList()

    val seriesCategories: List<Category> = emptyList()

    val liveChannels: List<LiveChannel> = emptyList()

    val vodMovies: List<VodMovie> = emptyList()

    val seriesList: List<Series> = emptyList()

    val seriesEpisodesMap: Map<String, List<Episode>> = emptyMap()

    val sportsEvents: List<SportsEvent> = emptyList()

    fun getEpgForChannel(channelId: String): List<EpgProgram> = emptyList()
}

