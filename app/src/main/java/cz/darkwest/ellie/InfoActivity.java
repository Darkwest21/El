package cz.darkwest.ellie;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Obrazovka „O aplikaci“: verze a co je noveho. Hlaseni chyby je nahore pod „!“. */
public class InfoActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        Look.apply(this);
        super.onCreate(state);
        Look look = Look.get(this);
        if (getActionBar() != null) getActionBar().setDisplayHomeAsUpEnabled(true);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = dp(20);
        box.setPadding(p, p, p, p);

        TextView title = new TextView(this);
        title.setText("Ellie");
        title.setTextSize(28);
        title.setTextColor(look.text);
        box.addView(title);

        TextView ver = new TextView(this);
        ver.setText("Verze " + BuildConfig.VERSION_NAME + " (sestavení " + BuildConfig.VERSION_CODE + ")");
        ver.setTextSize(17);
        ver.setTextColor(look.sub);
        ver.setPadding(0, dp(4), 0, dp(16));
        box.addView(ver);

        TextView newTitle = new TextView(this);
        newTitle.setText("Co je nového");
        newTitle.setTextSize(20);
        newTitle.setTextColor(look.header);
        newTitle.setPadding(0, dp(8), 0, dp(4));
        box.addView(newTitle);

        TextView notes = new TextView(this);
        notes.setText(PatchNotes.TEXT);
        notes.setTextSize(14);
        notes.setTextColor(look.text);
        notes.setLineSpacing(0, 1.15f);
        box.addView(notes);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(look.bg);
        sv.addView(box);
        setContentView(sv);
        if (BuildConfig.DEBUG && getIntent().getBooleanExtra("bug", false)) sv.post(this::bugReport);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, 1, 0, "!").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        if (item.getItemId() == 1) { bugReport(); return true; }
        return super.onOptionsItemSelected(item);
    }

    private void bugReport() {
        final String report = BugReport.build(this);
        TextView rep = new TextView(this);
        rep.setText(report);
        rep.setTextIsSelectable(true);
        rep.setTextSize(13);
        rep.setPadding(dp(20), dp(12), dp(20), dp(4));
        ScrollView sv = new ScrollView(this);
        sv.addView(rep);
        new AlertDialog.Builder(this)
                .setTitle("Hlášení chyby")
                .setView(sv)
                .setPositiveButton("Zkopírovat", (d, w) -> {
                    ClipboardManager cm = getSystemService(ClipboardManager.class);
                    cm.setPrimaryClip(ClipData.newPlainText("Ellie – hlášení chyby", report));
                    Toast.makeText(this, "Zkopírováno. Vlož ho do zprávy a dopiš, co se stalo.", Toast.LENGTH_LONG).show();
                })
                .setNegativeButton("Zavřít", null)
                .show();
    }

    int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }
}
