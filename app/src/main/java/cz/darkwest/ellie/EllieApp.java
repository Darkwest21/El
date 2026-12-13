package cz.darkwest.ellie;

import android.app.Application;

import java.io.PrintWriter;
import java.io.StringWriter;

/** Pri padu aplikace ulozi chybu, aby sla pozdeji poslat v hlaseni chyby. */
public class EllieApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                StringWriter sw = new StringWriter();
                error.printStackTrace(new PrintWriter(sw));
                String trace = sw.toString();
                if (trace.length() > 3000) trace = trace.substring(0, 3000);
                getSharedPreferences("crash", MODE_PRIVATE).edit()
                        .putString("last", System.currentTimeMillis() + "\n" + trace)
                        .commit();
            } catch (Throwable ignored) {
            }
            if (previous != null) previous.uncaughtException(thread, error);
        });
    }
}
