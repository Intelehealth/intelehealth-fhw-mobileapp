package org.intelehealth.app.ayu.visit.ncd;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.intelehealth.app.ayu.visit.ncd.NcdEligibilityRules.Result;
import org.intelehealth.app.ayu.visit.ncd.NcdScreeningPlan.SkipReason;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

// One test per row of the NAS-1861 decision table
public class NcdScreeningPlanTest {

    private static final String DM = NcdScreeningPlan.DM_SCREENING;
    private static final String HTN = NcdScreeningPlan.HTN_SCREENING;
    private static final String NO_COMPLAINTS = NcdScreeningPlan.NO_COMPLAINTS;

    @Test
    public void declinedConsentHidesBoth() {
        NcdScreeningPlan plan = NcdScreeningPlan.consentDeclined();
        assertTrue(plan.isHidden(DM));
        assertTrue(plan.isHidden(HTN));
        assertEquals(SkipReason.CONSENT_DECLINED, plan.getDmSkipReason());
    }

    @Test
    public void ncdSwitchedOffHidesBothAndKeepsOtherProtocols() {
        NcdScreeningPlan plan = NcdScreeningPlan.ncdSwitchedOff();
        assertTrue(plan.isHidden(DM));
        assertTrue(plan.isHidden(HTN));
        assertFalse(plan.isHidden("Fever"));
        assertEquals(SkipReason.NCD_SWITCHED_OFF, plan.getDmSkipReason());
        assertEquals(SkipReason.NCD_SWITCHED_OFF, plan.getHtnSkipReason());
    }

    @Test
    public void belowScreeningAgeHidesBothAndKeepsOtherProtocols() {
        NcdScreeningPlan plan = NcdScreeningPlan.belowScreeningAge();
        assertTrue(plan.isHidden(DM));
        assertTrue(plan.isHidden(HTN));
        assertFalse(plan.isHidden("Fever"));
        assertEquals(SkipReason.BELOW_SCREENING_AGE, plan.getDmSkipReason());
        assertEquals(SkipReason.BELOW_SCREENING_AGE, plan.getHtnSkipReason());
    }

    @Test
    public void normalVisitHidesBothAndKeepsOtherProtocols() {
        NcdScreeningPlan plan = NcdScreeningPlan.normalVisit();
        assertTrue(plan.isHidden(DM));
        assertTrue(plan.isHidden(HTN));
        assertTrue(plan.isHidden(NO_COMPLAINTS));
        assertFalse(plan.isHidden("Fever"));
        assertTrue(plan.offeredScreenings().isEmpty());
        assertEquals(SkipReason.NORMAL_VISIT, plan.getDmSkipReason());
        assertEquals(SkipReason.NORMAL_VISIT, plan.getHtnSkipReason());
    }

    @Test
    public void urgentHidesBoth() {
        NcdScreeningPlan plan = NcdScreeningPlan.of(Result.URGENT, "NCD_KNOWN_CASE_NONE", null);
        assertTrue(plan.isHidden(DM));
        assertTrue(plan.isHidden(HTN));
        assertEquals(SkipReason.URGENT, plan.getHtnSkipReason());
    }

    @Test
    public void notEligibleHidesBoth() {
        NcdScreeningPlan plan = NcdScreeningPlan.of(Result.NOT_ELIGIBLE, NcdEligibilityRules.KNOWN_CASE_BOTH, null);
        assertTrue(plan.isHidden(DM));
        assertTrue(plan.isHidden(HTN));
        assertEquals(SkipReason.NOT_ELIGIBLE, plan.getDmSkipReason());
    }

    @Test
    public void knownDmAbove4ShowsOnlyHtn() {
        for (int score : new int[]{5, 12}) {
            NcdScreeningPlan plan = NcdScreeningPlan.of(Result.ELIGIBLE, NcdEligibilityRules.KNOWN_CASE_DM, score);
            assertTrue(plan.isHidden(DM));
            assertFalse(plan.isHidden(HTN));
            assertEquals(SkipReason.KNOWN_DM, plan.getDmSkipReason());
        }
    }

    @Test
    public void knownDmWithScore4OrLessHidesBoth() {
        for (int score : new int[]{1, 4}) {
            NcdScreeningPlan plan = NcdScreeningPlan.of(Result.ELIGIBLE, NcdEligibilityRules.KNOWN_CASE_DM, score);
            assertEquals(SkipReason.KNOWN_DM, plan.getDmSkipReason());
            assertEquals(SkipReason.LOW_CBAC_SCORE, plan.getHtnSkipReason());
        }
    }

    @Test
    public void knownHtnAbove4ShowsOnlyDm() {
        for (int score : new int[]{5, 12}) {
            NcdScreeningPlan plan = NcdScreeningPlan.of(Result.ELIGIBLE, NcdEligibilityRules.KNOWN_CASE_HTN, score);
            assertFalse(plan.isHidden(DM));
            assertTrue(plan.isHidden(HTN));
            assertEquals(SkipReason.KNOWN_HTN, plan.getHtnSkipReason());
        }
    }

    @Test
    public void knownHtnWithScore4OrLessHidesBoth() {
        for (int score : new int[]{1, 4}) {
            NcdScreeningPlan plan = NcdScreeningPlan.of(Result.ELIGIBLE, NcdEligibilityRules.KNOWN_CASE_HTN, score);
            assertEquals(SkipReason.LOW_CBAC_SCORE, plan.getDmSkipReason());
            assertEquals(SkipReason.KNOWN_HTN, plan.getHtnSkipReason());
        }
    }

    @Test
    public void knownCaseWithoutScoreStillOffersTheOther() {
        assertFalse(NcdScreeningPlan.of(Result.ELIGIBLE, NcdEligibilityRules.KNOWN_CASE_DM, null).isHidden(HTN));
        assertFalse(NcdScreeningPlan.of(Result.ELIGIBLE, NcdEligibilityRules.KNOWN_CASE_HTN, null).isHidden(DM));
    }

    @Test
    public void newCaseWithScore4OrLessHidesBoth() {
        for (String knownCase : new String[]{"NCD_KNOWN_CASE_NONE", "NCD_KNOWN_CASE_VAGUE"}) {
            NcdScreeningPlan atCutOff = NcdScreeningPlan.of(Result.ELIGIBLE, knownCase, 4);
            assertTrue(atCutOff.isHidden(DM));
            assertTrue(atCutOff.isHidden(HTN));
            assertEquals(SkipReason.LOW_CBAC_SCORE, atCutOff.getDmSkipReason());
            assertTrue(NcdScreeningPlan.of(Result.ELIGIBLE, knownCase, 1).isHidden(DM));
        }
    }

    @Test
    public void newCaseAbove4ShowsBoth() {
        for (int score : new int[]{5, 12}) {
            NcdScreeningPlan plan = NcdScreeningPlan.of(Result.ELIGIBLE, "NCD_KNOWN_CASE_NONE", score);
            assertFalse(plan.isHidden(DM));
            assertFalse(plan.isHidden(HTN));
            assertNull(plan.getDmSkipReason());
        }
    }

    @Test
    public void missingScoreHidesNothing() {
        NcdScreeningPlan plan = NcdScreeningPlan.of(Result.ELIGIBLE, "NCD_KNOWN_CASE_NONE", null);
        assertFalse(plan.isHidden(DM));
        assertFalse(plan.isHidden(HTN));
    }

    @Test
    public void newCaseAbove4OffersBothDmFirst() {
        for (String knownCase : new String[]{"NCD_KNOWN_CASE_NONE", "NCD_KNOWN_CASE_VAGUE"}) {
            assertEquals(Arrays.asList(DM, HTN), NcdScreeningPlan.of(Result.ELIGIBLE, knownCase, 5).offeredScreenings());
        }
    }

    @Test
    public void knownCaseAbove4OffersOnlyTheOther() {
        assertEquals(Collections.singletonList(HTN),
                NcdScreeningPlan.of(Result.ELIGIBLE, NcdEligibilityRules.KNOWN_CASE_DM, 5).offeredScreenings());
        assertEquals(Collections.singletonList(DM),
                NcdScreeningPlan.of(Result.ELIGIBLE, NcdEligibilityRules.KNOWN_CASE_HTN, 5).offeredScreenings());
    }

    @Test
    public void nothingOfferedWhenBothAreHidden() {
        NcdScreeningPlan[] plans = {
                NcdScreeningPlan.of(Result.ELIGIBLE, "NCD_KNOWN_CASE_NONE", 4),
                NcdScreeningPlan.of(Result.ELIGIBLE, NcdEligibilityRules.KNOWN_CASE_DM, 4),
                NcdScreeningPlan.of(Result.ELIGIBLE, NcdEligibilityRules.KNOWN_CASE_HTN, 1),
                NcdScreeningPlan.of(Result.NOT_ELIGIBLE, NcdEligibilityRules.KNOWN_CASE_BOTH, null),
                NcdScreeningPlan.of(Result.URGENT, "NCD_KNOWN_CASE_NONE", null),
                NcdScreeningPlan.consentDeclined(),
                NcdScreeningPlan.ncdSwitchedOff(),
                NcdScreeningPlan.belowScreeningAge()
        };
        for (NcdScreeningPlan plan : plans) assertTrue(plan.offeredScreenings().isEmpty());
    }

    @Test
    public void otherProtocolsAreNeverHidden() {
        NcdScreeningPlan plan = NcdScreeningPlan.consentDeclined();
        assertFalse(plan.isHidden("Fever"));
        assertFalse(plan.isHidden("Follow up in person"));
    }

    // NCD: "NCD - No complaints" only for an eligible patient with a CBAC score of 4 or less
    @Test
    public void noComplaintsShownForScore4OrLess() {
        String[] knownCases = {"NCD_KNOWN_CASE_NONE", "NCD_KNOWN_CASE_VAGUE", NcdEligibilityRules.KNOWN_CASE_DM, NcdEligibilityRules.KNOWN_CASE_HTN};
        for (String knownCase : knownCases) {
            assertFalse(NcdScreeningPlan.of(Result.ELIGIBLE, knownCase, 4).isHidden(NO_COMPLAINTS));
            assertFalse(NcdScreeningPlan.of(Result.ELIGIBLE, knownCase, 0).isHidden(NO_COMPLAINTS));
        }
    }

    @Test
    public void noComplaintsHiddenOtherwise() {
        NcdScreeningPlan[] plans = {
                NcdScreeningPlan.of(Result.ELIGIBLE, "NCD_KNOWN_CASE_NONE", 5),
                NcdScreeningPlan.of(Result.ELIGIBLE, NcdEligibilityRules.KNOWN_CASE_DM, 5),
                NcdScreeningPlan.of(Result.ELIGIBLE, "NCD_KNOWN_CASE_NONE", null),
                NcdScreeningPlan.of(Result.NOT_ELIGIBLE, NcdEligibilityRules.KNOWN_CASE_BOTH, null),
                NcdScreeningPlan.of(Result.URGENT, "NCD_KNOWN_CASE_NONE", null),
                NcdScreeningPlan.consentDeclined(),
                NcdScreeningPlan.ncdSwitchedOff(),
                NcdScreeningPlan.belowScreeningAge()
        };
        for (NcdScreeningPlan plan : plans) assertTrue(plan.isHidden(NO_COMPLAINTS));
        // A visit without NCD answers has no plan: only No complaints is hidden
        assertTrue(NcdScreeningPlan.isHidden(null, NO_COMPLAINTS));
        assertFalse(NcdScreeningPlan.isHidden(null, DM));
        assertFalse(NcdScreeningPlan.isHidden(null, "Fever"));
    }

    @Test
    public void noComplaintsVisitIsReadFromTheSavedComplaint() {
        assertTrue(NcdScreeningPlan.isNoComplaintsVisit("{\"en\":\"►<b>NCD - No complaints</b>: <br/>• Recent illness or hospital visit - None.<br/>\"}"));
        assertTrue(NcdScreeningPlan.isNoComplaintsVisit("{\"en\":\"►<b>NCD - No complaints<\\/b>: <br\\/>\"}"));
        assertFalse(NcdScreeningPlan.isNoComplaintsVisit("{\"en\":\"►<b>Fever</b>: <br/>• Duration - 2 Days.<br/>\"}"));
        assertFalse(NcdScreeningPlan.isNoComplaintsVisit(null));
    }

    @Test
    public void savedValuesAreReadBack() {
        String saved = "{\"multimorbidity\":\"No\",\"knownCase\":\"Yes, Diabetes only\",\"urgentSymptoms\":[],\"result\":\"Eligible\"}";
        assertEquals(Result.ELIGIBLE, NcdScreeningValues.savedResult(saved));
        assertEquals("Yes, Diabetes only", NcdScreeningValues.savedKnownCaseText(saved));
        assertEquals(Result.NOT_ELIGIBLE, NcdScreeningValues.savedResult("{\"result\":\"Not eligible\"}"));
        assertEquals(Result.URGENT, NcdScreeningValues.savedResult("{\"result\":\"Urgent attention\"}"));
        assertEquals(Integer.valueOf(4), NcdScreeningValues.savedScore("4"));
        assertEquals(Integer.valueOf(7), NcdScreeningValues.savedScore("7.0"));
    }

    @Test
    public void unreadableSavedValuesGiveNull() {
        assertNull(NcdScreeningValues.savedResult(null));
        assertNull(NcdScreeningValues.savedResult("not json"));
        assertNull(NcdScreeningValues.savedResult("{\"result\":\"Something else\"}"));
        assertNull(NcdScreeningValues.savedKnownCaseText("{}"));
        assertNull(NcdScreeningValues.savedScore(null));
        assertNull(NcdScreeningValues.savedScore("x"));
    }
}
