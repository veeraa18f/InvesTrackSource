package InvestTrack.simulation

import android.widget.LinearLayout
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tuempresa.investtrack.R

/** Inserta la interfaz Compose en la navegación Android que comparten las pantallas. */
internal fun SimulationActivity.mountScreen(screen: @Composable ColumnScope.() -> Unit) {
    val view = ComposeView(this).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(
                primary = colorResource(R.color.colorTextPrimary),
                onPrimary = colorResource(R.color.colorBackground),
                background = colorResource(R.color.colorBackground),
                onBackground = colorResource(R.color.colorTextPrimary),
                surface = colorResource(R.color.colorSurface),
                onSurface = colorResource(R.color.colorTextPrimary),
                surfaceVariant = colorResource(R.color.colorSurface),
                onSurfaceVariant = colorResource(R.color.colorTextSecondary)
            )) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp), content = screen)
                }
            }
        }
    }
    content.addView(view, LinearLayout.LayoutParams(-1, -2))
}

@Composable
internal fun SimulationCard(action: (() -> Unit)? = null, body: @Composable ColumnScope.() -> Unit) {
    val contents: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp), content = body)
    }
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    if (action == null) {
        Card(Modifier.fillMaxWidth(), colors = colors, content = contents)
    } else {
        Card(onClick = action, modifier = Modifier.fillMaxWidth(), colors = colors, content = contents)
    }
}

@Composable
internal fun SimulationHeading(title: String) {
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
}

@Composable
internal fun MarketStatus(status: Int, retry: () -> Unit) {
    Text(stringResource(status), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    if (LiveMarket.canRetry(status)) {
        OutlinedButton(onClick = retry) { Text(stringResource(R.string.market_retry)) }
    }
}
