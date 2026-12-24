package eu.darken.capod.main.ui.onboarding

import app.airconnect.strings.R as AirR
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import eu.darken.capod.R
import eu.darken.capod.common.compose.Preview2
import eu.darken.capod.common.compose.PreviewWrapper

import eu.darken.capod.common.error.ErrorEventHandler
import eu.darken.capod.common.navigation.NavigationEventHandler

@Composable
fun OnboardingScreenHost(vm: OnboardingViewModel = hiltViewModel()) {
    ErrorEventHandler(vm)
    NavigationEventHandler(vm)

    val info = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (info.value) eu.darken.capod.main.ui.settings.LocalInfo(AirR.string.ac_privacy) { info.value = false }
    OnboardingScreen(
        onPrivacyPolicy = { info.value = true },
        onContinue = { vm.finishOnboarding() },
    )
}

@Composable
fun OnboardingScreen(
    onPrivacyPolicy: () -> Unit,
    onContinue: () -> Unit,
) {
    Scaffold(bottomBar = {
        Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()
            .navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp).heightIn(min = 52.dp)) {
            Text(stringResource(R.string.general_continue_action))
        }
    }) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.airconnect_pro_hero), null, Modifier.size(190.dp))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(18.dp))
            Text(stringResource(AirR.string.airconnect_welcome), Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            Text(stringResource(AirR.string.airconnect_pair), Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.onboarding_body3), Modifier.fillMaxWidth())
            androidx.compose.material3.TextButton(onClick = onPrivacyPolicy) {
                Text(stringResource(R.string.settings_privacy_policy_label))
            }
        }
    }
}

@Preview2
@Composable
private fun OnboardingScreenPreview() = PreviewWrapper {
    OnboardingScreen(onPrivacyPolicy = {}, onContinue = {})
}
