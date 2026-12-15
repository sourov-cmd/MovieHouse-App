package dev.sourovstore.moviehouse.ui.common

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Official Material icons everywhere (owner, 2026-12-15). The old hand-drawn
 * Canvas set is gone; these wrappers keep every call site's size and tint
 * exactly as before and only swap the artwork for Google's own.
 */
@Composable
private fun MhIcon(icon: ImageVector, size: Dp, tint: Color, modifier: Modifier) =
    Icon(icon, contentDescription = null, tint = tint, modifier = modifier.size(size))

@Composable fun IconPlay(size: Dp = 20.dp, tint: Color = Color.Black, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.PlayArrow, size, tint, modifier)
@Composable fun IconPlus(size: Dp = 22.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.Add, size, tint, modifier)
@Composable fun IconCheck(size: Dp = 22.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.Check, size, tint, modifier)
@Composable fun IconDownload(size: Dp = 20.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.Download, size, tint, modifier)
@Composable fun IconThumbUp(size: Dp = 22.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.ThumbUp, size, tint, modifier)
@Composable fun IconHeart(size: Dp = 22.dp, tint: Color = Color.White, filled: Boolean = false, modifier: Modifier = Modifier) =
    MhIcon(if (filled) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, size, tint, modifier)
@Composable fun IconShare(size: Dp = 22.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.Share, size, tint, modifier)
@Composable fun IconBack(size: Dp = 24.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.AutoMirrored.Filled.ArrowBack, size, tint, modifier)
@Composable fun IconSearch(size: Dp = 20.dp, tint: Color = Color(0xFF8C8C8C), modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.Search, size, tint, modifier)
@Composable fun IconClose(size: Dp = 18.dp, tint: Color = Color(0xFF8C8C8C), modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.Close, size, tint, modifier)
@Composable fun IconHome(size: Dp = 24.dp, tint: Color = Color.White, filled: Boolean = false, modifier: Modifier = Modifier) =
    MhIcon(if (filled) Icons.Filled.Home else Icons.Outlined.Home, size, tint, modifier)
@Composable fun IconDownloads(size: Dp = 24.dp, tint: Color = Color.White, filled: Boolean = false, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.Download, size, tint, modifier)
@Composable fun IconProfile(size: Dp = 24.dp, tint: Color = Color.White, filled: Boolean = false, modifier: Modifier = Modifier) =
    MhIcon(if (filled) Icons.Filled.Person else Icons.Outlined.Person, size, tint, modifier)
@Composable fun IconBell(size: Dp = 22.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.Notifications, size, tint, modifier)
@Composable fun IconGear(size: Dp = 22.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.Settings, size, tint, modifier)
@Composable fun IconLock(size: Dp = 22.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.Lock, size, tint, modifier)
@Composable fun IconChevron(size: Dp = 18.dp, tint: Color = Color(0xFF8C8C8C), modifier: Modifier = Modifier) =
    MhIcon(Icons.AutoMirrored.Filled.KeyboardArrowRight, size, tint, modifier)
@Composable fun IconStar(size: Dp = 12.dp, tint: Color = Color(0xFFF5C518), modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.Star, size, tint, modifier)
@Composable fun IconPause(size: Dp = 26.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.Pause, size, tint, modifier)
@Composable fun IconSkip(size: Dp = 30.dp, tint: Color = Color.White, back: Boolean = true, modifier: Modifier = Modifier) =
    MhIcon(if (back) Icons.Filled.Replay10 else Icons.Filled.Forward10, size, tint, modifier)
@Composable fun IconExpand(size: Dp = 18.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.Fullscreen, size, tint, modifier)
@Composable fun IconHistory(size: Dp = 20.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.History, size, tint, modifier)
@Composable fun IconMute(size: Dp = 20.dp, tint: Color = Color.White, muted: Boolean = false, modifier: Modifier = Modifier) =
    MhIcon(if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, size, tint, modifier)
@Composable fun IconSubtitle(size: Dp = 20.dp, tint: Color = Color.White, on: Boolean = false, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.Subtitles, size, tint, modifier)
@Composable fun IconQuality(size: Dp = 20.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.HighQuality, size, tint, modifier)
@Composable fun IconFit(size: Dp = 20.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.AspectRatio, size, tint, modifier)
@Composable fun IconEpisodes(size: Dp = 20.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.AutoMirrored.Filled.List, size, tint, modifier)
@Composable fun IconBrightness(size: Dp = 18.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.Brightness6, size, tint, modifier)
@Composable fun IconStep(size: Dp = 22.dp, tint: Color = Color.White, forward: Boolean = true, modifier: Modifier = Modifier) =
    MhIcon(if (forward) Icons.Filled.SkipNext else Icons.Filled.SkipPrevious, size, tint, modifier)
@Composable fun IconEye(size: Dp = 20.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.Visibility, size, tint, modifier)
@Composable fun IconEyeOff(size: Dp = 20.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.VisibilityOff, size, tint, modifier)
@Composable fun IconDot(size: Dp = 16.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.Outlined.Circle, size, tint, modifier)
@Composable fun IconClips(size: Dp = 24.dp, tint: Color = Color.White, filled: Boolean = false, modifier: Modifier = Modifier) =
    MhIcon(if (filled) Icons.Filled.SmartDisplay else Icons.Outlined.SmartDisplay, size, tint, modifier)
@Composable fun IconMusic(size: Dp = 24.dp, tint: Color = Color.White, filled: Boolean = false, modifier: Modifier = Modifier) =
    MhIcon(if (filled) Icons.Filled.MusicNote else Icons.Outlined.MusicNote, size, tint, modifier)
@Composable fun IconPipOut(size: Dp = 20.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.PictureInPictureAlt, size, tint, modifier)
@Composable fun IconShareNodes(size: Dp = 22.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.Share, size, tint, modifier)
@Composable fun IconZoomArrows(size: Dp = 22.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.ZoomIn, size, tint, modifier)
@Composable fun IconShrinkArrows(size: Dp = 22.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    MhIcon(Icons.Filled.FullscreenExit, size, tint, modifier)
@Composable fun IconSkipDouble(size: Dp = 24.dp, tint: Color = Color.White, back: Boolean = true, modifier: Modifier = Modifier) =
    MhIcon(if (back) Icons.Filled.FastRewind else Icons.Filled.FastForward, size, tint, modifier)
