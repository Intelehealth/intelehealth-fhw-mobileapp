package org.intelehealth.app.ayu.visit.ncd;

import androidx.annotation.Nullable;

import java.util.EnumSet;
import java.util.List;

/** Matches camp visits to the screening visit they belong to (no Android code, so it is unit tested). */
final class NcdCampVisitRules {

    /** One visit of the patient, with what was saved for its NCD screening; null where nothing was saved. */
    static final class PatientVisit {
        final String uuid;
        final boolean ended;
        final String stage;
        final String outcomeJson;
        final boolean hasVisitReason;

        PatientVisit(String uuid, boolean ended, @Nullable String stage, @Nullable String outcomeJson, boolean hasVisitReason) {
            this.uuid = uuid;
            this.ended = ended;
            this.stage = stage;
            this.outcomeJson = outcomeJson;
            this.hasVisitReason = hasVisitReason;
        }
    }

    private NcdCampVisitRules() {
    }

    // The latest ended "Eligible for camp" screening with no camp visit after it, else null. Visits are oldest first
    @Nullable
    static String screeningVisitForCamp(List<PatientVisit> visits) {
        PatientVisit screening = null;
        for (PatientVisit visit : visits) screening = screeningAfter(visit, screening);
        return screening == null ? null : screening.uuid;
    }

    // The plan of a saved camp visit, from the screening it was offered for; null when the visit is not a camp visit
    @Nullable
    static NcdCampPlan planOf(List<PatientVisit> visits, String visitUuid) {
        PatientVisit screening = null;
        for (PatientVisit visit : visits) {
            if (visit.uuid.equals(visitUuid)) {
                if (!isCamp(visit)) return null;
                return new NcdCampPlan(screening == null ? EnumSet.noneOf(NcdCampRules.Condition.class)
                        : NcdScreeningValues.savedCampConditions(screening.outcomeJson));
            }
            screening = screeningAfter(visit, screening);
        }
        return null;
    }

    // The screening waiting for camp once this visit is counted: a camp visit uses it up, a newer eligible one replaces it
    @Nullable
    private static PatientVisit screeningAfter(PatientVisit visit, @Nullable PatientVisit screening) {
        // Left before the visit reason was saved: the app doesn't list it as open, so camp is still due
        if (isCamp(visit)) return visit.ended || visit.hasVisitReason ? null : screening;
        boolean eligible = visit.ended && Boolean.TRUE.equals(NcdScreeningValues.savedCampEligible(visit.outcomeJson));
        return eligible ? visit : screening;
    }

    private static boolean isCamp(PatientVisit visit) {
        return NcdScreeningValues.VISIT_STAGE_CAMP.equals(visit.stage);
    }
}
