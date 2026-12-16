package com.vestra.app.ui.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vestra.core.designsystem.VestraCard
import com.vestra.core.designsystem.VestraColors
import com.vestra.core.designsystem.VestraPrimaryButton
import kotlinx.coroutines.launch

private data class OnboardingPage(
    val eyebrow: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val highlights: List<String>
)

private val onboardingPages = listOf(
    OnboardingPage(
        eyebrow = "VESTRA",
        title = "Your personal wardrobe, digitally recreated.",
        subtitle = "Design, organize, and try on outfits using your own local digital body and clothing assets.",
        icon = Icons.Outlined.AccessibilityNew,
        highlights = listOf(
            "Create your digital body with custom measurements & landmarks",
            "100% offline dressing once assets are imported",
            "No online account required — start as a local guest"
        )
    ),
    OnboardingPage(
        eyebrow = "DIGITIZE",
        title = "Add your existing clothing.",
        subtitle = "Import garment PNGs or photos into 13 organized wardrobe categories with a tactile virtual hanger.",
        icon = Icons.Outlined.Checkroom,
        highlights = listOf(
            "Organize tops, trousers, outerwear, dresses, shoes & accessories",
            "Optional guided prompts for external ChatGPT asset prep",
            "Stored privately inside your device"
        )
    ),
    OnboardingPage(
        eyebrow = "DRESS LOCALLY",
        title = "Build outfits and preview combinations.",
        subtitle = "VESTRA's local 2D dressing engine aligns garment anchors to your body landmarks with zero cloud AI calls.",
        icon = Icons.Outlined.AutoAwesomeMosaic,
        highlights = listOf(
            "Automatic anchor fitting, scaling, and layer ordering",
            "2D mesh warping & tuck-in / jacket occlusion",
            "Fine-tune placement manually with Undo & Redo"
        )
    ),
    OnboardingPage(
        eyebrow = "CURATE",
        title = "Save your favorite styles.",
        subtitle = "Reopen saved looks anytime with exact layer transforms preserved, or export crisp outfit previews offline.",
        icon = Icons.Outlined.CollectionsBookmark,
        highlights = listOf(
            "Instant restoration without re-composing",
            "Duplicate, rename, favorite, and export looks",
            "Your photos and body data never leave your phone automatically"
        )
    )
)

@Composable
fun OnboardingScreen(
    onFinishAsGuest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pagerState = rememberPagerState(pageCount = { onboardingPages.size })
    val scope = rememberCoroutineScope()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(VestraColors.WarmOffWhite)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "YOUR WARDROBE. YOUR WORLD.",
                style = MaterialTheme.typography.labelSmall,
                color = VestraColors.RefinedBronze
            )
            TextButton(onClick = onFinishAsGuest) {
                Text(
                    text = "SKIP",
                    style = MaterialTheme.typography.labelLarge,
                    color = VestraColors.CharcoalMuted
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { pageIndex ->
            val page = onboardingPages[pageIndex]
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = VestraColors.CleanWhite,
                    border = BorderStroke(1.dp, VestraColors.MutedBeige),
                    modifier = Modifier.size(92.dp)
                ) {
                    Icon(
                        imageVector = page.icon,
                        contentDescription = null,
                        tint = VestraColors.RefinedBronze,
                        modifier = Modifier.padding(24.dp)
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = page.eyebrow,
                    style = MaterialTheme.typography.labelSmall,
                    color = VestraColors.RefinedBronze
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = page.title,
                    style = MaterialTheme.typography.displaySmall,
                    color = VestraColors.DeepCharcoal,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = page.subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = VestraColors.CharcoalMuted,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(24.dp))

                VestraCard(modifier = Modifier.fillMaxWidth()) {
                    page.highlights.forEachIndexed { idx, line ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 7.dp)
                                    .size(6.dp)
                                    .background(VestraColors.RefinedBronze, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodyMedium,
                                color = VestraColors.DeepCharcoal
                            )
                        }
                        if (idx != page.highlights.lastIndex) {
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            repeat(onboardingPages.size) { index ->
                val selected = pagerState.currentPage == index
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .height(6.dp)
                        .width(if (selected) 22.dp else 6.dp)
                        .background(
                            color = if (selected) VestraColors.DeepCharcoal else VestraColors.WarmStone,
                            shape = CircleShape
                        )
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = VestraColors.CharcoalMuted,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Local guest mode enabled · Private on-device storage",
                style = MaterialTheme.typography.bodyMedium,
                color = VestraColors.CharcoalMuted
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        val isLastPage = pagerState.currentPage == onboardingPages.lastIndex
        VestraPrimaryButton(
            text = if (isLastPage) "Continue as Local Guest" else "Next",
            onClick = {
                if (isLastPage) {
                    onFinishAsGuest()
                } else {
                    scope.launch {
                        pagerState.animateScrollToPage(pagerState.currentPage + 1)
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}
