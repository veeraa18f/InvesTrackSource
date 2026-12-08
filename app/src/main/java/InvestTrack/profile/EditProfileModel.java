package InvestTrack.profile;

import android.content.Context;

import InvestTrack.utils.AppPreferences;

/** Lee y actualiza la información del perfil mediante el repositorio. */
public class EditProfileModel implements EditProfileContract.Model {

    private final Context context;

    public EditProfileModel(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override
    public String getProfileUsername() {
        return AppPreferences.getProfileUsername(context);
    }

    @Override
    public String getProfilePhone() {
        return AppPreferences.getProfilePhone(context);
    }

    @Override
    public String getProfileEmail() {
        return AppPreferences.getProfileEmail(context);
    }

    @Override
    public boolean isGuestMode() {
        return AppPreferences.isGuestMode(context);
    }

    @Override
    public void setProfileData(String username, String phone, String email) {
        AppPreferences.setProfileData(context, username, phone, email);
    }
}
