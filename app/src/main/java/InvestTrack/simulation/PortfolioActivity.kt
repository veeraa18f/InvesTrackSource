package InvestTrack.simulation

import android.content.Intent
import android.os.Bundle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import com.tuempresa.investtrack.R
import InvestTrack.data.Asset
import InvestTrack.data.MarketQuote
import InvestTrack.data.SimulatedPortfolio
import InvestTrack.data.SimulatedTrade
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DateFormat
import java.util.Date

/** Presenta saldo, posiciones, valoración e historial en Compose. */
class PortfolioActivity : SimulationActivity() {
    private lateinit var feed: LiveMarket
    private var portfolio by mutableStateOf<SimulatedPortfolio?>(null)
    private var stocks by mutableStateOf<Map<String, Asset>>(emptyMap())
    private var quotes by mutableStateOf<Map<String, MarketQuote>>(emptyMap())
    private var marketOffline by mutableStateOf(false)
    private var noteTrade by mutableStateOf<SimulatedTrade?>(null)
    private var note by mutableStateOf("")
    private var savingNote by mutableStateOf(false)
    private var portfolioJob: Job? = null
    private val listener = LiveMarket.Listener { values, status ->
        quotes = values
        marketOffline = status == R.string.market_live_offline
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openScreen(getString(R.string.simulation_portfolio), R.id.menu_home)
        feed = LiveMarket.get(this)
        mountScreen {
            if (marketOffline) MarketStatus(R.string.market_live_offline, feed::retry)
            val current = portfolio
            if (current != null) {
                val unavailable = stringResource(R.string.market_no_quote)
                val prices = current.positions.mapValues { (id, position) ->
                    quotes[id]?.amount()?.multiply(SimulatedPortfolio.quantity(position.quantityMicros))
                        ?.setScale(2, RoundingMode.HALF_UP)
                }
                val total = if (prices.values.any { it == null }) null
                    else prices.values.filterNotNull().fold(BigDecimal.ZERO, BigDecimal::add)
                val costs = current.positions.values.sumOf { it.costCents }
                SimulationCard {
                    Text(stringResource(R.string.simulation_available))
                    Text(cash(current.balanceCents), style = MaterialTheme.typography.headlineMedium)
                    Text(stringResource(R.string.simulation_equity,
                        total?.let { usd(it.add(BigDecimal.valueOf(current.balanceCents, 2))) } ?: unavailable))
                    Text(stringResource(R.string.simulation_value, total?.let { usd(it) } ?: unavailable))
                    Text(stringResource(R.string.simulation_realized, cash(current.realizedCents)))
                    Text(stringResource(R.string.simulation_unrealized,
                        total?.let { usd(it.subtract(BigDecimal.valueOf(costs, 2))) } ?: unavailable))
                }
                SimulationHeading(stringResource(R.string.simulation_positions))
                if (current.positions.isEmpty()) {
                    SimulationCard {
                        Text(stringResource(R.string.simulation_no_positions))
                        OutlinedButton(onClick = {
                            startActivity(Intent(this@PortfolioActivity, MarketActivity::class.java))
                            finish()
                        }) { Text(stringResource(R.string.simulation_open_market)) }
                    }
                }
                current.positions.forEach { (id, position) ->
                    val stock = stocks[id]
                    if (stock != null) {
                        SimulationCard(action = { startActivity(MarketAssetActivity.intent(this@PortfolioActivity, id)) }) {
                            Text(stringResource(R.string.market_stock_name, stock.name, stock.ticker),
                                style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.simulation_position_detail, quantity(position.quantityMicros),
                                usd(position.averagePrice()), prices[id]?.let { usd(it) } ?: unavailable))
                        }
                    }
                }
                SimulationHeading(stringResource(R.string.simulation_history))
                if (current.trades.isEmpty()) SimulationCard { Text(stringResource(R.string.simulation_no_trades)) }
                val formatter = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale())
                current.trades.asReversed().forEach { trade ->
                    SimulationCard {
                        Text(stringResource(if (trade.buy) R.string.simulation_history_buy else R.string.simulation_history_sell,
                            stocks[trade.assetId]?.ticker ?: trade.assetId, cash(trade.amountCents)),
                            style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.simulation_history_detail, quantity(trade.quantityMicros),
                            usd(BigDecimal(trade.price)), formatter.format(Date(trade.createdAt))))
                        Text(quoteDate(trade.quoteTimestamp))
                        if (!trade.buy) Text(stringResource(R.string.simulation_realized, cash(trade.amountCents - trade.costCents)))
                        if (trade.note.isNotEmpty()) Text(trade.note)
                        OutlinedButton(onClick = { note = trade.note; noteTrade = trade }) {
                            Text(stringResource(if (trade.note.isEmpty()) R.string.simulation_add_note else R.string.simulation_edit_note))
                        }
                    }
                }
            }
            noteTrade?.let { trade ->
                AlertDialog(
                    onDismissRequest = { if (!savingNote) noteTrade = null },
                    title = { Text(stringResource(R.string.simulation_edit_note)) },
                    text = { OutlinedTextField(note, { note = it }, enabled = !savingNote, maxLines = 5,
                        label = { Text(stringResource(R.string.simulation_optional_note)) }) },
                    confirmButton = {
                        TextButton(onClick = { saveNote(trade) }, enabled = !savingNote) {
                            Text(stringResource(R.string.simulation_save))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { noteTrade = null }, enabled = !savingNote) {
                            Text(stringResource(android.R.string.cancel))
                        }
                    }
                )
            }
        }
        if (savedInstanceState?.containsKey("note_trade") == true) {
            val sequence = savedInstanceState.getLong("note_trade")
            note = savedInstanceState.getString("note").orEmpty()
            lifecycleScope.launch {
                noteTrade = withContext(Dispatchers.IO) {
                    repository.getSimulatedPortfolio(userId).trades.find { it.sequence == sequence }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        feed.addListener(listener, portfolio?.positions?.keys.orEmpty().mapNotNull { stocks[it] })
    }

    override fun onResume() {
        super.onResume()
        refreshPortfolio()
    }

    override fun onStop() {
        feed.removeListener(listener)
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        noteTrade?.let {
            outState.putLong("note_trade", it.sequence)
            outState.putString("note", note)
        }
        super.onSaveInstanceState(outState)
    }

    // Recupera operaciones y metadatos de Room sin bloquear Compose al reabrir la pantalla.
    private fun refreshPortfolio() {
        portfolioJob?.cancel()
        portfolioJob = lifecycleScope.launch {
            val (snapshot, catalog) = withContext(Dispatchers.IO) {
                repository.getSimulatedPortfolio(userId) to repository.marketStocks.associateBy { it.id }
            }
            stocks = catalog
            portfolio = snapshot
            feed.updateStocks(listener, snapshot.positions.keys.mapNotNull { stocks[it] })
        }
    }

    private fun saveNote(trade: SimulatedTrade) {
        if (savingNote) return
        savingNote = true
        val text = note
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { repository.updateTradeNote(userId, trade.sequence, text) }
            savingNote = false
            noteTrade = null
            refreshPortfolio()
        }
    }
}
