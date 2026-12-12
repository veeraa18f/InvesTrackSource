package InvestTrack.simulation

import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import com.tuempresa.investtrack.R
import InvestTrack.data.Asset
import InvestTrack.data.MarketQuote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.GeneralSecurityException

/** Busca acciones en Compose y conecta las filas visibles con el servicio de cotizaciones. */
class MarketActivity : SimulationActivity() {
    private lateinit var feed: LiveMarket
    private var query by mutableStateOf("")
    private var matches by mutableStateOf<List<StockDirectory.Entry>>(emptyList())
    private var assets by mutableStateOf<Map<String, Asset>>(emptyMap())
    private var quotes by mutableStateOf<Map<String, MarketQuote>>(emptyMap())
    private var status by mutableStateOf(R.string.market_live_connecting)
    private var directory = StockDirectory.examples()
    private var loadingDirectory by mutableStateOf(true)
    private var queryJob: Job? = null
    private var opening = false
    private val listener = LiveMarket.Listener { values, state ->
        quotes = values
        status = state
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openScreen(getString(R.string.market_title), R.id.menu_market)
        feed = LiveMarket.get(this)
        query = savedInstanceState?.getString("query").orEmpty()
        header.addView(button(R.string.market_data, ::editCredentials),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        mountScreen {
            Button(
                onClick = {
                    openStock(StockDirectory.Entry(PracticeMarket.SYMBOL, PracticeMarket.NAME), null)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.practice_open))
            }
            MarketStatus(status, feed::retry)
            OutlinedTextField(query, { query = it; refreshMatches() }, Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.market_search)) }, singleLine = true)
            if (matches.isEmpty()) {
                Text(stringResource(if (loadingDirectory) R.string.market_directory_loading else R.string.market_empty))
            }
            matches.forEach { entry ->
                val stock = assets[entry.symbol]
                SimulationCard(action = { openStock(entry, stock) }) {
                    Text(stringResource(R.string.market_stock_name, entry.name, entry.symbol),
                        style = MaterialTheme.typography.titleMedium)
                    val quote = stock?.let { quotes[it.id] }
                    Text(when {
                        quote != null -> usd(quote.amount()) + " · " + quoteDate(quote.timestamp)
                        stock != null -> stringResource(R.string.market_no_quote)
                        else -> stringResource(R.string.market_open_quote)
                    })
                }
            }
        }
        lifecycleScope.launch {
            directory = withContext(Dispatchers.IO) { StockDirectory.load(applicationContext) }
            loadingDirectory = false
            refreshMatches()
        }
    }

    override fun onStart() {
        super.onStart()
        feed.addListener(listener, matches.mapNotNull { assets[it.symbol] })
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            assets = withContext(Dispatchers.IO) { repository.marketStocks.associateBy { it.ticker } }
            refreshMatches()
        }
    }

    override fun onStop() {
        feed.removeListener(listener)
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("query", query)
        super.onSaveInstanceState(outState)
    }

    // Ejecuta el filtro fuera del hilo de interfaz y sustituye los resultados de la búsqueda anterior.
    private fun refreshMatches() {
        queryJob?.cancel()
        val search = query.trim()
        val saved = assets.values.filterNot { it.ticker == PracticeMarket.SYMBOL }
        val catalog = directory.filterNot { it.symbol == PracticeMarket.SYMBOL }
        queryJob = lifecycleScope.launch {
            if (search.isNotEmpty()) delay(120)
            matches = withContext(Dispatchers.Default) {
                if (search.isEmpty()) {
                    saved.take(24).map { StockDirectory.Entry(it.ticker, it.name) }
                } else {
                    val candidates = (catalog + saved.map { StockDirectory.Entry(it.ticker, it.name) })
                        .distinctBy { it.symbol }
                    StockDirectory.search(candidates, search, 24)
                }
            }
            feed.updateStocks(listener, matches.mapNotNull { assets[it.symbol] })
        }
    }

    private fun openStock(entry: StockDirectory.Entry, stock: Asset?) {
        if (opening) return
        opening = true
        lifecycleScope.launch {
            try {
                val selected = stock ?: withContext(Dispatchers.IO) {
                    repository.registerMarketStock(entry.symbol, entry.name)
                }
                if (selected == null) {
                    Toast.makeText(this@MarketActivity, R.string.market_no_quote, Toast.LENGTH_SHORT).show()
                } else {
                    startActivity(MarketAssetActivity.intent(this@MarketActivity, selected.id))
                }
            } finally {
                opening = false
            }
        }
    }

    // La clave se oculta en el formulario y se guarda cifrada en el dispositivo.
    private fun editCredentials() {
        val key = input(R.string.market_twelve_key).apply {
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            if (android.os.Build.VERSION.SDK_INT >= 26) importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        }
        val fields = dialogFields()
        append(fields, text(getString(R.string.market_twelve_description), 14, false), 0)
        append(fields, key, 12)
        val dialog = AlertDialog.Builder(this).setTitle(R.string.market_data).setView(fields)
            .setNegativeButton(android.R.string.cancel, null)
            .setNeutralButton(R.string.market_twelve_disconnect) { _, _ ->
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) { TwelveDataKey.clear(this@MarketActivity) }
                    feed.keyChanged()
                }
            }
            .setPositiveButton(R.string.simulation_save, null).show()
        val save = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        save.setOnClickListener {
            val value = key.text.toString().trim()
            if (!value.matches(Regex("[A-Za-z0-9_-]+"))) {
                key.error = getString(R.string.market_twelve_required)
                return@setOnClickListener
            }
            save.isEnabled = false
            lifecycleScope.launch {
                try {
                    withContext(Dispatchers.IO) { TwelveDataKey.save(this@MarketActivity, value) }
                    feed.keyChanged()
                    dialog.dismiss()
                } catch (error: Exception) {
                    if (error !is IOException && error !is GeneralSecurityException) throw error
                    key.error = getString(R.string.market_live_credentials_error)
                    save.isEnabled = true
                }
            }
        }
    }
}
