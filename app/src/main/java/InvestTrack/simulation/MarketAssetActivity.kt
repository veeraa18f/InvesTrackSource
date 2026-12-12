package InvestTrack.simulation

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.tuempresa.investtrack.R
import InvestTrack.data.Asset
import InvestTrack.data.InvestTrackRepository.TradeError
import InvestTrack.data.InvestTrackRepository.TradePreview
import InvestTrack.data.MarketQuote
import InvestTrack.data.SimulatedPortfolio
import InvestTrack.utils.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.util.UUID

/** Presenta la cotización, el estado de la cartera y el formulario de compra o venta simulada. */
class MarketAssetActivity : SimulationActivity() {
    private lateinit var feed: LiveMarket
    private var asset by mutableStateOf<Asset?>(null)
    private var portfolio by mutableStateOf<SimulatedPortfolio?>(null)
    private var quotes by mutableStateOf<Map<String, MarketQuote>>(emptyMap())
    private var favorite by mutableStateOf(false)
    private var status by mutableStateOf(R.string.market_live_connecting)
    private var draft by mutableStateOf<TradeDraft?>(null)
    private var quantityInput by mutableStateOf("")
    private var noteInput by mutableStateOf("")
    private var preview by mutableStateOf<TradePreview?>(null)
    private var saving by mutableStateOf(false)
    private var preparingPractice by mutableStateOf(false)
    private var practiceError by mutableStateOf(false)
    private var calculating: Job? = null
    private val listener = LiveMarket.Listener { values, state -> quotes = values; status = state }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openScreen(getString(R.string.market_stock_detail), 0)
        feed = LiveMarket.get(this)
        val assetId = intent.getStringExtra(ASSET_ID)
        if (assetId == null) {
            finish()
            return
        }
        val requestId = savedInstanceState?.getString("trade_id")
        if (requestId != null) {
            quantityInput = savedInstanceState.getString("trade_quantity").orEmpty()
            noteInput = savedInstanceState.getString("trade_note").orEmpty()
            draft = TradeDraft(requestId, savedInstanceState.getBoolean("trade_buy"),
                MarketQuote(assetId, savedInstanceState.getString("trade_price").orEmpty(),
                    savedInstanceState.getString("trade_quote_time").orEmpty()))
            calculate()
        }
        mountScreen {
            val stock = asset
            val summary = portfolio
            if (stock == null || summary == null) {
                Text(stringResource(R.string.market_live_connecting))
            } else {
                val quote = quotes[stock.id]
                SimulationCard {
                    SimulationHeading(stringResource(R.string.market_stock_name, stock.name, stock.ticker))
                    Text(quote?.let { usd(it.amount()) } ?: stringResource(R.string.market_no_quote),
                        style = MaterialTheme.typography.headlineMedium)
                    if (quote != null) Text(stringResource(R.string.market_last_trade, quoteDate(quote.timestamp)))
                    if (stock.ticker == PracticeMarket.SYMBOL) {
                        Text(stringResource(R.string.practice_source))
                        if (practiceError) {
                            Text(stringResource(R.string.practice_error), color = MaterialTheme.colorScheme.error)
                        }
                        if (quote == null || PracticeMarket.canAdvance(quote)) {
                            OutlinedButton(
                                onClick = { preparePractice(stock, quote != null) },
                                enabled = !preparingPractice
                            ) {
                                Text(stringResource(if (quote == null) R.string.practice_prepare else R.string.practice_advance))
                            }
                        }
                    } else {
                        MarketStatus(status, feed::retry)
                    }
                }
                SimulationCard {
                    val owned = summary.position(stock.id).quantityMicros
                    SimulationHeading(stringResource(R.string.simulation_trade_title))
                    Text(stringResource(R.string.simulation_holding, quantity(owned), cash(summary.balanceCents)))
                    Button(onClick = { quote?.let { openTrade(true, it) } }, enabled = quote != null,
                        modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.simulation_buy)) }
                    OutlinedButton(onClick = { quote?.let { openTrade(false, it) } },
                        enabled = quote != null && owned > 0, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.simulation_sell))
                    }
                }
                OutlinedButton(onClick = { toggleFavorite(stock.id) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(if (favorite) R.string.simulation_remove_favorite else R.string.simulation_add_favorite))
                }
            }
            val current = draft
            if (current != null) {
                val shown = preview
                AlertDialog(
                    onDismissRequest = { if (!saving) draft = null },
                    title = { Text(stringResource(if (current.buy) R.string.simulation_buy else R.string.simulation_sell)) },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(stringResource(R.string.simulation_trade_price,
                                usd(current.quote.amount()), quoteDate(current.quote.timestamp)))
                            OutlinedTextField(quantityInput, { quantityInput = it; calculate() },
                                label = { Text(stringResource(R.string.simulation_quantity)) },
                                singleLine = true, enabled = !saving,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                            if (shown != null && shown.error == TradeError.NONE) {
                                Text(stringResource(R.string.simulation_trade_total,
                                    cash(shown.amountCents), cash(shown.resultingBalanceCents)))
                            } else if (shown != null) {
                                Text(
                                    tradeError(shown.error),
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            OutlinedTextField(noteInput, { noteInput = it }, enabled = !saving, maxLines = 3,
                                label = { Text(stringResource(R.string.simulation_optional_note)) })
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { if (shown != null) saveTrade(current, shown) },
                            enabled = !saving && shown?.error == TradeError.NONE) {
                            Text(stringResource(R.string.simulation_confirm))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { draft = null }, enabled = !saving) {
                            Text(stringResource(android.R.string.cancel))
                        }
                    }
                )
            }
        }
        lifecycleScope.launch {
            val stock = withContext(Dispatchers.IO) { repository.getMarketStock(assetId) }
            if (stock == null) {
                finish()
                return@launch
            }
            asset = stock
            if (stock.ticker == PracticeMarket.SYMBOL) {
                preparePractice(stock, false)
            }
            refreshPortfolio()
            feed.updateStocks(listener, listOf(stock))
        }
    }

    override fun onStart() {
        super.onStart()
        if (::feed.isInitialized) feed.addListener(listener, listOfNotNull(asset))
    }

    override fun onStop() {
        if (::feed.isInitialized) feed.removeListener(listener)
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        draft?.let {
            outState.putString("trade_id", it.id)
            outState.putBoolean("trade_buy", it.buy)
            outState.putString("trade_price", it.quote.price)
            outState.putString("trade_quote_time", it.quote.timestamp)
            outState.putString("trade_quantity", quantityInput)
            outState.putString("trade_note", noteInput)
        }
        super.onSaveInstanceState(outState)
    }

    private fun refreshPortfolio() = lifecycleScope.launch {
        val stock = asset ?: return@launch
        val (snapshot, starred) = withContext(Dispatchers.IO) {
            repository.getSimulatedPortfolio(userId) to AppPreferences.isFavorite(this@MarketAssetActivity, stock.id)
        }
        portfolio = snapshot
        favorite = starred
    }

    private fun preparePractice(stock: Asset, nextStage: Boolean) {
        if (preparingPractice) return
        preparingPractice = true
        practiceError = false
        lifecycleScope.launch {
            try {
                val practice = withContext(Dispatchers.IO) {
                    PracticeMarket.quote(repository, stock, nextStage)
                }
                feed.publishPracticeQuote(practice)
            } catch (_: IllegalStateException) {
                practiceError = true
            } finally {
                preparingPractice = false
            }
        }
    }

    private fun toggleFavorite(assetId: String) {
        if (AppPreferences.isGuestMode(this)) {
            message(R.string.favorites_guest_unavailable)
            return
        }
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { AppPreferences.toggleFavorite(this@MarketAssetActivity, assetId) }
            refreshPortfolio()
        }
    }

    // Mantiene el precio de la vista previa y valida de nuevo dentro de la transacción de Room.
    private fun openTrade(buy: Boolean, quote: MarketQuote) {
        quantityInput = ""
        noteInput = ""
        draft = TradeDraft(UUID.randomUUID().toString(), buy, quote)
        calculate()
    }

    private fun calculate() {
        calculating?.cancel()
        preview = null
        val current = draft ?: return
        val micros = parseQuantity(quantityInput)
        calculating = lifecycleScope.launch {
            preview = withContext(Dispatchers.IO) {
                repository.previewTrade(userId, current.quote, current.buy, micros)
            }
        }
    }

    private fun saveTrade(trade: TradeDraft, shown: TradePreview) {
        if (saving) return
        saving = true
        val note = noteInput
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) { repository.confirmTrade(userId, trade.id, shown, note) }
            saving = false
            if (saved) {
                draft = null
                refreshPortfolio()
                message(R.string.simulation_trade_saved)
            } else {
                calculate()
                message(R.string.simulation_trade_changed)
            }
        }
    }

    private fun parseQuantity(value: String): Long {
        val normalized = value.trim().replace(',', '.')
        if (!QUANTITY.matches(normalized)) return 0
        return try { BigDecimal(normalized).movePointRight(6).longValueExact() }
        catch (_: ArithmeticException) { 0 }
    }

    private fun tradeError(error: TradeError): String = when (error) {
        TradeError.QUANTITY -> getString(R.string.simulation_error_quantity)
        TradeError.CASH -> getString(R.string.simulation_error_cash)
        TradeError.HOLDINGS -> getString(R.string.simulation_error_holdings)
        TradeError.AMOUNT -> getString(R.string.simulation_error_amount)
        TradeError.NONE -> ""
    }

    private fun message(id: Int) = Toast.makeText(this, id, Toast.LENGTH_LONG).show()

    private data class TradeDraft(val id: String, val buy: Boolean, val quote: MarketQuote)

    companion object {
        private const val ASSET_ID = "market_asset_id"
        private val QUANTITY = Regex("(?:[0-9]+(?:\\.[0-9]{0,6})?|\\.[0-9]{1,6})")

        @JvmStatic
        fun intent(context: Context, assetId: String) =
            Intent(context, MarketAssetActivity::class.java).putExtra(ASSET_ID, assetId)
    }
}
