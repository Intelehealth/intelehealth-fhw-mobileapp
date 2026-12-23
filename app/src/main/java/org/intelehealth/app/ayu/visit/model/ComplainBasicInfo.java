package org.intelehealth.app.ayu.visit.model;

import android.os.Parcel;
import android.os.Parcelable;

public class ComplainBasicInfo implements Parcelable {
    private int optionSize;
    private String complainName;
    private String complainNameByLocale;
    private boolean isAssociateSymptom;
    private boolean isPhysicalExam;
    private boolean isPatientHistory;
    // Fix for question numbers not matching the protocol index (e.g. Abdominal distention, Heartburn).
    // The protocol's question number for the Associated symptoms question that is moved out of this
    // complaint into the common section, so the question counter can skip it; 0 when there is none to
    // account for, which keeps the counter as it was.
    private int associateSymptomsQuestionNumber;
    // Fix for question numbers not matching the protocol index: true when the Associated symptoms
    // section is shown inside this complaint, at its protocol position, instead of at the end. It is then
    // one of the listed questions, so its number is not skipped.
    private boolean associateSymptomsShownInline;

    public ComplainBasicInfo() {
    }

    protected ComplainBasicInfo(Parcel in) {
        optionSize = in.readInt();
        complainName = in.readString();
        isAssociateSymptom = in.readByte() != 0;
        isPhysicalExam = in.readByte() != 0;
        isPatientHistory = in.readByte() != 0;
        isFamilyHistory = in.readByte() != 0;
        associateSymptomsQuestionNumber = in.readInt();
        associateSymptomsShownInline = in.readByte() != 0;
    }

    public static final Creator<ComplainBasicInfo> CREATOR = new Creator<ComplainBasicInfo>() {
        @Override
        public ComplainBasicInfo createFromParcel(Parcel in) {
            return new ComplainBasicInfo(in);
        }

        @Override
        public ComplainBasicInfo[] newArray(int size) {
            return new ComplainBasicInfo[size];
        }
    };

    public int getOptionSize() {
        return optionSize;
    }

    public void setOptionSize(int optionSize) {
        this.optionSize = optionSize;
    }

    public String getComplainName() {
        return complainName;
    }

    public void setComplainName(String complainName) {
        this.complainName = complainName;
    }

    public boolean isAssociateSymptom() {
        return isAssociateSymptom;
    }

    public void setAssociateSymptom(boolean associateSymptom) {
        isAssociateSymptom = associateSymptom;
    }

    public boolean isPhysicalExam() {
        return isPhysicalExam;
    }

    public void setPhysicalExam(boolean physicalExam) {
        isPhysicalExam = physicalExam;
    }

    public boolean isPatientHistory() {
        return isPatientHistory;
    }

    public void setPatientHistory(boolean patientHistory) {
        isPatientHistory = patientHistory;
    }

    public boolean isFamilyHistory() {
        return isFamilyHistory;
    }

    public void setFamilyHistory(boolean familyHistory) {
        isFamilyHistory = familyHistory;
    }

    private boolean isFamilyHistory;


    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel parcel, int i) {
        parcel.writeInt(optionSize);
        parcel.writeString(complainName);
        parcel.writeByte((byte) (isAssociateSymptom ? 1 : 0));
        parcel.writeByte((byte) (isPhysicalExam ? 1 : 0));
        parcel.writeByte((byte) (isPatientHistory ? 1 : 0));
        parcel.writeByte((byte) (isFamilyHistory ? 1 : 0));
        parcel.writeInt(associateSymptomsQuestionNumber);
        parcel.writeByte((byte) (associateSymptomsShownInline ? 1 : 0));
    }

    public boolean isAssociateSymptomsShownInline() {
        return associateSymptomsShownInline;
    }

    public void setAssociateSymptomsShownInline(boolean associateSymptomsShownInline) {
        this.associateSymptomsShownInline = associateSymptomsShownInline;
    }

    public int getAssociateSymptomsQuestionNumber() {
        return associateSymptomsQuestionNumber;
    }

    public void setAssociateSymptomsQuestionNumber(int associateSymptomsQuestionNumber) {
        this.associateSymptomsQuestionNumber = associateSymptomsQuestionNumber;
    }

    /**
     * @param position 1-based position of a question among this complaint's displayed questions
     * @return the question number to show, skipping the number of the Associated symptoms question
     * that the protocol placed before it, when that section is shown at the end instead of in its place
     */
    public int getQuestionNumber(int position) {
        if (associateSymptomsShownInline) return position;
        if (associateSymptomsQuestionNumber > 0 && position >= associateSymptomsQuestionNumber) return position + 1;
        return position;
    }

    /**
     * @return the number of questions to show as the total, which counts the Associated symptoms
     * question when the protocol placed it before another of this complaint's questions
     */
    public int getQuestionCount() {
        if (associateSymptomsQuestionNumber > 0 && associateSymptomsQuestionNumber <= optionSize) return optionSize + 1;
        return optionSize;
    }

    public String getComplainNameByLocale() {
        return complainNameByLocale;
    }

    public void setComplainNameByLocale(String complainNameByLocale) {
        this.complainNameByLocale = complainNameByLocale;
    }
}
