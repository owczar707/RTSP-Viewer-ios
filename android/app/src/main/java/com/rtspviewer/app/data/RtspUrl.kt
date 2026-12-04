package com.rtspviewer.app.data

import android.net.Uri

object RtspUrl {
    fun isValid(url: String): Boolean {
        val uri = parse(url) ?: return false
        val scheme = uri.scheme?.lowercase()
        return (scheme == "rtsp" || scheme == "rtsps") && !uri.host.isNullOrEmpty()
    }

    /**
     * Puts separately entered credentials into the URL's user-info, percent-encoded, which is
     * where ExoPlayer's RTSP client reads them from (Basic and Digest auth). Credentials already
     * in the URL are kept when no username was entered.
     */
    fun withCredentials(url: String, username: String, password: String): Uri {
        val uri = parse(url) ?: Uri.EMPTY
        if (username.isEmpty()) return uri
        val hostPart = uri.encodedAuthority.orEmpty().substringAfterLast('@')
        val authority = Uri.encode(username) + ":" + Uri.encode(password) + "@" + hostPart
        return uri.buildUpon().encodedAuthority(authority).build()
    }

    /** The URL without its password, safe to show on screen. */
    fun redacted(url: String): String {
        val uri = parse(url) ?: return url
        val authority = uri.encodedAuthority ?: return url
        if (!authority.contains('@')) return url.trim()
        val user = authority.substringBeforeLast('@').substringBefore(':')
        return uri.buildUpon().encodedAuthority(user + "@" + authority.substringAfterLast('@')).build().toString()
    }

    fun host(url: String): String = parse(url)?.host ?: "Kamera"

    private fun parse(url: String): Uri? = runCatching { Uri.parse(url.trim()) }.getOrNull()
}
