package org.intelehealth.app.utilities;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.drawable.Drawable;
import android.text.InputFilter;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.flexbox.FlexDirection;
import com.google.android.flexbox.FlexboxLayoutManager;
import com.google.android.flexbox.JustifyContent;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.intelehealth.app.R;
import org.intelehealth.app.adapter.ImagePickerListAdapter;
import org.intelehealth.app.app.IntelehealthApplication;
import org.intelehealth.app.ayu.visit.model.ReasonData;
import org.intelehealth.app.ayu.visit.reason.adapter.SelectedChipsPreviewGridAdapter;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class DialogUtils {
    public interface CustomDialogListener {
        public static final int POSITIVE_CLICK = 0;
        public static final int NEGATIVE_CLICK = 1;
        public static final int CANCELLED = 2;

        public void onDialogActionDone(int action);
    }

    public interface ImagePickerDialogListener {
        public static final int CAMERA = 0;
        public static final int GALLERY = 1;
        public static final int CANCELLED = 2;

        public void onActionDone(int action);
    }

    public interface DocumentTypeImagePickerListener {
        void onTakePhoto(String documentType);

        void onChooseGallery(String documentType);
    }

    public void showOkDialog(Context context, String title, String message, String ok) {
        MaterialAlertDialogBuilder alertDialog = new MaterialAlertDialogBuilder(context);

        //AlertDialog alertDialog = new AlertDialog.Builder(context,R.style.AlertDialogStyle).create();
        alertDialog.setTitle(title);
        alertDialog.setMessage(message);
        alertDialog.setPositiveButton(ok,
                new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {

                        dialog.dismiss();
                    }
                });
        AlertDialog dialog = alertDialog.show();
        Button positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        positiveButton.setTextColor(ContextCompat.getColor(context,R.color.colorPrimaryDark));
        //alertDialog.getButton(AlertDialog.BUTTON_POSITIVE).setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        IntelehealthApplication.setAlertDialogCustomTheme(context, dialog);
    }

    public void showerrorDialog(Context context, String title, String message, String ok) {
        //AlertDialog alertDialog = new AlertDialog.Builder(context,R.style.AlertDialogStyle).create();
        MaterialAlertDialogBuilder alertDialog = new MaterialAlertDialogBuilder(context);
        alertDialog.setTitle(title);
        alertDialog.setMessage(message);
        alertDialog.setPositiveButton(ok,
                new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {

                        dialog.dismiss();
                    }
                });
        AlertDialog dialog = alertDialog.show();
        Button positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        positiveButton.setTextColor(ContextCompat.getColor(context,R.color.colorPrimaryDark));
        //alertDialog.getButton(AlertDialog.BUTTON_POSITIVE).setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        IntelehealthApplication.setAlertDialogCustomTheme(context, dialog);
    }

    public static void patientRegistrationDialog(Context context, Drawable drawable, String title,
                                                 String subTitle, String positiveBtnTxt, String negativeBtnTxt,
                                                 CustomDialogListener customDialogListener) {

        MaterialAlertDialogBuilder alertdialogBuilder = new MaterialAlertDialogBuilder(context);
        final LayoutInflater inflater = LayoutInflater.from(context);
        View convertView = inflater.inflate(R.layout.dialog_patient_registration, null);
        alertdialogBuilder.setView(convertView);
        ImageView icon = convertView.findViewById(R.id.dialog_icon);
        TextView dialog_title = convertView.findViewById(R.id.dialog_title);
        TextView dialog_subtitle = convertView.findViewById(R.id.dialog_subtitle);
        Button positive_btn = convertView.findViewById(R.id.positive_btn);
        Button negative_btn = convertView.findViewById(R.id.negative_btn);

        icon.setImageDrawable(drawable);
       /* dialog_title.setText("Close patient registration?");
        dialog_subtitle.setText("Are you sure you want to close the patient registration?");
        positive_btn.setText("No");
        negative_btn.setText("Yes");*/

        dialog_title.setText(title);
        dialog_subtitle.setText(subTitle);
        positive_btn.setText(positiveBtnTxt);
        negative_btn.setText(negativeBtnTxt);


        AlertDialog alertDialog = alertdialogBuilder.create();
        alertDialog.getWindow().setBackgroundDrawableResource(R.drawable.ui2_rounded_corners_dialog_bg); // show rounded corner for the dialog
        alertDialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);   // dim backgroun
        int width = context.getResources().getDimensionPixelSize(R.dimen.internet_dialog_width);    // set width to your dialog.
        alertDialog.getWindow().setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);

        negative_btn.setOnClickListener(v -> {
            alertDialog.dismiss();
            customDialogListener.onDialogActionDone(CustomDialogListener.NEGATIVE_CLICK);
        });

        positive_btn.setOnClickListener(v -> {
            alertDialog.dismiss();
            customDialogListener.onDialogActionDone(CustomDialogListener.POSITIVE_CLICK);
        });

        alertDialog.show();
    }

    public void showCommonDialog(Context context, int iconResource, String title, String message, boolean isSingleButton, String positiveBtnText, String negativeBtnText, CustomDialogListener customDialogListener) {
        MaterialAlertDialogBuilder alertdialogBuilder = new MaterialAlertDialogBuilder(context);
        final LayoutInflater inflater = LayoutInflater.from(context);
        View convertView = inflater.inflate(R.layout.dialog_common_message, null);
        alertdialogBuilder.setView(convertView);
        ImageView icon = convertView.findViewById(R.id.dialog_icon);
        TextView dialog_title = convertView.findViewById(R.id.dialog_title);
        TextView dialog_subtitle = convertView.findViewById(R.id.dialog_subtitle);
        Button positive_btn = convertView.findViewById(R.id.positive_btn);
        Button negative_btn = convertView.findViewById(R.id.negative_btn);

        if (iconResource == 0) icon.setVisibility(GONE);
        if (message == null || message.equalsIgnoreCase(""))
            dialog_subtitle.setVisibility(GONE);
        icon.setImageResource(iconResource);
        dialog_title.setText(title);
        dialog_subtitle.setText(message);
        positive_btn.setText(positiveBtnText);
        negative_btn.setText(negativeBtnText);

        if (isSingleButton) {
            negative_btn.setVisibility(GONE);
        }

        AlertDialog alertDialog = alertdialogBuilder.create();
        alertDialog.getWindow().setBackgroundDrawableResource(R.drawable.ui2_rounded_corners_dialog_bg); // show rounded corner for the dialog
        alertDialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);   // dim backgroun
        int width = context.getResources().getDimensionPixelSize(R.dimen.internet_dialog_width);    // set width to your dialog.
        alertDialog.getWindow().setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);

        negative_btn.setOnClickListener(v -> {
            alertDialog.dismiss();
            customDialogListener.onDialogActionDone(CustomDialogListener.NEGATIVE_CLICK);
        });

        positive_btn.setOnClickListener(v -> {
            alertDialog.dismiss();
            customDialogListener.onDialogActionDone(CustomDialogListener.POSITIVE_CLICK);
        });

        alertDialog.show();
    }

    public void showCommonDialogWithChipsGrid(Context context, ArrayList<ReasonData> selectedData, int iconResource, String title, String message, boolean isSingleButton, String positiveBtnText, String negativeBtnText, CustomDialogListener customDialogListener) {
        MaterialAlertDialogBuilder alertdialogBuilder = new MaterialAlertDialogBuilder(context);
        final LayoutInflater inflater = LayoutInflater.from(context);
        View convertView = inflater.inflate(R.layout.dialog_common_message_with_chips_grid, null);
        alertdialogBuilder.setView(convertView);
        ImageView icon = convertView.findViewById(R.id.dialog_icon);
        TextView dialog_title = convertView.findViewById(R.id.dialog_title);
        TextView dialog_subtitle = convertView.findViewById(R.id.dialog_subtitle);
        Button positive_btn = convertView.findViewById(R.id.positive_btn);
        Button negative_btn = convertView.findViewById(R.id.negative_btn);
        RecyclerView recyclerView = convertView.findViewById(R.id.rcv_selected_container);

        icon.setImageResource(iconResource);
        dialog_title.setText(title);
        dialog_subtitle.setText(message);
        positive_btn.setText(positiveBtnText);
        negative_btn.setText(negativeBtnText);

        if (isSingleButton) {
            negative_btn.setVisibility(GONE);
        }

        AlertDialog alertDialog = alertdialogBuilder.create();
        alertDialog.getWindow().setBackgroundDrawableResource(R.drawable.ui2_rounded_corners_dialog_bg); // show rounded corner for the dialog
        alertDialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);   // dim backgroun
        int width = context.getResources().getDimensionPixelSize(R.dimen.internet_dialog_width);    // set width to your dialog.
        alertDialog.getWindow().setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);

        negative_btn.setOnClickListener(v -> {
            alertDialog.dismiss();
            customDialogListener.onDialogActionDone(CustomDialogListener.NEGATIVE_CLICK);
        });

        positive_btn.setOnClickListener(v -> {
            alertDialog.dismiss();
            customDialogListener.onDialogActionDone(CustomDialogListener.POSITIVE_CLICK);
        });

        FlexboxLayoutManager layoutManager = new FlexboxLayoutManager(context);
        layoutManager.setFlexDirection(FlexDirection.ROW);
        layoutManager.setJustifyContent(JustifyContent.FLEX_START);

        recyclerView.setLayoutManager(layoutManager);
        SelectedChipsPreviewGridAdapter selectedChipsPreviewGridAdapter = new SelectedChipsPreviewGridAdapter(recyclerView, context, selectedData, null);
        recyclerView.setAdapter(selectedChipsPreviewGridAdapter);

        alertDialog.show();
    }

    public MaterialAlertDialogBuilder showErrorDialogWithTryAgainButton(Context context, Drawable drawable, String title, String message, String buttonText) {
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(context);
        final LayoutInflater inflater = LayoutInflater.from(context);
        View dialogView = inflater.inflate(R.layout.dialog_error_and_button, null);
        builder.setView(dialogView);

        ImageView dialogIcon = dialogView.findViewById(R.id.dialog_icon);
        TextView tvTitle = dialogView.findViewById(R.id.dialog_title);
        TextView tvSubtitle = dialogView.findViewById(R.id.dialog_subtitle);
        Button tryAgainButton = dialogView.findViewById(R.id.positive_btn);

        dialogIcon.setImageDrawable(drawable);
        tvTitle.setText(title);
        tvSubtitle.setText(message);
        tryAgainButton.setText(buttonText);

        return builder;
    }

    public AlertDialog showCommonLoadingDialog(Context context, String title, String message) {
        MaterialAlertDialogBuilder alertdialogBuilder = new MaterialAlertDialogBuilder(context);
        final LayoutInflater inflater = LayoutInflater.from(context);
        View convertView = inflater.inflate(R.layout.dialog_common_loading_message, null);
        alertdialogBuilder.setView(convertView);
        TextView dialog_title = convertView.findViewById(R.id.dialog_title);
        TextView dialog_subtitle = convertView.findViewById(R.id.dialog_subtitle);
        dialog_title.setText(title);
        dialog_subtitle.setText(message);
        AlertDialog alertDialog = alertdialogBuilder.create();
        alertDialog.getWindow().setBackgroundDrawableResource(R.drawable.ui2_rounded_corners_dialog_bg); // show rounded corner for the dialog
        alertDialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);   // dim backgroun
        int width = context.getResources().getDimensionPixelSize(R.dimen.internet_dialog_width);    // set width to your dialog.
        alertDialog.getWindow().setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);


        alertDialog.show();
        return alertDialog;
    }

    public static AlertDialog showCommonImagePickerDialog(Context context, String title, ImagePickerDialogListener imagePickerDialogListener) {
        List<String> displaySelection = new ArrayList<>();
        String[] options = {context.getString(R.string.take_photo), context.getString(R.string.choose_from_gallery), context.getString(R.string.cancel)};
        displaySelection = Arrays.asList(options);
        MaterialAlertDialogBuilder alertDialogBuilder = new MaterialAlertDialogBuilder(context);
        View convertView = View.inflate(context, R.layout.image_picker_dialog, null);
        alertDialogBuilder.setView(convertView);

        RecyclerView recyclerView = convertView.findViewById(R.id.rcvDialogImagePicker);
        TextView titleView = convertView.findViewById(R.id.tvTitleDialogImagePicker);
        titleView.setText(title);
        recyclerView.setLayoutManager(new LinearLayoutManager(context, RecyclerView.VERTICAL, false));
        ImagePickerListAdapter dialogListAdapter = new ImagePickerListAdapter(recyclerView, context, displaySelection, new ImagePickerDialogListener() {
            @Override
            public void onActionDone(int action) {
                imagePickerDialogListener.onActionDone(action);
            }
        });
        recyclerView.setAdapter(dialogListAdapter);
        AlertDialog alertDialog = alertDialogBuilder.show();
        alertDialog.getWindow().setBackgroundDrawableResource(R.drawable.popup_menu_background);
        return alertDialog;
    }

    /**
     * Shows a single dialog to pick the additional document's type (Previous Prescription,
     * Old Test Reports, Old Medicine, or a custom "Other" type entered inline) and then
     * take a photo or choose an image from the gallery, all without leaving the dialog.
     */
    public static AlertDialog showDocumentTypeAndImagePickerDialog(Context context, DocumentTypeImagePickerListener documentTypeImagePickerListener) {
        MaterialAlertDialogBuilder alertDialogBuilder = new MaterialAlertDialogBuilder(context);
        View convertView = View.inflate(context, R.layout.dialog_document_type_and_image_picker, null);
        alertDialogBuilder.setView(convertView);

        RadioGroup radioGroup = convertView.findViewById(R.id.rgDocumentType);
        TextInputLayout tilOtherDocType = convertView.findViewById(R.id.tilOtherDocType);
        TextInputEditText etOtherDocType = convertView.findViewById(R.id.etOtherDocType);
        View btnTakePhoto = convertView.findViewById(R.id.btnTakePhotoDocType);
        View btnChooseGallery = convertView.findViewById(R.id.btnChooseGalleryDocType);

        radioGroup.setOnCheckedChangeListener((group, checkedId) -> {
            tilOtherDocType.setVisibility(checkedId == R.id.rbOther ? View.VISIBLE : View.GONE);
            tilOtherDocType.setError(null);
        });

        AlertDialog alertDialog = alertDialogBuilder.show();
        alertDialog.getWindow().setBackgroundDrawableResource(R.drawable.popup_menu_background);

        View.OnClickListener actionClickListener = clickedView -> {
            int checkedId = radioGroup.getCheckedRadioButtonId();
            if (checkedId == -1) {
                Toast.makeText(context, R.string.doc_type_selection_required, Toast.LENGTH_SHORT).show();
                return;
            }

            String documentType;
            if (checkedId == R.id.rbOther) {
                documentType = etOtherDocType.getText() == null ? "" : etOtherDocType.getText().toString().trim();
                if (documentType.isEmpty()) {
                    tilOtherDocType.setError(context.getString(R.string.doc_type_other_input_error));
                    return;
                }
            } else {
                documentType = ((RadioButton) convertView.findViewById(checkedId)).getText().toString();
            }

            alertDialog.dismiss();
            if (clickedView.getId() == R.id.btnTakePhotoDocType) {
                documentTypeImagePickerListener.onTakePhoto(documentType);
            } else {
                documentTypeImagePickerListener.onChooseGallery(documentType);
            }
        };

        btnTakePhoto.setOnClickListener(actionClickListener);
        btnChooseGallery.setOnClickListener(actionClickListener);

        return alertDialog;
    }

    /**
     * Asks the user for an optional free-text label for an image that was just captured
     * (camera or gallery). Shows a preview of the image; "Skip" returns an empty label.
     * The dialog can't be dismissed by tapping outside, so the listener is always called once.
     */
    public static AlertDialog showImageLabelInputDialog(Context context, String imagePath, ImageLabelInputListener listener) {
        MaterialAlertDialogBuilder alertDialogBuilder = new MaterialAlertDialogBuilder(context);
        View convertView = View.inflate(context, R.layout.dialog_image_label_input, null);
        alertDialogBuilder.setView(convertView);
        alertDialogBuilder.setCancelable(false);

        ImageView preview = convertView.findViewById(R.id.ivImageLabelPreview);
        TextInputEditText etLabel = convertView.findViewById(R.id.etImageLabel);
        View btnSave = convertView.findViewById(R.id.btnImageLabelSave);
        View btnSkip = convertView.findViewById(R.id.btnImageLabelSkip);
        // Character filter runs before the length limit, so stripped characters don't use up the 50
        etLabel.setFilters(new InputFilter[]{PhysicalExamImageLabel.USER_LABEL_INPUT_FILTER,
                new InputFilter.LengthFilter(PhysicalExamImageLabel.MAX_USER_LABEL_LENGTH)});

        if (imagePath != null) {
            Glide.with(context)
                    .load(new File(imagePath))
                    .skipMemoryCache(true)
                    .diskCacheStrategy(DiskCacheStrategy.NONE)
                    .into(preview);
        }

        AlertDialog alertDialog = alertDialogBuilder.show();
        alertDialog.getWindow().setBackgroundDrawableResource(R.drawable.popup_menu_background);

        btnSave.setOnClickListener(v -> {
            String label = etLabel.getText() == null ? "" : etLabel.getText().toString().trim();
            alertDialog.dismiss();
            listener.onLabelEntered(label);
        });
        btnSkip.setOnClickListener(v -> {
            alertDialog.dismiss();
            listener.onLabelEntered("");
        });
        etLabel.setOnEditorActionListener((v, actionId, event) -> {
            btnSave.performClick();
            return true;
        });

        return alertDialog;
    }

    public interface ImageLabelInputListener {
        /**
         * @param label trimmed user text, or "" if the user skipped
         */
        void onLabelEntered(String label);
    }

    public void triggerEndAppointmentConfirmationDialog(Context activityContext, CustomDialogListener customDialogListener) {
        showCommonDialog(
                activityContext,
                R.drawable.dialog_close_visit_icon,
                activityContext.getResources().getString(R.string.confirm_cancel_appointment),
                activityContext.getResources().getString(R.string.confirm_cancel_appointment_message),
                false,
                activityContext.getResources().getString(R.string.confirm),
                activityContext.getResources().getString(R.string.cancel),
                customDialogListener
        );
    }
    public static void showPrintingDialog(Context context) {
        AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setMessage(R.string.printing)
                .setPositiveButton(R.string.ok, (dialog1, which) -> {
                    if (context instanceof Activity) {
                        ((Activity) context).finish();
                    }
                })
                .setCancelable(false)
                .create(); // Create the dialog but don't show it yet

        dialog.setOnShowListener(d -> {
            AlertDialog alertDialog = (AlertDialog) d;
            // Setting the color of the positive button
            alertDialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(
                    context.getResources().getColor(R.color.colorPrimary, context.getTheme())
            );
            // Customizing the dialog theme
            IntelehealthApplication.setAlertDialogCustomTheme((Activity) context, alertDialog);
        });

        dialog.show(); // Now show the dialog
    }

    public static void showToast(Context context, int messageResId) {
        Toast.makeText(context, context.getString(messageResId), Toast.LENGTH_SHORT).show();
    }
    public static void showPrescriptionPDFShareDialog(Context context, Drawable drawable, String title,
                                                 String subTitle, String positiveBtnTxt, String negativeBtnTxt,boolean showNegativeButtonEnabled,
                                                 CustomDialogListener customDialogListener) {

        MaterialAlertDialogBuilder alertdialogBuilder = new MaterialAlertDialogBuilder(context);
        final LayoutInflater inflater = LayoutInflater.from(context);
        View convertView = inflater.inflate(R.layout.dialog_patient_registration, null);
        alertdialogBuilder.setView(convertView);
        ImageView icon = convertView.findViewById(R.id.dialog_icon);
        TextView dialog_title = convertView.findViewById(R.id.dialog_title);
        TextView dialog_subtitle = convertView.findViewById(R.id.dialog_subtitle);
        Button positive_btn = convertView.findViewById(R.id.positive_btn);
        Button negative_btn = convertView.findViewById(R.id.negative_btn);

        icon.setImageDrawable(drawable);
        if(showNegativeButtonEnabled){
            negative_btn.setVisibility(VISIBLE);
            negative_btn.setText(negativeBtnTxt);
        }else{
            negative_btn.setVisibility(GONE);
            negative_btn.setText(negativeBtnTxt);
        }
       /* dialog_title.setText("Close patient registration?");
        dialog_subtitle.setText("Are you sure you want to close the patient registration?");
        positive_btn.setText("No");
        negative_btn.setText("Yes");*/

        dialog_title.setText(title);
        dialog_subtitle.setText(subTitle);
        positive_btn.setText(positiveBtnTxt);


        AlertDialog alertDialog = alertdialogBuilder.create();
        alertDialog.getWindow().setBackgroundDrawableResource(R.drawable.ui2_rounded_corners_dialog_bg); // show rounded corner for the dialog
        alertDialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);   // dim backgroun
        int width = context.getResources().getDimensionPixelSize(R.dimen.internet_dialog_width);    // set width to your dialog.
        alertDialog.getWindow().setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);

        negative_btn.setOnClickListener(v -> {
            alertDialog.dismiss();
            customDialogListener.onDialogActionDone(CustomDialogListener.NEGATIVE_CLICK);
        });

        positive_btn.setOnClickListener(v -> {
            alertDialog.dismiss();
            customDialogListener.onDialogActionDone(CustomDialogListener.POSITIVE_CLICK);
        });

        alertDialog.show();
    }
}
