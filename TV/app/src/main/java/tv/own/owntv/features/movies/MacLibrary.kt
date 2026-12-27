package tv.own.owntv.features.movies

import tv.own.owntv.core.database.entity.SourceEntity

/**
 * TV build: the Mac media library is the M3U playlist the home Mac serves (mac-tv-media, ".../tv.m3u").
 * It gets its own "Mac" section in the nav and is kept out of Movies.
 */
internal fun SourceEntity.isMacLibrary(): Boolean = url.trim().trimEnd('/').endsWith("/tv.m3u")
