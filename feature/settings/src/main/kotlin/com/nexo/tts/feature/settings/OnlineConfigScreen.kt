package com.nexo.tts.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.tts.core.model.OnlineProviderConfig
import com.nexo.tts.core.model.OnlineProviderType
import com.nexo.tts.core.ui.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineConfigScreen(
  viewModel: SettingsViewModel,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  val state by viewModel.uiState.collectAsStateWithLifecycle()

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
      TopAppBar(
        title = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(stringResource(R.string.title_online_config))
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = MaterialTheme.colorScheme.secondaryContainer,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
            ) {
              Text(
                text = stringResource(R.string.badge_beta),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
              )
            }
          }
        },
        navigationIcon = {
          IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("online_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
          }
        },
      )
    },
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      val useTwoCols = maxWidth >= 720.dp

      if (useTwoCols) {
        val rows = OnlineProviderType.entries.chunked(2)
        Column(
          modifier = Modifier
            .widthIn(max = 1040.dp)
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          OnlineBetaNoticeCard()
          rows.forEach { rowProviders ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
              rowProviders.forEach { provider ->
                val saved = state.settings.onlineConfigs[provider]
                  ?: OnlineProviderConfig(provider = provider)
                OnlineProviderCard(
                  config = saved,
                  isTesting = state.testingProvider == provider,
                  onSaveAndTest = viewModel::saveAndTestOnlineConfig,
                  modifier = Modifier.weight(1f),
                )
              }
              if (rowProviders.size == 1) {
                Spacer(Modifier.weight(1f))
              }
            }
          }
        }
      } else {
        Column(
          modifier = Modifier
            .widthIn(max = 680.dp)
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          OnlineBetaNoticeCard()
          OnlineProviderType.entries.forEach { provider ->
            val saved = state.settings.onlineConfigs[provider]
              ?: OnlineProviderConfig(provider = provider)
            OnlineProviderCard(
              config = saved,
              isTesting = state.testingProvider == provider,
              onSaveAndTest = viewModel::saveAndTestOnlineConfig,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun OnlineBetaNoticeCard() {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = stringResource(R.string.online_beta_title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
      )
      Text(
        text = stringResource(R.string.online_beta_notice),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun OnlineProviderCard(
  config: OnlineProviderConfig,
  isTesting: Boolean,
  onSaveAndTest: (OnlineProviderConfig) -> Unit,
  modifier: Modifier = Modifier,
) {
  var apiKey by remember(config.apiKey) { mutableStateOf(config.apiKey) }
  var modelName by remember(config.modelName) { mutableStateOf(config.modelName) }
  var revealKey by remember { mutableStateOf(false) }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(config.provider.displayName, style = MaterialTheme.typography.titleSmall)
        val statusText = if (config.verified) {
          stringResource(R.string.online_status_verified)
        } else {
          stringResource(R.string.online_status_unverified)
        }
        Text(
          text = statusText,
          style = MaterialTheme.typography.labelMedium,
          color = if (config.verified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      OutlinedTextField(
        value = apiKey,
        onValueChange = { apiKey = it },
        label = { Text(stringResource(R.string.online_api_key_label)) },
        singleLine = true,
        visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
          IconButton(onClick = { revealKey = !revealKey }) {
            Icon(
              imageVector = if (revealKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
              contentDescription = null,
            )
          }
        },
        modifier = Modifier.fillMaxWidth(),
      )

      OutlinedTextField(
        value = modelName,
        onValueChange = { modelName = it },
        label = { Text(stringResource(R.string.online_model_label)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      config.lastError?.let { err ->
        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
      }

      Button(
        onClick = { onSaveAndTest(config.copy(apiKey = apiKey, modelName = modelName)) },
        enabled = !isTesting && apiKey.isNotBlank(),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
      ) {
        if (isTesting) {
          CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
          Spacer(Modifier.width(8.dp))
        }
        Text(stringResource(R.string.online_test_connection))
      }
    }
  }
}
