package org.intelehealth.app.ayu.visit.ncd;

import java.util.ArrayList;
import java.util.List;

/**
 * Which DM/HTN screening protocols the NCD result leaves at Visit reason (no Android code, so it is unit tested).
 * Skipped ones are hidden; the others stay for the health worker to choose. Rules signed off by the PO.
 */
public final class NcdScreeningPlan {

    // Protocol (file) names in engines/
    public static final String DM_SCREENING = "Screening for Diabetes";
    public static final String HTN_SCREENING = "Screening for Hypertension";
    // NCD: the visit's complaint protocol for an eligible patient with a CBAC score of 4 or less
    public static final String NO_COMPLAINTS = "NCD - No complaints";

    public enum SkipReason { CONSENT_DECLINED, URGENT, NOT_ELIGIBLE, KNOWN_DM, KNOWN_HTN, LOW_CBAC_SCORE, NCD_SWITCHED_OFF, BELOW_SCREENING_AGE, NORMAL_VISIT }

    private final SkipReason dmSkipReason; // null when DM screening is offered
    private final SkipReason htnSkipReason; // null when HTN screening is offered
    private final boolean lowCbacScore; // NCD: eligible, CBAC done with a score of 4 or less

    private NcdScreeningPlan(SkipReason dmSkipReason, SkipReason htnSkipReason) {
        this(dmSkipReason, htnSkipReason, false);
    }

    private NcdScreeningPlan(SkipReason dmSkipReason, SkipReason htnSkipReason, boolean lowCbacScore) {
        this.dmSkipReason = dmSkipReason;
        this.htnSkipReason = htnSkipReason;
        this.lowCbacScore = lowCbacScore;
    }

    public static NcdScreeningPlan consentDeclined() {
        return new NcdScreeningPlan(SkipReason.CONSENT_DECLINED, SkipReason.CONSENT_DECLINED);
    }

    // NCD is switched off in the admin config, so neither screening is offered
    public static NcdScreeningPlan ncdSwitchedOff() {
        return new NcdScreeningPlan(SkipReason.NCD_SWITCHED_OFF, SkipReason.NCD_SWITCHED_OFF);
    }

    // Under 30 (or no age) there is no NCD consent, so neither screening is offered
    public static NcdScreeningPlan belowScreeningAge() {
        return new NcdScreeningPlan(SkipReason.BELOW_SCREENING_AGE, SkipReason.BELOW_SCREENING_AGE);
    }

    // The HW chose Normal visit, so there are no NCD answers and neither screening is offered
    public static NcdScreeningPlan normalVisit() {
        return new NcdScreeningPlan(SkipReason.NORMAL_VISIT, SkipReason.NORMAL_VISIT);
    }

    // cbacScore is null when CBAC was not done
    public static NcdScreeningPlan of(NcdEligibilityRules.Result result, String knownCaseOptionId, Integer cbacScore) {
        if (result == NcdEligibilityRules.Result.URGENT) return new NcdScreeningPlan(SkipReason.URGENT, SkipReason.URGENT);
        if (result == NcdEligibilityRules.Result.NOT_ELIGIBLE) return new NcdScreeningPlan(SkipReason.NOT_ELIGIBLE, SkipReason.NOT_ELIGIBLE);
        boolean low = cbacScore != null && !CbacAssessmentRules.isHighRisk(cbacScore);
        SkipReason lowScore = low ? SkipReason.LOW_CBAC_SCORE : null;
        // A known case skips its own screening; the other one needs a CBAC score above 4, like a new case
        if (NcdEligibilityRules.KNOWN_CASE_DM.equals(knownCaseOptionId)) return new NcdScreeningPlan(SkipReason.KNOWN_DM, lowScore, low);
        if (NcdEligibilityRules.KNOWN_CASE_HTN.equals(knownCaseOptionId)) return new NcdScreeningPlan(lowScore, SkipReason.KNOWN_HTN, low);
        return new NcdScreeningPlan(lowScore, lowScore, low);
    }

    // NCD: as isHidden, for a visit without NCD answers (null plan), which never gets the No complaints protocol
    public static boolean isHidden(NcdScreeningPlan plan, String protocolName) {
        return plan != null ? plan.isHidden(protocolName) : NO_COMPLAINTS.equalsIgnoreCase(protocolName);
    }

    // NCD: whether a saved complaint (CURRENT_COMPLAINT obs value) is the No complaints protocol
    public static boolean isNoComplaintsVisit(String complaintValue) {
        // JSON may store "</b>" as "<\/b>"
        return complaintValue != null && complaintValue.replace("\\/", "/").contains("<b>" + NO_COMPLAINTS + "</b>");
    }

    public SkipReason getDmSkipReason() {
        return dmSkipReason;
    }

    public SkipReason getHtnSkipReason() {
        return htnSkipReason;
    }

    public boolean isHidden(String protocolName) {
        if (DM_SCREENING.equalsIgnoreCase(protocolName)) return dmSkipReason != null;
        if (HTN_SCREENING.equalsIgnoreCase(protocolName)) return htnSkipReason != null;
        // NCD: No complaints only when eligible with a CBAC score of 4 or less
        if (NO_COMPLAINTS.equalsIgnoreCase(protocolName)) return !lowCbacScore;
        return false;
    }

    // NCD: the DM/HTN screening protocols that stay visible at Visit reason (Diabetes first); Visit reason pre-selects and locks these
    public List<String> offeredScreenings() {
        List<String> offered = new ArrayList<>();
        if (dmSkipReason == null) offered.add(DM_SCREENING);
        if (htnSkipReason == null) offered.add(HTN_SCREENING);
        return offered;
    }
}
