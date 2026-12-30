package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.EditCategory
import com.example.ui.components.copyTextWithToast
import com.example.ui.theme.JetBrainsMonoFontFamily

private data class GuideRecipe(
    val id: String,
    val title: String,
    val goalHi: String,
    val bestTools: String,
    val stepsHi: List<String>,
    val samplePromptHi: String,
    val readyPromptEn: String,
    val categories: Set<EditCategory>,
    val icon: ImageVector
)

private val VideoEditRecipes = listOf(
    GuideRecipe(
        id = "swap_man_cow",
        title = "Aadmi → Gay (Object/Person Swap)",
        goalHi = "Video ke andar khade aadmi ko hata kar usi jagah ek real gay rakhna.",
        bestTools = "Runway Inpainting • Kling Video Edit",
        stepsHi = listOf(
            "Tool mein apna original video upload karke 'Inpainting' ya 'Video Edit' kholo.",
            "Brush se aadmi ko har frame mein mask karo (shadow ko thoda overlap rakho).",
            "Neeche wala English prompt paste karo taaki lighting aur camera angle same rahe."
        ),
        samplePromptHi = "Is video mein jo aadmi hai usko hata kar wahan ek shant safed gay rakh do, natural shadow aur same camera angle rakhna.",
        readyPromptEn = "Replace the masked standing man seamlessly with a calm white Indian cow standing in the exact same position, matching natural daylight direction, soft ground shadows, consistent perspective, and realistic subtle breathing movement. Keep the rest of the background and camera motion unchanged, photorealistic 4K.",
        categories = setOf(EditCategory.OBJECT_SWAP, EditCategory.QUALITY_4K),
        icon = Icons.Filled.SwapHoriz
    ),
    GuideRecipe(
        id = "bg_change",
        title = "Background Badlo (Natural / Cinematic)",
        goalHi = "Purana boring background hata kar hara-bhara ya luxury background lagana.",
        bestTools = "CapCut Auto Cutout • Runway Gen-4 • Luma",
        stepsHi = listOf(
            "CapCut ya Runway mein subject ko auto-remove-background / mask karo.",
            "Generated background prompt use karke naya clean motion background banao.",
            "Foreground subject par warm edge light aur halka color match zaroor lagao."
        ),
        samplePromptHi = "Background badal kar hara-bhara mountain meadow aur golden sunset sky kar do, foreground bilkul real aur 4K high quality lagna chahiye.",
        readyPromptEn = "Keep the main foreground subject crisp and completely unchanged, replacing only the background with a lush green mountain meadow under a warm golden-hour sunset sky, subtle wind moving through distant trees, shallow depth of field matching the original lens, natural rim lighting on subject edges, cinematic 4K.",
        categories = setOf(EditCategory.BG_CHANGE, EditCategory.LIGHTING_COLOR),
        icon = Icons.Filled.Landscape
    ),
    GuideRecipe(
        id = "upscale_4k",
        title = "High Quality / 4K Enhance",
        goalHi = "Dhundle ya low-light mobile video ko sharp, clean 4K 60fps banana.",
        bestTools = "Topaz Video AI • CapCut 4K • Wink",
        stepsHi = listOf(
            "Pehle 'Denoise' aur 'Video Stabilization' on karo.",
            "Upscale setting 4K (3840×2160) aur frame interpolation 60fps set karo.",
            "Export bitrate High (30-50 Mbps, H.265/MP4) rakho."
        ),
        samplePromptHi = "Video ko ultra sharp 4K high quality, clean denoise, smooth 60fps aur balanced cinematic color grade mein upgrade karo.",
        readyPromptEn = "Enhance and upscale the original video to crisp ultra-detailed 4K resolution, remove digital grain and compression artifacts, recover natural skin and fabric textures, stabilize handheld camera shake, smooth motion to 60fps, and apply balanced natural cinematic color grading.",
        categories = setOf(EditCategory.QUALITY_4K, EditCategory.SLOW_MOTION),
        icon = Icons.Filled.Hd
    )
)

@Composable
fun ToolsGuideScreen(
    onTryInStudio: (promptHi: String, categories: Set<EditCategory>) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "guide_header") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.guide_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.guide_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(VideoEditRecipes, key = { it.id }) { recipe ->
                val accent = when (recipe.id) {
                    "swap_man_cow" -> MaterialTheme.colorScheme.primary
                    "bg_change" -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.secondary
                }
                GuideRecipeCard(
                    recipe = recipe,
                    accent = accent,
                    onCopyPrompt = {
                        copyTextWithToast(context, recipe.title, recipe.readyPromptEn)
                    },
                    onTryStudio = {
                        onTryInStudio(recipe.samplePromptHi, recipe.categories)
                    }
                )
            }
        }
    }
}

@Composable
private fun GuideRecipeCard(
    recipe: GuideRecipe,
    accent: Color,
    onCopyPrompt: () -> Unit,
    onTryStudio: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = accent.copy(alpha = 0.16f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = recipe.icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = recipe.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = recipe.bestTools,
                        style = MaterialTheme.typography.labelMedium,
                        color = accent
                    )
                }
            }

            Text(
                text = recipe.goalHi,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                recipe.stepsHi.forEachIndexed { idx, step ->
                    Text(
                        text = "${idx + 1}. $step",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            ) {
                Text(
                    text = recipe.readyPromptEn,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMonoFontFamily
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onCopyPrompt,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("guide_copy_${recipe.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = stringResource(R.string.cd_copy),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Copy", color = MaterialTheme.colorScheme.onSurface)
                }
                Button(
                    onClick = onTryStudio,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = MaterialTheme.colorScheme.background
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("guide_try_${recipe.id}")
                ) {
                    Text("Studio", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
