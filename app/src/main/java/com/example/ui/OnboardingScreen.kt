package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nexo.tts.core.data.ModelInstallState
import com.nexo.tts.core.model.AppLanguage
import com.nexo.tts.core.model.ModelInstallStatus
import com.nexo.tts.core.ui.R
import com.nexo.tts.core.ui.components.NexoBrandWaveformMark
import com.nexo.tts.core.ui.components.NexoWordmark
import kotlin.math.roundToInt

private const val STARTER_MODEL_VI = "piper-vi-vais1000-medium"
private const val STARTER_MODEL_EN = "piper-en-lessac-medium"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
  selectedLanguage: AppLanguage,
  models: List<ModelInstallState>,
  onSelectLanguage: (AppLanguage) -> Unit,
  onDownloadModel: (String) -> Unit,
  onBrowseAllModels: () -> Unit,
  onComplete: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val config = LocalConfiguration.current
  val isVietnamese = remember(selectedLanguage, config) {
    when (selectedLanguage) {
      AppLanguage.VI -> true
      AppLanguage.EN -> false
      AppLanguage.SYSTEM -> config.locales[0]?.language.equals("vi", ignoreCase = true)
    }
  }

  val recommendedModelId = if (isVietnamese) STARTER_MODEL_VI else STARTER_MODEL_EN
  val recommendedState = remember(models, recommendedModelId) {
    models.firstOrNull { it.spec.id == recommendedModelId }
  }
  val isDownloading = recommendedState?.status == ModelInstallStatus.DOWNLOADING ||
    recommendedState?.status == ModelInstallStatus.VERIFYING
  val isInstalled = recommendedState?.status == ModelInstallStatus.INSTALLED ||
    models.any { it.status == ModelInstallStatus.INSTALLED }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    containerColor = MaterialTheme.colorScheme.background,
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = 560.dp)
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
      ) {
        Spacer(Modifier.height(8.dp))

        // Brand header
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          NexoBrandWaveformMark(size = 36.dp)
          NexoWordmark()
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = stringResource(R.string.onboarding_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = stringResource(R.string.onboarding_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        // Step 1: Language selection
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = stringResource(R.string.onboarding_step_language),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(
                selected = selectedLanguage == AppLanguage.VI,
                onClick = { onSelectLanguage(AppLanguage.VI) },
                label = { Text(stringResource(R.string.settings_lang_vi)) },
                modifier = Modifier.testTag("onboarding_lang_vi"),
              )
              FilterChip(
                selected = selectedLanguage == AppLanguage.EN,
                onClick = { onSelectLanguage(AppLanguage.EN) },
                label = { Text(stringResource(R.string.settings_lang_en)) },
                modifier = Modifier.testTag("onboarding_lang_en"),
              )
              FilterChip(
                selected = selectedLanguage == AppLanguage.SYSTEM,
                onClick = { onSelectLanguage(AppLanguage.SYSTEM) },
                label = { Text(stringResource(R.string.settings_lang_system)) },
                modifier = Modifier.testTag("onboarding_lang_system"),
              )
            }
          }
        }

        // Step 2: Recommended starter offline voice
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = stringResource(R.string.onboarding_step_voice),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )

            Surface(
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(
                1.dp,
                if (isInstalled) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant,
              ),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Icon(
                  imageVector = if (isInstalled) Icons.Filled.CheckCircle else Icons.Filled.RecordVoiceOver,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(28.dp),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = stringResource(
                      if (isVietnamese) R.string.onboarding_recommended_vi_title else R.string.onboarding_recommended_en_title,
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text = stringResource(
                      if (isVietnamese) R.string.onboarding_recommended_vi_desc else R.string.onboarding_recommended_en_desc,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }

            if (isDownloading && recommendedState != null) {
              val pct = (recommendedState.progress * 100f).roundToInt().coerceIn(0, 100)
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  text = stringResource(R.string.onboarding_downloading, pct),
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.primary,
                )
                if (recommendedState.totalBytes > 0L) {
                  LinearProgressIndicator(
                    progress = { recommendedState.progress },
                    modifier = Modifier.fillMaxWidth(),
                  )
                } else {
                  LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
              }
            } else {
              Button(
                onClick = { onDownloadModel(recommendedModelId) },
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = 50.dp)
                  .testTag("onboarding_download_button"),
              ) {
                Icon(Icons.Filled.Download, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.onboarding_download_cta))
              }
            }

            OutlinedButton(
              onClick = onBrowseAllModels,
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("onboarding_browse_models_button"),
            ) {
              Text(stringResource(R.string.onboarding_open_all_models))
            }
          }
        }

        Spacer(Modifier.weight(1f, fill = true))

        // Bottom actions
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          if (isInstalled) {
            Button(
              onClick = onComplete,
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("onboarding_ready_button"),
            ) {
              Text(stringResource(R.string.onboarding_ready_cta))
            }
          } else {
            TextButton(
              onClick = onComplete,
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("onboarding_skip_button"),
            ) {
              Text(stringResource(R.string.onboarding_skip_later))
            }
          }
        }
      }
    }
  }
}
