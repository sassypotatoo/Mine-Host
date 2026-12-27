package com.example.ui.components

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

/**
 * WebView used by Anvil's map viewer and pre-generation map sheet.
 *
 * Mirrors the recovered MapViewerFragment / Y1/t4 WebView setup: JavaScript, DOM storage, wide
 * viewport, overview mode, optional zoom controls, main-frame error reporting, and the Y1/J2
 * touch listener that keeps a parent bottom sheet from stealing drags. The WebView is stopped
 * and destroyed when the composable leaves composition.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AnvilMapWebView(
    url: String?,
    modifier: Modifier = Modifier,
    zoomControls: Boolean = false,
    reloadKey: Int = 0,
    onPageFinished: () -> Unit = {},
    onMainFrameError: () -> Unit = {},
) {
    val context = LocalContext.current
    val currentOnPageFinished by rememberUpdatedState(onPageFinished)
    val currentOnMainFrameError by rememberUpdatedState(onMainFrameError)

    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.displayZoomControls = false
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN,
                    MotionEvent.ACTION_MOVE -> view.parent?.requestDisallowInterceptTouchEvent(true)
                    MotionEvent.ACTION_UP,
                    MotionEvent.ACTION_CANCEL -> view.parent?.requestDisallowInterceptTouchEvent(false)
                }
                false
            }
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, pageUrl: String?) {
                    super.onPageFinished(view, pageUrl)
                    currentOnPageFinished()
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    super.onReceivedError(view, request, error)
                    if (request?.isForMainFrame == true) {
                        currentOnMainFrameError()
                    }
                }
            }
        }
    }

    LaunchedEffect(webView, zoomControls) {
        webView.settings.builtInZoomControls = zoomControls
    }

    LaunchedEffect(webView, url, reloadKey) {
        if (!url.isNullOrBlank()) {
            runCatching { webView.loadUrl(url) }
        }
    }

    AndroidView(
        factory = { webView },
        modifier = modifier.fillMaxSize(),
    )

    DisposableEffect(webView) {
        onDispose {
            runCatching {
                webView.stopLoading()
                (webView.parent as? ViewGroup)?.removeView(webView)
                webView.destroy()
            }
        }
    }
}
