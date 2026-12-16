package org.intelehealth.app.activities.patientDetailActivity;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.intelehealth.app.R;

/** Asks whether a new visit is a Normal visit or an NCD visit, before the consent screens. */
final class VisitTypeDialog {

    interface Listener {
        void onVisitTypeSelected(boolean isNcdVisit);
    }

    private VisitTypeDialog() {
    }

    static AlertDialog show(Context context, Listener listener) {
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_visit_type, null);
        AlertDialog dialog = new MaterialAlertDialogBuilder(context).setView(view).create();
        dialog.getWindow().setBackgroundDrawableResource(R.drawable.ui2_rounded_corners_dialog_bg);
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
        int width = context.getResources().getDimensionPixelSize(R.dimen.internet_dialog_width);
        dialog.getWindow().setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);

        view.findViewById(R.id.btn_normal_visit).setOnClickListener(v -> select(dialog, listener, false));
        view.findViewById(R.id.btn_ncd_visit).setOnClickListener(v -> select(dialog, listener, true));
        dialog.show();
        return dialog;
    }

    // A quick double tap must not open the consent twice
    private static void select(AlertDialog dialog, Listener listener, boolean isNcdVisit) {
        if (!dialog.isShowing()) return;
        dialog.dismiss();
        listener.onVisitTypeSelected(isNcdVisit);
    }
}
