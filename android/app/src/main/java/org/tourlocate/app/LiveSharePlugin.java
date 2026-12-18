package org.tourlocate.app;

import android.Manifest;
import android.content.Intent;
import android.os.Build;

import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

/**
 * Brücke zwischen Web-App und LiveShareService. Die Web-App ruft beim Start des
 * Teilens startSharing({url, token, secret}) auf; der native Dienst übernimmt
 * dann den Standort-Upload (auch bei gesperrtem Bildschirm). isRunning() lässt
 * die Web-App einen schon laufenden Dienst erkennen (z. B. nach Seitenwechsel).
 */
@CapacitorPlugin(
    name = "LiveShare",
    permissions = {
        @Permission(alias = "location", strings = {
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        })
    }
)
public class LiveSharePlugin extends Plugin {

    @PluginMethod
    public void startSharing(PluginCall call) {
        if (call.getString("url") == null || call.getString("token") == null
                || call.getString("secret") == null) {
            call.reject("missing-args");
            return;
        }
        // Ab Android 14 verlangt ein Foreground-Service vom Typ „location" eine
        // erteilte Standort-Laufzeitberechtigung — sonst wirft startForeground
        // eine SecurityException und die App stürzt ab. Daher hier VOR dem Start
        // prüfen und ggf. anfordern; der Dienst läuft erst nach der Freigabe an.
        if (getPermissionState("location") == PermissionState.GRANTED) {
            launchService(call);
        } else {
            requestPermissionForAlias("location", call, "locationPermCallback");
        }
    }

    @PermissionCallback
    private void locationPermCallback(PluginCall call) {
        if (getPermissionState("location") == PermissionState.GRANTED) {
            launchService(call);
        } else {
            call.reject("no-location-permission");
        }
    }

    private void launchService(PluginCall call) {
        Intent i = new Intent(getContext(), LiveShareService.class);
        i.putExtra("url", call.getString("url"));
        i.putExtra("token", call.getString("token"));
        i.putExtra("secret", call.getString("secret"));
        i.putExtra("lang", call.getString("lang")); // optional (de/en/fr/es)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getContext().startForegroundService(i);
        } else {
            getContext().startService(i);
        }
        call.resolve();
    }

    @PluginMethod
    public void stopSharing(PluginCall call) {
        getContext().stopService(new Intent(getContext(), LiveShareService.class));
        call.resolve();
    }

    @PluginMethod
    public void isRunning(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("running", LiveShareService.RUNNING);
        call.resolve(ret);
    }

    // Link im SYSTEM-Browser öffnen (statt in der App-WebView). Für den
    // Eigencheck „Ansicht öffnen": So bleibt die App auf der Teilen-Seite,
    // während der Betrachter parallel im Browser läuft.
    @PluginMethod
    public void openExternal(PluginCall call) {
        String url = call.getString("url");
        if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))) {
            call.reject("bad-url");
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(i);
            call.resolve();
        } catch (Exception e) {
            call.reject("open-failed", e);
        }
    }
}
