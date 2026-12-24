package eu.darken.capod.main.ui.settings

import eu.darken.capod.common.settings.SettingsSection
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.ArrowBack
import androidx.compose.material.icons.twotone.Book
import androidx.compose.material.icons.automirrored.twotone.MenuBook
import androidx.compose.material.icons.twotone.DevicesOther
import androidx.compose.material.icons.twotone.Favorite
import androidx.compose.material.icons.twotone.Settings
import androidx.compose.material.icons.twotone.SupportAgent
import androidx.compose.material.icons.twotone.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import eu.darken.capod.R
import eu.darken.capod.common.compose.Preview2
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.common.BuildConfigWrap
import app.airconnect.strings.R as AirR
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.darken.capod.common.error.ErrorEventHandler
import eu.darken.capod.common.navigation.Nav
import eu.darken.capod.common.navigation.NavigationEventHandler
import eu.darken.capod.common.settings.SettingsBaseItem
import eu.darken.capod.common.settings.SettingsCategoryHeader

@Composable
fun SettingsScreenHost(vm: SettingsViewModel = hiltViewModel()) {
    ErrorEventHandler(vm)
    NavigationEventHandler(vm)

    val info = androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    if (info.intValue != 0) LocalInfo(info.intValue) { info.intValue = 0 }
    val state by vm.state.collectAsStateWithLifecycle(initialValue = null)
    state?.let {
        SettingsScreen(
            state = it,
            onNavigateUp = { vm.navUp() },
            onGeneralSettings = { vm.navTo(Nav.Settings.General) },
            onDeviceManager = { vm.navTo(Nav.Main.DeviceManager) },
            onUpgradeStatus = { vm.navTo(Nav.Main.Upgrade(manage = true)) },
            onSupport = { vm.navTo(Nav.Settings.Support) },
            onWiki = { info.intValue = AirR.string.ac_guide },
            onChangelog = { info.intValue = AirR.string.ac_changes },
            onHelpTranslate = { info.intValue = AirR.string.ac_languages },
            onAcknowledgements = { vm.navTo(Nav.Settings.Acknowledgements) },
            onPrivacyPolicy = { info.intValue = AirR.string.ac_privacy },
            onSponsor = { url -> vm.openUrl(url) },
        )
    }
}

@Composable
fun SettingsScreen(
    state: SettingsViewModel.State,
    onNavigateUp: () -> Unit,
    onGeneralSettings: () -> Unit,
    onDeviceManager: () -> Unit,
    onUpgradeStatus: () -> Unit,
    onSupport: () -> Unit,
    onWiki: () -> Unit,
    onChangelog: () -> Unit,
    onHelpTranslate: () -> Unit,
    onAcknowledgements: () -> Unit,
    onPrivacyPolicy: () -> Unit,
    onSponsor: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(text = stringResource(R.string.settings_label))
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateUp) {
                        Icon(
                            imageVector = Icons.AutoMirrored.TwoTone.ArrowBack,
                            contentDescription = null,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = innerPadding,
        ) {
            item {
                SettingsSection {
                    SettingsBaseItem(
                        title = stringResource(R.string.settings_devices_label),
                        subtitle = stringResource(R.string.settings_devices_description),
                        icon = Icons.TwoTone.DevicesOther,
                        onClick = onDeviceManager,
                    )
                    SettingsBaseItem(
                        title = stringResource(AirR.string.ac_general),
                        subtitle = stringResource(R.string.settings_general_description),
                        icon = Icons.TwoTone.Settings,
                        onClick = onGeneralSettings,
                    )
                }
            }
            item {
                SettingsCategoryHeader(text = stringResource(R.string.settings_category_other_label))
            }
            item {
                SettingsSection {
                    SettingsBaseItem(
                        title = stringResource(R.string.settings_support_label),
                        subtitle = stringResource(R.string.settings_support_description),
                        icon = Icons.TwoTone.SupportAgent,
                        onClick = onSupport,
                    )
                    SettingsBaseItem(
                        title = stringResource(AirR.string.ac_guide_title),
                        subtitle = stringResource(AirR.string.airconnect_welcome),
                        icon = Icons.AutoMirrored.TwoTone.MenuBook,
                        onClick = onWiki,
                    )
                }
            }
            item {
                SettingsSection {
                    SettingsBaseItem(
                        title = stringResource(R.string.changelog_label),
                        subtitle = BuildConfigWrap.VERSION_DESCRIPTION,
                        iconPainter = painterResource(R.drawable.ic_changelog_onsurface),
                        onClick = onChangelog,
                    )
                    SettingsBaseItem(
                        title = stringResource(AirR.string.ac_languages_title),
                        subtitle = stringResource(AirR.string.ac_languages_short),
                        icon = Icons.TwoTone.Translate,
                        onClick = onHelpTranslate,
                    )
                    SettingsBaseItem(
                        title = stringResource(R.string.settings_acknowledgements_label),
                        subtitle = stringResource(R.string.general_thank_you_label),
                        icon = Icons.TwoTone.Favorite,
                        onClick = onAcknowledgements,
                    )
                    SettingsBaseItem(
                        title = stringResource(R.string.settings_privacy_policy_label),
                        subtitle = stringResource(R.string.settings_privacy_policy_desc),
                        icon = Icons.TwoTone.Book,
                        onClick = onPrivacyPolicy,
                    )
                }
            }
        }
    }
}

@Preview2
@Composable
private fun SettingsScreenPreview() = PreviewWrapper {
    SettingsScreen(
        state = SettingsViewModel.State(isPro = true, sponsorUrl = "https://example.com"),
        onNavigateUp = {},
        onGeneralSettings = {},
        onDeviceManager = {},
        onUpgradeStatus = {},
        onSupport = {},
        onWiki = {},
        onChangelog = {},
        onHelpTranslate = {},
        onAcknowledgements = {},
        onPrivacyPolicy = {},
        onSponsor = {},
    )
}

@Composable
internal fun LocalInfo(body: Int, close: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.app_name)) },
        text = { Text(stringResource(body), Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) },
        confirmButton = { androidx.compose.material3.TextButton(onClick = close) {
            Text(stringResource(android.R.string.ok))
        } },
    )
}
