package com.darmasr.charity.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.darmasr.charity.R

/**
 * Reusable Logo Component - Use across all screens
 *
 * Now supports Firebase remote logo URL with local drawable fallback.
 *
 * Usage:
 *   AppLogo()                                    // Default (local drawable)
 *   AppLogo(logoUrl = logoUrl)                   // Firebase logo with fallback
 *   AppLogo(size = LogoSize.LARGE)               // Splash screen
 *   AppLogo(size = LogoSize.SMALL)               // Drawer/Header
 *   AppLogo(showText = false)                    // Logo only
 *   AppLogo(showVersion = true)                  // With version
 */

enum class LogoSize(val imageSize: Dp, val containerSize: Dp, val cornerRadius: Dp) {
    SMALL(imageSize = 40.dp, containerSize = 48.dp, cornerRadius = 12.dp),
    MEDIUM(imageSize = 80.dp, containerSize = 100.dp, cornerRadius = 20.dp),
    LARGE(imageSize = 100.dp, containerSize = 120.dp, cornerRadius = 24.dp),
    SPLASH(imageSize = 120.dp, containerSize = 140.dp, cornerRadius = 28.dp)
}

@Composable
fun AppLogo(
    modifier: Modifier = Modifier,
    logoUrl: String? = null,
    size: LogoSize = LogoSize.MEDIUM,
    showText: Boolean = true,
    showSubtitle: Boolean = true,
    showVersion: Boolean = false,
    textColor: Color = MaterialTheme.colorScheme.onBackground,
    backgroundColor: Color = Color.White
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Logo Image Container
        Box(
            modifier = Modifier
                .size(size.containerSize)
                .clip(RoundedCornerShape(size.cornerRadius))
                .background(backgroundColor),
            contentAlignment = Alignment.Center
        ) {
            if (!logoUrl.isNullOrBlank()) {
                // Remote logo from Firebase
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(logoUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = stringResource(R.string.app_logo_desc),
                    modifier = Modifier
                        .size(size.imageSize)
                        .padding(4.dp),
                    contentScale = ContentScale.Fit,
                    loading = {
                        // Show local drawable while loading remote
                        Image(
                            painter = painterResource(id = getLocalDrawable(size)),
                            contentDescription = null,
                            modifier = Modifier
                                .size(size.imageSize)
                                .padding(4.dp),
                            contentScale = ContentScale.Fit
                        )
                    },
                    error = {
                        // Fallback to local drawable on error
                        Image(
                            painter = painterResource(id = getLocalDrawable(size)),
                            contentDescription = null,
                            modifier = Modifier
                                .size(size.imageSize)
                                .padding(4.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                )
            } else {
                // Local drawable (default)
                Image(
                    painter = painterResource(id = getLocalDrawable(size)),
                    contentDescription = stringResource(R.string.app_logo_desc),
                    modifier = Modifier
                        .size(size.imageSize)
                        .padding(4.dp),
                    contentScale = ContentScale.Fit
                )
            }
        }

        // App Name Text
        if (showText) {
            Spacer(modifier = Modifier.height(if (size == LogoSize.SMALL) 4.dp else 16.dp))

            Text(
                text = stringResource(R.string.app_name_display),
                fontSize = when (size) {
                    LogoSize.SMALL -> 14.sp
                    LogoSize.MEDIUM -> 24.sp
                    LogoSize.LARGE -> 32.sp
                    LogoSize.SPLASH -> 36.sp
                },
                fontWeight = FontWeight.Bold,
                color = textColor,
                textAlign = TextAlign.Center
            )

            // Subtitle
            if (showSubtitle && size != LogoSize.SMALL) {
                Text(
                    text = stringResource(R.string.app_subtitle),
                    fontSize = when (size) {
                        LogoSize.SMALL -> 10.sp
                        LogoSize.MEDIUM -> 14.sp
                        LogoSize.LARGE, LogoSize.SPLASH -> 16.sp
                    },
                    fontWeight = FontWeight.Medium,
                    color = textColor.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            // Version
            if (showVersion) {
                Text(
                    text = stringResource(R.string.app_version),
                    fontSize = 12.sp,
                    color = textColor.copy(alpha = 0.6f),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

/**
 * Logo for headers (horizontal layout)
 */
@Composable
fun AppLogoHorizontal(
    modifier: Modifier = Modifier,
    logoUrl: String? = null,
    showVersion: Boolean = false,
    textColor: Color = Color.White
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Logo
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            if (!logoUrl.isNullOrBlank()) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(logoUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = stringResource(R.string.app_logo_desc),
                    modifier = Modifier
                        .size(44.dp)
                        .padding(4.dp),
                    contentScale = ContentScale.Fit,
                    loading = {
                        Image(
                            painter = painterResource(id = R.drawable.logo_small),
                            contentDescription = null,
                            modifier = Modifier.size(44.dp).padding(4.dp),
                            contentScale = ContentScale.Fit
                        )
                    },
                    error = {
                        Image(
                            painter = painterResource(id = R.drawable.logo_small),
                            contentDescription = null,
                            modifier = Modifier.size(44.dp).padding(4.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.logo_small),
                    contentDescription = stringResource(R.string.app_logo_desc),
                    modifier = Modifier
                        .size(44.dp)
                        .padding(4.dp),
                    contentScale = ContentScale.Fit
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Text
        Column {
            Text(
                text = stringResource(R.string.app_name_display),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
            Text(
                text = stringResource(R.string.app_subtitle),
                fontSize = 12.sp,
                color = textColor.copy(alpha = 0.8f)
            )
            if (showVersion) {
                Text(
                    text = stringResource(R.string.app_version),
                    fontSize = 10.sp,
                    color = textColor.copy(alpha = 0.6f)
                )
            }
        }
    }
}

/**
 * Tiny logo for toolbar/tabs
 */
@Composable
fun AppLogoIcon(
    modifier: Modifier = Modifier,
    logoUrl: String? = null,
    size: Dp = 32.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        if (!logoUrl.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(logoUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = stringResource(R.string.app_logo_desc),
                modifier = Modifier
                    .size(size - 4.dp)
                    .padding(2.dp),
                contentScale = ContentScale.Fit,
                loading = {
                    Image(
                        painter = painterResource(id = R.drawable.logo_small),
                        contentDescription = null,
                        modifier = Modifier.size(size - 4.dp).padding(2.dp),
                        contentScale = ContentScale.Fit
                    )
                },
                error = {
                    Image(
                        painter = painterResource(id = R.drawable.logo_small),
                        contentDescription = null,
                        modifier = Modifier.size(size - 4.dp).padding(2.dp),
                        contentScale = ContentScale.Fit
                    )
                }
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.logo_small),
                contentDescription = stringResource(R.string.app_logo_desc),
                modifier = Modifier
                    .size(size - 4.dp)
                    .padding(2.dp),
                contentScale = ContentScale.Fit
            )
        }
    }
}

/**
 * Helper to get the local drawable for a given logo size
 */
private fun getLocalDrawable(size: LogoSize): Int {
    return when (size) {
        LogoSize.SMALL -> R.drawable.logo_small
        LogoSize.MEDIUM -> R.drawable.logo_login
        LogoSize.LARGE, LogoSize.SPLASH -> R.drawable.logo_splash
    }
}