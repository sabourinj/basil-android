@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.basil.grocyscanner.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter

/**
 * A photo opened from its thumbnail: [key] ties the two together for the animation. The
 * thumbnail's picture ([model]) shows at once; [fullModel], sharper, draws over it when in.
 */
data class ViewedPhoto(val key: String, val model: Any?, val fullModel: Any?, val description: String?)

// Grocy sends pictures fitted to the width asked for: the large view asks for more than a thumbnail's
private val BEST_FIT_WIDTH = Regex("""([?&]best_fit_width=)\d+""")

/** [url] with Grocy's best-fit width raised to a screen's, when it asks for one. */
fun largerPicture(url: String): String = pictureAt(url, 1080)

/** [url] with Grocy's best-fit width set to [px], when it asks for one. */
fun pictureAt(url: String, px: Int): String = BEST_FIT_WIDTH.replace(url) { it.groupValues[1] + px }

@Stable
class PhotoViewerState internal constructor(internal val scope: SharedTransitionScope) {
    var open by mutableStateOf<ViewedPhoto?>(null)
        internal set
    // The last photo opened, still drawn while it shrinks back
    internal var last by mutableStateOf<ViewedPhoto?>(null)

    fun show(photo: ViewedPhoto) {
        last = photo
        open = photo
    }

    fun close() {
        open = null
    }
}

private val LocalPhotoViewer = staticCompositionLocalOf<PhotoViewerState?> { null }

/**
 * Where thumbnails ([ZoomablePhoto]) can open: the photo grows out of its thumbnail into a
 * large view over [content], with pinch and double-tap to zoom. A tap, Back or the
 * scrim puts it back where it came from.
 */
@Composable
fun PhotoViewerHost(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    SharedTransitionLayout(modifier = modifier) {
        val state = remember(this) { PhotoViewerState(this) }
        CompositionLocalProvider(LocalPhotoViewer provides state) {
            Box(modifier = Modifier.fillMaxSize()) {
                content()
                BackHandler(enabled = state.open != null) { state.close() }
                AnimatedVisibility(
                    visible = state.open != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val photo = state.last ?: return@AnimatedVisibility
                    var scale by remember(photo.key) { mutableFloatStateOf(1f) }
                    var offset by remember(photo.key) { mutableStateOf(Offset.Zero) }
                    val zoom = rememberTransformableState { change, pan, _ ->
                        scale = (scale * change).coerceIn(1f, 5f)
                        offset = if (scale == 1f) Offset.Zero else offset + pan * scale
                    }
                    val shownScale by animateFloatAsState(scale, label = "photoZoom")
                    // The thumbnail's picture, already loaded, gives the shape at once
                    val painter = rememberAsyncImagePainter(photo.model)
                    // The picture's own shape once it's loaded; square until then
                    val ratio = (painter.state as? AsyncImagePainter.State.Success)
                        ?.painter?.intrinsicSize
                        ?.takeIf { it.width > 0f && it.height > 0f }
                        ?.let { it.width / it.height }
                        ?: 1f
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.85f))
                            .clickable(interactionSource = null, indication = null) { state.close() }
                            .testTag("photo_viewer"),
                        contentAlignment = Alignment.Center,
                    ) {
                        with(state.scope) {
                            Box(
                                modifier = Modifier
                                    .padding(16.dp)
                                    .sharedElement(rememberSharedContentState(photo.key), this@AnimatedVisibility)
                                    .fillMaxWidth()
                                    .aspectRatio(ratio)
                                    .clip(RoundedCornerShape(20.dp))
                                    .transformable(zoom)
                                    .pointerInput(photo.key) {
                                        detectTapGestures(
                                            onTap = { state.close() },
                                            onDoubleTap = {
                                                if (scale > 1f) {
                                                    scale = 1f
                                                    offset = Offset.Zero
                                                } else {
                                                    scale = 2.5f
                                                }
                                            },
                                        )
                                    }
                                    .graphicsLayer {
                                        scaleX = shownScale
                                        scaleY = shownScale
                                        translationX = offset.x
                                        translationY = offset.y
                                    },
                            ) {
                                AsyncImage(
                                    model = photo.model,
                                    contentDescription = photo.description,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (photo.fullModel != null && photo.fullModel != photo.model) {
                                    AsyncImage(
                                        model = photo.fullModel,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * A photo thumbnail that opens large in the nearest [PhotoViewerHost] when tapped; without
 * one it's just the picture. [modifier] sizes and clips it, as for any image.
 */
@Composable
fun ZoomablePhoto(
    key: String,
    model: Any?,
    description: String?,
    modifier: Modifier = Modifier,
    // A sharper picture for the large view; the thumbnail's until it loads
    fullModel: Any? = model,
    image: @Composable (Modifier) -> Unit,
) {
    val viewer = LocalPhotoViewer.current
    if (viewer == null) {
        image(modifier)
        return
    }
    // The thumbnail's spot keeps its size while the photo is open, so the list doesn't shift
    Box(modifier = modifier) {
        AnimatedVisibility(
            visible = viewer.open?.key != key,
            enter = EnterTransition.None,
            exit = ExitTransition.None,
        ) {
            with(viewer.scope) {
                image(
                    Modifier
                        .sharedElement(rememberSharedContentState(key), this@AnimatedVisibility)
                        .then(modifier)
                        .clickable { viewer.show(ViewedPhoto(key, model, fullModel, description)) },
                )
            }
        }
    }
}
