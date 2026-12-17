package com.nexo.tts.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
        title = { Text(stringResource(R.string.title_online_config)) },
        navigationIcon = {
          IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("online_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
          }
        },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(16.dp)
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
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

@Composable
private fun OnlineProviderCard(
  config: OnlineProviderConfig,
  isTesting: Boolean,
  onSaveAndTest: (OnlineProviderConfig) -> Unit,
) {
  var apiKey by remember(config.apiKey) { mutableStateOf(config.apiKey) }
  var modelName by remember(config.modelName) { mutableStateOf(config.modelName) }
  var revealKey by remember { mutableStateOf(false) }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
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
        modifier = Modifier.fillMaxWidth(),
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
