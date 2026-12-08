package InvestTrack.simulation;

import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;

import com.google.android.material.button.MaterialButton;
import com.tuempresa.investtrack.R;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.text.DateFormat;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalAccessor;
import java.util.Date;
import java.util.Locale;

import InvestTrack.data.InvestTrackRepository;
import InvestTrack.utils.AppPreferences;
import InvestTrack.utils.BottomNavHelper;

/** Reúne la interfaz y el formato de importes compartidos por las pantallas de simulación. */
public abstract class SimulationActivity extends AppCompatActivity {
    LinearLayout content;
    LinearLayout header;
    InvestTrackRepository repository;
    String userId;

    void openScreen(CharSequence title, int tab) {
        setContentView(R.layout.activity_simulation);
        setTitle(title);
        content = findViewById(R.id.simulation_content);
        header = findViewById(R.id.simulation_header);
        TextView heading = findViewById(R.id.simulation_title);
        heading.setText(title);
        ViewCompat.setAccessibilityHeading(heading, true);
        if (tab == 0) {
            findViewById(R.id.main_navigation).setVisibility(View.GONE);
            View back = findViewById(R.id.simulation_back);
            back.setVisibility(View.VISIBLE);
            back.setOnClickListener(view -> finish());
        } else {
            BottomNavHelper.setup(this, findViewById(R.id.bottom_nav_main), tab);
        }
        repository = InvestTrackRepository.getInstance(this);
        userId = AppPreferences.getActiveUserId(this);
    }

    TextView text(CharSequence text, int sp, boolean bold) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextSize(sp);
        label.setTextColor(ContextCompat.getColor(this, bold ? R.color.colorTextPrimary : R.color.colorTextSecondary));
        if (bold) {
            label.setTypeface(label.getTypeface(), android.graphics.Typeface.BOLD);
        }
        return label;
    }

    void append(LinearLayout parent, View child, int topMargin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(topMargin);
        parent.addView(child, params);
    }

    MaterialButton button(@StringRes int label, Runnable action) {
        MaterialButton button = new MaterialButton(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setLetterSpacing(0.015f);
        button.setTextColor(ContextCompat.getColorStateList(this, R.color.simulation_action_text));
        button.setOnClickListener(view -> action.run());
        return button;
    }

    EditText input(@StringRes int hint) {
        EditText input = new EditText(this, null, androidx.appcompat.R.attr.editTextStyle);
        input.setHint(hint);
        input.setTextColor(ContextCompat.getColor(this, R.color.colorTextPrimary));
        input.setHintTextColor(ContextCompat.getColor(this, R.color.colorTextSecondary));
        input.setBackgroundResource(R.drawable.bg_edittext);
        input.setMinimumHeight(dp(48));
        input.setPadding(dp(12), dp(8), dp(12), dp(8));
        return input;
    }

    LinearLayout dialogFields() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(24), dp(12), dp(24), 0);
        return layout;
    }

    String usd(BigDecimal value) {
        NumberFormat formatter = NumberFormat.getNumberInstance(locale());
        formatter.setMinimumFractionDigits(2);
        formatter.setMaximumFractionDigits(4);
        return getString(R.string.simulation_usd, formatter.format(value));
    }

    String cash(long cents) {
        return usd(BigDecimal.valueOf(cents, 2));
    }

    String quantity(long micros) {
        NumberFormat formatter = NumberFormat.getNumberInstance(locale());
        formatter.setMaximumFractionDigits(6);
        return formatter.format(InvestTrack.data.SimulatedPortfolio.quantity(micros));
    }

    String quoteDate(String timestamp) {
        if (timestamp.isEmpty()) {
            return getString(R.string.market_archived_practice_price);
        }
        if (timestamp.length() == 10) {
            return getString(R.string.market_closing_price, timestamp);
        }
        TemporalAccessor time = DateTimeFormatter.ISO_DATE_TIME.parse(timestamp);
        if (time.isSupported(ChronoField.INSTANT_SECONDS)) {
            DateFormat formatter = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM, locale());
            return formatter.format(new Date(Instant.from(time).toEpochMilli()));
        }
        // Las cotizaciones antiguas sin zona horaria conservan su hora original.
        return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT, FormatStyle.MEDIUM)
                .withLocale(locale()).format(time);
    }

    Locale locale() {
        return getResources().getConfiguration().getLocales().get(0);
    }

    int dp(int value) {
        return (int) (getResources().getDisplayMetrics().density * value + 0.5f);
    }
}
