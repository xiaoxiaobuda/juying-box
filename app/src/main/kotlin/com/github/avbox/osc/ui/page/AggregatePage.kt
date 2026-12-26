package com.github.avbox.osc.ui.page

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.avbox.shared.ui.resources.*
import org.jetbrains.compose.resources.stringResource

private val FilmAccent = Color(0xFF7C5CFF)
private val LiveAccent = Color(0xFF2F80ED)
private val IptvAccent = Color(0xFF00A3A3)
private val HongguoAccent = Color(0xFFFF4D4F)
private val FanqieAccent = Color(0xFFF06A2B)
private val XimalayaAccent = Color(0xFFF59E0B)

/**
 * 聚合首页: one-tap entries over the AVBox phone shell.
 *
 * Every entry uses the same list-row look as 短剧与阅读 (tinted circular icon,
 * title, subtitle, chevron) so the two sections read as one tidy menu.
 * 影视 / IPTV 直播 stay inside AVBox's own screens; 多平台直播, 红果短剧,
 * 番茄小说 and 听书 open [com.github.avbox.osc.ui.AggWebActivity], which hosts
 * the embedded loopback Go core.
 */
@Composable
fun AggregatePage(
    contentPadding: PaddingValues,
    onOpenFilm: () -> Unit,
    onOpenLive: () -> Unit,
    onOpenIptv: () -> Unit,
    onOpenEmbedded: (mode: String, title: String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(modifier = Modifier.padding(bottom = 6.dp)) {
                Text(
                    text = stringResource(Res.string.agg_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(Res.string.agg_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item { SectionLabel(stringResource(Res.string.agg_section_video)) }
        item {
            EntryCard(
                icon = Icons.Rounded.Movie,
                accent = FilmAccent,
                title = stringResource(Res.string.agg_film_title),
                desc = stringResource(Res.string.agg_film_desc),
                onClick = onOpenFilm,
            )
        }
        item {
            EntryCard(
                icon = Icons.Rounded.LiveTv,
                accent = LiveAccent,
                title = stringResource(Res.string.agg_live_title),
                desc = stringResource(Res.string.agg_live_desc),
                onClick = onOpenLive,
            )
        }
        item {
            EntryCard(
                icon = Icons.Rounded.Tv,
                accent = IptvAccent,
                title = stringResource(Res.string.agg_iptv_title),
                desc = stringResource(Res.string.agg_iptv_desc),
                onClick = onOpenIptv,
            )
        }

        item {
            SectionLabel(stringResource(Res.string.agg_section_read), topPadding = 10.dp)
        }
        item {
            EntryCard(
                icon = Icons.Rounded.SmartDisplay,
                accent = HongguoAccent,
                title = stringResource(Res.string.agg_hongguo_title),
                desc = stringResource(Res.string.agg_hongguo_desc),
                onClick = { onOpenEmbedded("hongguo", "红果短剧") },
            )
        }
        item {
            EntryCard(
                icon = Icons.Rounded.MenuBook,
                accent = FanqieAccent,
                title = stringResource(Res.string.agg_fanqie_title),
                desc = stringResource(Res.string.agg_fanqie_desc),
                onClick = { onOpenEmbedded("fanqie", "番茄小说") },
            )
        }
        item {
            EntryCard(
                icon = Icons.Rounded.Headphones,
                accent = XimalayaAccent,
                title = stringResource(Res.string.agg_ximalaya_title),
                desc = stringResource(Res.string.agg_ximalaya_desc),
                onClick = { onOpenEmbedded("ximalaya", "听书") },
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String, topPadding: Dp = 2.dp) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = topPadding),
    )
}

/**
 * One uniform entry look on 聚合首页: a rounded card with a tinted circular
 * icon, the title above its subtitle and a chevron on the trailing edge.
 */
@Composable
private fun EntryCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    desc: String,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(accent.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = stringResource(Res.string.agg_open),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
