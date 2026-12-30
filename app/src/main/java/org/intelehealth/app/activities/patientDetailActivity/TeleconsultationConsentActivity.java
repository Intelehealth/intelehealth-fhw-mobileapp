package org.intelehealth.app.activities.patientDetailActivity;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.LocaleList;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.View;
import android.webkit.WebView;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import org.intelehealth.app.BuildConfig;
import org.intelehealth.app.R;
import org.intelehealth.app.activities.onboarding.GenericWebViewClient;
import org.intelehealth.app.ayu.visit.VisitCreationActivity;
import org.intelehealth.app.ayu.visit.model.CommonVisitData;
import org.intelehealth.app.ayu.visit.ncd.NcdEligibilityRules;
import org.intelehealth.app.database.dao.PatientsDAO;
import org.intelehealth.app.models.dto.PatientDTO;
import org.intelehealth.app.shared.BaseActivity;
import org.intelehealth.app.utilities.ConfigUtils;
import org.intelehealth.app.utilities.DateAndTimeUtils;
import org.intelehealth.app.utilities.DialogUtils;
import org.intelehealth.app.utilities.FlavorKeys;
import org.intelehealth.app.utilities.SessionManager;
import org.intelehealth.app.utilities.WebViewStatus;
import org.intelehealth.config.room.entity.FeatureActiveStatus;

import java.util.Locale;

public class TeleconsultationConsentActivity extends BaseActivity implements WebViewStatus {
    private static final String TAG = "TeleconsultationConsentActivity";
    // True when the HW chose NCD visit on Patient Details; a Normal visit never gets the NCD consent
    public static final String EXTRA_NCD_VISIT = "ncdVisit";

    SessionManager sessionManager = null;
    private AlertDialog loadingDialog;
    private CommonVisitData mCommonVisitData;
    // NCD screening switched on in the admin config; off until the saved config says otherwise
    private boolean mNcdEnabled;

    @Override
    protected void onFeatureActiveStatusLoaded(FeatureActiveStatus activeStatus) {
        super.onFeatureActiveStatusLoaded(activeStatus);
        mNcdEnabled = activeStatus.getActiveStatusNcd();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_teleconsultation_consent);
        sessionManager = new SessionManager(TeleconsultationConsentActivity.this);

        mCommonVisitData = getIntent().getExtras().getParcelable("CommonVisitData");

        String consentText = "";
        if (BuildConfig.FLAVOR_client == FlavorKeys.NAS) {
            consentText = new ConfigUtils(this).getTeleconsultationConsentTextForWebrtcRecording(sessionManager.getAppLanguage());
        }else{
            consentText = new ConfigUtils(this).getTeleconsultationConsentText(sessionManager.getAppLanguage());
        }
            WebView consentWebView = findViewById(R.id.content_tv);

        loadingDialog = new DialogUtils().showCommonLoadingDialog(
                this,
                getString(R.string.loading),
                getString(R.string.please_wait)
        );

        String text;
        text = "<html><body style='color:black;font-size: 0.8em;' >"; //style='text-align:justify;text-justify: inter-word;'
        text += consentText;
        text += "</body></html>";
        consentWebView.setWebViewClient(new GenericWebViewClient(this));
        consentWebView.loadDataWithBaseURL(null, text, "text/html", "utf-8", null);
        // changing status bar color
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            getWindow().setStatusBarColor(Color.WHITE);
        }

        ImageView ivBack = findViewById(R.id.iv_back_arrow_terms);
        ivBack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });


    }

    public void declineConsent(View view) {
        // setResult(AppConstants.TELECONSULTATION_CONSENT_DECLINE);
        finish();
    }

    public void acceptConsent(View view) {
        //setResult(AppConstants.TELECONSULTATION_CONSENT_ACCEPT);
        // In an NCD visit, patients aged 30+ get the NCD screening consent before the visit, when NCD is switched on
        Class<?> next = isNcdConsentNeeded() ? NcdConsentActivity.class : VisitCreationActivity.class;
        Intent intent = new Intent(TeleconsultationConsentActivity.this, next);
        mCommonVisitData.setIntentTag("new");
        intent.putExtra("CommonVisitData", mCommonVisitData);
        intent.putExtra(VisitCreationActivity.EXTRA_CAMP_SCREENING_VISIT_UUID,
                getIntent().getStringExtra(VisitCreationActivity.EXTRA_CAMP_SCREENING_VISIT_UUID));
        startActivity(intent);
        finish();
    }

    private boolean isNcdConsentNeeded() {
        if (BuildConfig.FLAVOR_client != FlavorKeys.NAS || !mNcdEnabled) return false;

        // Normal visit: no NCD consent, so no NCD encounter or answers are saved
        if (!getIntent().getBooleanExtra(EXTRA_NCD_VISIT, false)) return false;

        // NCD visit: the consent is asked only for patients aged 30+; no date of birth means no consent
        PatientDTO patient = PatientsDAO.getPatientDetailsByPatientUUID(mCommonVisitData.getPatientUuid());
        if (patient == null || TextUtils.isEmpty(patient.getDateofbirth())) return false;
        return NcdEligibilityRules.isScreeningAge(DateAndTimeUtils.getFloat_Age_Year_Month(patient.getDateofbirth()));
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(setLocale(newBase));
    }

    public Context setLocale(Context context) {
        SessionManager sessionManager1 = new SessionManager(context);
        String appLanguage = sessionManager1.getAppLanguage();
        Resources res = context.getResources();
        Configuration conf = res.getConfiguration();
        Locale locale = new Locale(appLanguage);
        Locale.setDefault(locale);
        conf.setLocale(locale);
        context.createConfigurationContext(conf);
        DisplayMetrics dm = res.getDisplayMetrics();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            conf.setLocales(new LocaleList(locale));
        } else {
            conf.locale = locale;
        }
        res.updateConfiguration(conf, dm);
        return context;
    }

    @Override
    public void onPageStarted() {
        loadingDialog.show();
    }

    @Override
    public void onPageFinish() {
        loadingDialog.dismiss();
    }

    @Override
    public void onPageError(@NonNull String error) {
        loadingDialog.dismiss();
    }
}