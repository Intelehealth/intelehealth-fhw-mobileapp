package org.intelehealth.app.activities.patientDetailActivity;

import android.content.Context;
import android.graphics.Paint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.intelehealth.app.R;

/** Asks whether a camp-eligible patient's new visit is the camp visit, in place of the Normal/NCD pop-up. */
final class CampVisitDialog {

    interface Listener {
        void onVisitSelected(boolean isCampVisit);
    }

    private CampVisitDialog() {
    }

    static AlertDialog show(Context context, Listener listener) {
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_camp_visit, null);
        AlertDialog dialog = new MaterialAlertDialogBuilder(context).setView(view).create();
        dialog.getWindow().setBackgroundDrawableResource(R.drawable.ui2_rounded_corners_dialog_bg);
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
        int width = context.getResources().getDimensionPixelSize(R.dimen.internet_dialog_width);
        dialog.getWindow().setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);

        TextView cancel = view.findViewById(R.id.tv_cancel);
        cancel.setPaintFlags(cancel.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        cancel.setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.iv_close).setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.btn_camp_visit).setOnClickListener(v -> select(dialog, listener, true));
        view.findViewById(R.id.btn_normal_visit).setOnClickListener(v -> select(dialog, listener, false));
        dialog.show();
        return dialog;
    }

    // A quick double tap must not open the consent twice
    private static void select(AlertDialog dialog, Listener listener, boolean isCampVisit) {
        if (!dialog.isShowing()) return;
        dialog.dismiss();
        listener.onVisitSelected(isCampVisit);
    }
}
