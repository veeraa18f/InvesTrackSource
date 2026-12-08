package InvestTrack.utils;

import android.content.Intent;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.tuempresa.investtrack.R;
import InvestTrack.utils.AppPreferences;
import InvestTrack.favorites.FavoritesActivity;
import InvestTrack.map.MapActivity;
import InvestTrack.simulation.MarketActivity;
import InvestTrack.simulation.PortfolioActivity;
import InvestTrack.profile.ProfileActivity;

/** Enlaza los botones de la barra inferior con Cartera, Mercado, Favoritos, Mapa y Perfil. */
public final class BottomNavHelper {

    private BottomNavHelper() {
    }

    public static void setup(AppCompatActivity activity, BottomNavigationView bottomNavigationView, int currentItemId) {
        bottomNavigationView.setSelectedItemId(currentItemId);
        bottomNavigationView.setOnItemSelectedListener(item -> {
            int selectedItemId = item.getItemId();
            if (selectedItemId == currentItemId) {
                return true;
            }

            Intent intent = buildIntent(activity, selectedItemId);
            if (intent == null) {
                return false;
            }

            activity.startActivity(intent);
            activity.finish();
            return true;
        });
    }

    private static Intent buildIntent(AppCompatActivity activity, int selectedItemId) {
        if (selectedItemId == R.id.menu_home) {
            return new Intent(activity, PortfolioActivity.class);
        }
        if (selectedItemId == R.id.menu_market) {
            return new Intent(activity, MarketActivity.class);
        }
        if (selectedItemId == R.id.menu_map) {
            return new Intent(activity, MapActivity.class);
        }
        if (selectedItemId == R.id.menu_favorites) {
            if (AppPreferences.isGuestMode(activity)) {
                Toast.makeText(activity, R.string.favorites_guest_unavailable, Toast.LENGTH_SHORT).show();
                return null;
            }
            return new Intent(activity, FavoritesActivity.class);
        }
        if (selectedItemId == R.id.menu_profile) {
            return new Intent(activity, ProfileActivity.class);
        }
        return null;
    }
}
