package cz.darkwest.ellie;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.MenuItem;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Obrazovka „O aplikaci“: verze, aktualizace, hlaseni chyby. */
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
        box.addView(title);

        TextView ver = new TextView(this);
        ver.setText("Verze " + BuildConfig.VERSION_NAME + " (sestavení " + BuildConfig.VERSION_CODE + ")");
        ver.setTextSize(17);
        ver.setPadding(0, dp(4), 0, dp(16));
        box.addView(ver);

        TextView newTitle = new TextView(this);
        newTitle.setText("Co je nového");
        newTitle.setTextSize(20);
        newTitle.setPadding(0, dp(8), 0, dp(4));
        box.addView(newTitle);

        TextView notes = new TextView(this);
        notes.setText(PatchNotes.TEXT);
        notes.setTextSize(14);
        notes.setTextColor(look.text);
        notes.setLineSpacing(0, 1.15f);
        box.addView(notes);

        TextView bugTitle = new TextView(this);
        bugTitle.setText("Hlášení chyby");
        bugTitle.setTextSize(20);
        bugTitle.setPadding(0, dp(24), 0, dp(4));
        box.addView(bugTitle);

        final String report = BugReport.build(this);
        TextView rep = new TextView(this);
        rep.setText(report);
        rep.setTextIsSelectable(true);
        rep.setTextSize(13);
        rep.setBackgroundColor(look.card);
        rep.setTextColor(look.text);
        rep.setPadding(dp(12), dp(12), dp(12), dp(12));
        box.addView(rep);

        Button copy = new Button(this);
        copy.setText("Zkopírovat hlášení");
        copy.setOnClickListener(v -> {
            ClipboardManager cm = getSystemService(ClipboardManager.class);
            cm.setPrimaryClip(ClipData.newPlainText("Ellie – hlášení chyby", report));
            Toast.makeText(this, "Zkopírováno. Vlož ho do zprávy a dopiš, co se stalo.", Toast.LENGTH_LONG).show();
        });
        box.addView(copy);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(look.bg);
        sv.addView(box);
        setContentView(sv);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(item);
    }

    int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }
}
