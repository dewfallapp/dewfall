package io.github.dewfallapp.core.data.media

import javax.inject.Qualifier

/**
 * Marks the OkHttp Call.Factory of the image client that `:app` provides, the same client that
 * loads the rows' images: only HTTPS to YouTube's three image hosts, no redirects, no cookies, and
 * British English. The download job saves a download's thumbnail through it. See ADR 0011.
 */
@Qualifier @Retention(AnnotationRetention.BINARY) annotation class ImageCalls
