package com.nexo.tts.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexo.tts.core.model.AppVersionInfo
import com.nexo.tts.core.ui.R
import com.nexo.tts.core.ui.components.AcousticWaveCanvas
import com.nexo.tts.core.ui.components.NexoBrandWaveformMark
import com.nexo.tts.core.ui.components.NexoWordmark
import com.nexo.tts.core.ui.theme.LocalNexoColors
import com.nexo.tts.core.ui.theme.NexoMonoTextStyle

@Composable
fun AboutScreen(
  appVersion: AppVersionInfo,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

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
          .widthIn(max = 580.dp)
          .fillMaxSize()
          .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("about_back_button"),
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
          }
          Text(
            text = stringResource(R.string.title_about),
            style = MaterialTheme.typography.titleMedium,
          )
        }

        Spacer(Modifier.weight(1f))

        Box(
          modifier = Modifier
            .size(132.dp)
            .background(
              brush = Brush.radialGradient(
                colors = listOf(
                  MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                  Color.Transparent,
                ),
              ),
              shape = CircleShape,
            ),
          contentAlignment = Alignment.Center,
        ) {
          NexoBrandWaveformMark(size = 76.dp)
        }

        Spacer(Modifier.height(12.dp))

        NexoWordmark(fontSize = 34.sp)
        Spacer(Modifier.height(4.dp))
        Text(
          text = stringResource(R.string.app_tagline),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
          text = stringResource(R.string.settings_about_title),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
          textAlign = TextAlign.Center,
          modifier = Modifier.testTag("about_author_title"),
        )

        Spacer(Modifier.height(20.dp))

        Text(
          text = stringResource(R.string.about_headline),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
          text = stringResource(R.string.about_body),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(28.dp))

        AcousticWaveCanvas(
          isActive = true,
          barCount = 40,
          activeColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
          modifier = Modifier
            .fillMaxWidth()
            .height(54.dp),
        )

        Spacer(Modifier.weight(1f))

        Text(
          text = stringResource(
            R.string.about_version_format,
            appVersion.versionName,
            appVersion.versionCode,
          ),
          style = NexoMonoTextStyle,
          color = LocalNexoColors.current.mutedText,
          modifier = Modifier
            .padding(bottom = 16.dp)
            .testTag("about_version_text"),
        )
      }
    }
  }
}
