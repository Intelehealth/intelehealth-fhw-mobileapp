package org.intelehealth.app.activities.prescription.thermalprinter


import android.content.Context
import android.content.Intent
import android.text.Html
import android.text.TextUtils
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.intelehealth.app.R
import org.intelehealth.app.app.AppConstants.CONFIG_FILE_NAME
import org.intelehealth.app.ayu.visit.common.VisitUtils
import org.intelehealth.app.ayu.visit.ncd.NcdCampNotes
import org.intelehealth.app.knowledgeEngine.Node
import org.intelehealth.app.models.ClsDoctorDetails
import org.intelehealth.app.models.Patient
import org.intelehealth.app.utilities.AbhaPrescriptionFields
import org.intelehealth.app.utilities.ConfigUtils
import org.intelehealth.app.utilities.DateAndTimeUtils
import org.intelehealth.app.utilities.SpecialtyNotesProvider
import java.text.NumberFormat
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class PrintViewPrescription(
    private val context: Context,
    private val clsDoctorDetails: ClsDoctorDetails?,
    private val patient: Patient,
    private val dataModel: PrintViewPrescriptionDataModel,
    private val activityContext: AppCompatActivity,
) {

    private var mHeight: String? = null
    private var mWeight: String? = null
    private var mBMI: String? = null
    private var mBP: String? = null
    private var mPulse: String? = null
    private var mTemp: String? = null
    private var mSPO2: String? = null
    private var mResp: String? = null

    companion object {
        private val mFileName = CONFIG_FILE_NAME
        private const val TAG = "PrintViewPrescription"
    }

    fun textPrint() {
        if (clsDoctorDetails != null) {
            val htmlDocPrescription = generatePrescriptionHtml()
            Log.d(TAG, "textPrint: presckaveri1 : $htmlDocPrescription")
            val htmlDoctorDetails = getDoctorDetailsHTML()
            val intentEsc = Intent(context, TextPrintESCActivity::class.java).apply {
                putExtra("sms_prescripton", htmlDocPrescription)
                putExtra("doctorDetails", htmlDoctorDetails)
                putExtra("font-family", clsDoctorDetails.fontOfSign)
                putExtra("drSign-text", clsDoctorDetails.textOfSign)
                putExtra("signature", clsDoctorDetails.signature)

            }
            context.startActivity(intentEsc)
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.no_prescription_available),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun getPatientAge(mPatientDob: String): Int {
        val today = Calendar.getInstance()
        val dob = Calendar.getInstance()

        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH)
        val date = try {
            sdf.parse(mPatientDob)
        } catch (e: ParseException) {
            e.printStackTrace()
            null
        }
        date?.let { dob.time = it }
        return today.get(Calendar.YEAR) - dob.get(Calendar.YEAR)
    }

    private fun getDoctorDetailsHTML(): String {
        var doctrRegistartionNum = ""
        var doctorDetailStr = ""
        clsDoctorDetails?.let {
            doctrRegistartionNum = if (!it.registrationNumber.isNullOrEmpty()) {
                "Registration No: ${it.registrationNumber}"
            } else {
                ""
            }
            doctorDetailStr =
                "<br><span style=\"font-size:12pt; color:#212121;padding: 0px;\">${it.name}</span><br>" +
                        "<span style=\"font-size:12pt; color:#212121;padding: 0px;\"> ${it.qualification} ${it.specialization}</span><br>$doctrRegistartionNum"
            Log.e("precs", "htmlpresc_doctor: ${Html.fromHtml(doctorDetailStr)}")
        }
        return doctorDetailStr
    }

    private fun convertCtoF(temperature: String): String {
        val nf = NumberFormat.getInstance(Locale.ENGLISH)
        val a = temperature.toDouble()
        val b = (a * 9 / 5) + 32
        val roundOff = Math.round(b * 100.0) / 100.0
        return nf.format(roundOff)
    }

    private fun stringToWeb(input: String?): String {
        var formatted = ""
        if (!input.isNullOrEmpty()) {
            val paraOpen = "<p style=\"font-size:11pt; margin: 0px; padding: 0px;\">"
            val paraClose = "</p>"
            formatted = "$paraOpen${Node.big_bullet}${
                input.replace(
                    "\n",
                    "$paraClose$paraOpen${Node.big_bullet}"
                )
            }$paraClose"
        }
        return formatted
    }

    fun parseDateToddMMyyyy(time: String): String {
        val inputPattern = "dd-MM-yyyy"
        val outputPattern = "dd MMM yyyy"
        val inputFormat = SimpleDateFormat(inputPattern, Locale.ENGLISH)
        val outputFormat = SimpleDateFormat(outputPattern, Locale.ENGLISH)

        val date: Date?
        var str: String? = null

        try {
            date = inputFormat.parse(time)
            str = outputFormat.format(date)
        } catch (e: ParseException) {
            e.printStackTrace()
        }
        return str ?: ""
    }

    private fun adviceFromDoctor(): String {
        var adviceWeb = ""
        val medicalAdviceTextViewText = dataModel.medicalAdvice
        if (!medicalAdviceTextViewText.isNullOrEmpty()) {
            val adviceDoctor = medicalAdviceTextViewText.replace(
                "Start Audio Call with Doctor",
                "Start Audio Call with Doctor_"
            ).replace("Start WhatsApp Call with Doctor", "Start WhatsApp Call with Doctor_")

            val startIndex = adviceDoctor.indexOf("Start")
            val endIndex = adviceDoctor.lastIndexOf("Doctor_") + 9

            // Ensure indices are valid before attempting to delete
            adviceWeb = if (startIndex != -1 && endIndex > startIndex) {
                val adviceSplit = StringBuilder(adviceDoctor)
                    .delete(startIndex, endIndex)
                    .toString()
                stringToWeb(adviceSplit.replace("\n\n", "\n")).replace(Node.big_bullet, "- ")
            } else {
                stringToWeb(adviceDoctor.replace("\n\n", "\n")).replace(Node.big_bullet, "- ")
            }

            Log.d("Hyperlink", "hyper_print: $adviceWeb")
        }
        return adviceWeb
    }

    /**
     * The slip header. The ABHA lines are appended only when present, so an ordinary patient's slip is
     * unchanged rather than carrying an empty row — paper on a 58mm roll is worth more than a label.
     */
    private fun formatPatientDetails(
        heading: String,
        heading2: String,
        mPatientName: String,
        age: Int,
        mGender: String,
    ): String {
        val abhaLines = listOf(
            AbhaPrescriptionFields.line(context, R.string.label_abha_number, patient.abhaNumber),
            AbhaPrescriptionFields.line(
                context,
                R.string.label_abha_address,
                AbhaPrescriptionFields.addressForVisit(dataModel.visitUuid)
            ),
        ).filter { it.isNotEmpty() }
            .joinToString("") { "<span style=\"font-size:11pt; margin: 0px; padding: 0px;\">$it</span><br>" }

        return "<b id=\"heading_1\">$heading</b><br><b id=\"heading_2\" style=\"font-size:5pt; margin: 0px; padding: 0px; text-align: center;\">$heading2</b><br> ----------------------------------------------- <br><br><b id=\"patient_name\" style=\"font-size:12pt; margin: 0px; padding: 0px;\">$mPatientName</b><br><id=\"patient_details\" style=\"font-size:12pt; margin: 0px; padding: 0px;\">Age: $age | Gender: $mGender<br>" + abhaLines + "<br>"
    }

    // Temperature is stored in °C; shown in °F when the app is set to Fahrenheit, as on the Vitals Summary
    private fun formatVitals(): String {
        val fahrenheit = ConfigUtils(context).fahrenheit()
        val temperature = dataModel.temperature?.value
        return PrintSlipSections.vitals(
            dataModel.height?.value, dataModel.weight?.value,
            dataModel.bpSys?.value, dataModel.bpDias?.value, dataModel.pulse?.value,
            if (fahrenheit && !temperature.isNullOrBlank()) VisitUtils.convertCtoF(TAG, temperature) else temperature,
            fahrenheit, dataModel.spO2?.value, dataModel.resp?.value
        )
    }

    private fun formatDiagnostics(): String = PrintSlipSections.diagnostics(
        dataModel.bloodGlucoseRandom?.value, dataModel.bloodGlucoseFasting?.value,
        dataModel.bloodGlucosePostPrandial?.value, dataModel.hemoglobin?.value, dataModel.uricAcid?.value,
        dataModel.cholesterol?.value, dataModel.diabeteshba1c?.value
    )

    private fun formatDiagnosis(): String {
        var htmlDocument = ""
        val diagnosisWeb = stringToWebSms(dataModel.diagnosisReturned)
        if (diagnosisWeb.isNotEmpty()) {
            htmlDocument = "<b id=\"diagnosis_heading\" >* Diagnosis </b><br>$diagnosisWeb <br>"
        }
        return htmlDocument
    }

    private fun formatMedicationPlan(): String {
        var htmlDocument = ""
        val rxWeb = stringToWebSms(
            dataModel.rxReturned.trim().replace("\n\n", "\n").replace(Node.bullet, "")
        )
        if (rxWeb.isNotEmpty()) {
            htmlDocument = "<b id=\"rx_heading\" >* Medication(s) plan </b><br>$rxWeb <br>"
        }
        return htmlDocument
    }

    private fun formatPrescribedTests(): String {
        var htmlDocument = ""
        if (dataModel.testsReturned.isNotEmpty()) {
            htmlDocument =
                "<b id=\"tests_heading\" >* Recommended Investigation(s) </b>${replaceDot(dataModel.testsReturned).trim()}<br><br>"
        }
        return htmlDocument
    }

    fun replaceDot(inputString : String):String {


        val formattedText = inputString.replace("•", "<br>-")

        return formattedText
    }

    private fun generatePrescriptionHtml(): String {
        val mPatientName = patient.first_name + " " +
                (if (!TextUtils.isEmpty(patient.middle_name)) patient.middle_name else "") + " " +
                (if (!TextUtils.isEmpty(patient.last_name)) patient.last_name else "")

        val prescriptionHtml = StringBuilder()
            .append(
                formatPatientDetails(
                    dataModel.prescription1,
                    dataModel.prescription2,
                    mPatientName,
                    getPatientAge(patient.date_of_birth),
                    patient.gender
                )
            )
            .append(formatVitals())
            .append(formatDiagnostics())
            .append(formatDiagnosis())
            .append(formatMedicationPlan())
            .append(formatPrescribedTests())
            .append(formatReferredSpecialist())
            .append(formatAdviceFromDoctor())
            .append(formatFollowUpDate())
            .append(formatSpecialtyNotes())
            .toString()

        Log.d(TAG, "Generated Prescription HTML: $prescriptionHtml")
        return prescriptionHtml
    }

    private fun formatAdviceFromDoctor(): String {
        var htmlDocument = ""
        val adviceFromDr = adviceFromDoctor()
        if (adviceFromDr.isNotEmpty()) {
            htmlDocument = "<b id=\"advice_heading\">* Advice </b><br>$adviceFromDr<br>"
        }
        return htmlDocument
    }

    private fun formatFollowUpDate(): String {
        var htmlDocument = ""
        val followUpWeb = followUpWeb()
        if (followUpWeb.isNotEmpty()) {
            htmlDocument = "<b id=\"follow_up_heading\">* Follow Up Date </b><br>$followUpWeb<br>"
        }
        return htmlDocument
    }

    private fun followUpWeb(): String {
        val followUpDate = dataModel.followUpDate
        Log.d(TAG, "kzfollowUpWeb: followUpDate : $followUpDate")
        // Shared with the native Follow Up card and the Share Prescription PDF -
        // handles the plain-date, "No", and date+Time/Remark/Type obs value shapes
        // consistently (e.g. "26 Sep, 2026 Time 9:00 AM"), "NA" when there's no
        // valid follow-up date - shown here as "No", same as the shared PDF.
        val followUpDisplay = DateAndTimeUtils.formatFollowUpDisplay(followUpDate)
            .let { if (it.trim().equals("NA", ignoreCase = true)) "No" else it }
        return stringToWebSms(followUpDisplay)
    }

    private fun stringToWebSms(input: String?): String {
        var formatted = ""
        if (!input.isNullOrEmpty()) {
            val paraOpen = "<style=\"font-size:11pt; margin: 0px; padding: 0px;\">"
            val paraClose = "<br>"
            formatted = "$paraOpen- ${input.replace("\n", "$paraClose$paraOpen- ")}$paraClose"
        }
        return formatted
    }
    private fun formatSpecialtyNotes(): String {
        val notes = SpecialtyNotesProvider.getNotesFor(context, clsDoctorDetails?.specialization)
        // NCD visit with a saved camp result: its message goes below the speciality notes
        val ncdCampNotes = NcdCampNotes.forVisit(context, dataModel.visitUuid)
        if (notes.isNullOrEmpty() && ncdCampNotes == null) return ""
        var notesWeb = if (notes.isNullOrEmpty()) "" else stringToWebSms(notes.joinToString("\n"))
        if (ncdCampNotes != null) {
            if (notesWeb.isNotEmpty()) notesWeb += "<br>"
            notesWeb += "<b>${ncdCampNotes.title}</b><br>${ncdCampNotes.intro}<br>${stringToWebSms(ncdCampNotes.points.joinToString("\n"))}"
        }
        return "<b id=\"notes_precautions_heading\">* Notes & Precautions </b><br>$notesWeb<br>"
    }

    private fun formatReferredSpecialist(): String {
        var htmlDocument = ""
        if (dataModel.referredSpecialist.isNotEmpty()) {
            htmlDocument =
                "<b id=\"referred_specialist_heading\" >* Referred Specialist </b>${replaceDot(dataModel.referredSpecialist)}<br><br>"
        }
        return htmlDocument
    }
}
