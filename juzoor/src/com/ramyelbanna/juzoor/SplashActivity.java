package com.ramyelbanna.juzoor;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;
import com.ramyelbanna.juzoor.ui.MatrixHeroView;
import com.ramyelbanna.juzoor.ui.Ui;

/**
 * First-run legal splash.
 *
 * <p>Shown only until the user accepts the disclaimer.  On later launches it
 * immediately forwards to {@link MainActivity} so returning users never see it
 * again.  The acceptance is persisted in {@link Prefs} and logged.</p>
 */
public class SplashActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        if (Prefs.termsAccepted()) {
            goMain();
            return;
        }
        LogManager.i(getString(R.string.splash_shown));
        buildUi();
    }

    private void buildUi() {
        this.body.removeAllViews();
        this.body.setGravity(17);

        if (Prefs.cinematicHero()) {
            MatrixHeroView hero = new MatrixHeroView(this);
            hero.setContentDescription(getString(R.string.hero_matrix_desc));
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1,
                    Ui.dp(this, 214.0f));
            hlp.topMargin = Ui.dp(this, 4.0f);
            this.body.addView(hero, hlp);
        } else {
            ImageView logo = new ImageView(this);
            logo.setImageResource(R.drawable.logo_juzoor);
            logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
            logo.setContentDescription(getString(R.string.home_logo_desc));
            logo.setBackground(Ui.round(Ui.surface2(), Ui.dp(this, 26.0f)));
            int size = Ui.dp(this, 108.0f);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(size, size);
            llp.topMargin = Ui.dp(this, 18.0f);
            this.body.addView(logo, llp);
        }

        TextView welcome = Ui.text(this, getString(R.string.splash_welcome), 26.0f, Ui.GOLD, true);
        welcome.setGravity(17);
        welcome.setPadding(0, Ui.dp(this, 20.0f), 0, Ui.dp(this, 4.0f));
        this.body.addView(welcome, Ui.lp(-1, -2));

        TextView tagline = Ui.text(this, getString(R.string.app_tagline), 12.0f, Ui.muted(), false);
        tagline.setGravity(17);
        this.body.addView(tagline, Ui.lp(-1, -2));

        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams clp = Ui.lp(-1, -2);
        clp.topMargin = Ui.dp(this, 26.0f);
        card.addView(Ui.text(this, getString(R.string.splash_disclaimer_title), 13.0f, Ui.GOLD, true));
        TextView legal = Ui.text(this, getString(R.string.splash_disclaimer), 14.0f, Ui.text(), false);
        legal.setLineSpacing(Ui.dp(this, 4.0f), 1.0f);
        legal.setPadding(0, Ui.dp(this, 8.0f), 0, 0);
        card.addView(legal);
        this.body.addView(card, clp);

        TextView agree = Ui.button(this, getString(R.string.splash_agree), true);
        LinearLayout.LayoutParams alp = Ui.lp(-1, -2);
        alp.topMargin = Ui.dp(this, 22.0f);
        agree.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Prefs.setTermsAccepted(true);
                LogManager.s(getString(R.string.splash_terms_accepted));
                goMain();
            }
        });
        this.body.addView(agree, alp);

        TextView owner = Ui.text(this, getString(R.string.splash_owner), 11.0f, Ui.muted(), false);
        owner.setGravity(17);
        owner.setPadding(0, Ui.dp(this, 20.0f), 0, 0);
        this.body.addView(owner, Ui.lp(-1, -2));
    }

    private void goMain() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    @Override
    public void onBackPressed() {
        // The disclaimer must be accepted before the app can be used.
    }
}
