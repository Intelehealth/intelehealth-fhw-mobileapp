package org.intelehealth.app.ayu.visit.ncd;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.intelehealth.app.ayu.visit.ncd.NcdCampVisitRules.PatientVisit;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class NcdCampVisitRulesTest {

    private static final String ELIGIBLE = "{\"result\":\"Eligible for camp\",\"conditions\":[\"Diabetes\"]}";
    private static final String NOT_ELIGIBLE = "{\"result\":\"Not eligible for camp\",\"conditions\":[]}";
    private static final String NOT_REFERRED = "{\"result\":\"Not referred\",\"reason\":\"Consent declined\"}";

    private static PatientVisit screening(String uuid, String outcome) {
        return new PatientVisit(uuid, true, "Screening", outcome, true);
    }

    private static PatientVisit normal(String uuid) {
        return new PatientVisit(uuid, true, null, null, true);
    }

    private static PatientVisit camp(String uuid) {
        return new PatientVisit(uuid, true, "Camp", null, true);
    }

    private static String find(PatientVisit... visits) {
        return NcdCampVisitRules.screeningVisitForCamp(Arrays.asList(visits));
    }

    @Test
    public void noVisitsOrNoScreeningOffersNoCamp() {
        assertNull(NcdCampVisitRules.screeningVisitForCamp(Collections.<PatientVisit>emptyList()));
        assertNull(find(normal("n1"), normal("n2")));
    }

    @Test
    public void eligibleScreeningOffersCamp() {
        assertEquals("s1", find(screening("s1", ELIGIBLE)));
    }

    // Choosing Normal at one visit must not lose the camp at the next one
    @Test
    public void normalVisitsAfterTheScreeningDoNotHideIt() {
        assertEquals("s1", find(normal("n1"), screening("s1", ELIGIBLE), normal("n2"), normal("n3")));
    }

    @Test
    public void otherScreeningResultsOfferNoCamp() {
        assertNull(find(screening("s1", NOT_ELIGIBLE)));
        assertNull(find(screening("s1", NOT_REFERRED)));
        assertNull(find(screening("s1", null)));
        assertNull(find(screening("s1", "Eligible for camp")));
    }

    @Test
    public void openScreeningVisitOffersNoCamp() {
        assertNull(find(new PatientVisit("s1", false, "Screening", ELIGIBLE, true)));
    }

    @Test
    public void campVisitAfterTheScreeningStopsTheOffer() {
        assertNull(find(screening("s1", ELIGIBLE), camp("c1")));
        assertNull(find(screening("s1", ELIGIBLE), normal("n1"), camp("c1"), normal("n2")));
        assertNull(find(screening("s1", ELIGIBLE), new PatientVisit("c1", false, "Camp", null, true)));
    }

    @Test
    public void newScreeningAfterACampVisitOffersCampAgain() {
        assertEquals("s2", find(screening("s1", ELIGIBLE), camp("c1"), screening("s2", ELIGIBLE)));
        assertNull(find(screening("s1", ELIGIBLE), camp("c1"), screening("s2", NOT_ELIGIBLE)));
    }

    @Test
    public void latestOfSeveralEligibleScreeningsIsUsed() {
        assertEquals("s2", find(screening("s1", ELIGIBLE), normal("n1"), screening("s2", ELIGIBLE)));
    }

    // Phones that downloaded the screening with an earlier app version have no stage saved for it
    @Test
    public void screeningWithoutASavedStageStillCounts() {
        assertEquals("s1", find(new PatientVisit("s1", true, null, ELIGIBLE, true)));
    }

    // Closed before the visit reason: the app starts over, so camp is offered again
    @Test
    public void abandonedCampVisitDoesNotUseUpTheCamp() {
        assertEquals("s1", find(screening("s1", ELIGIBLE), new PatientVisit("c1", false, "Camp", null, false)));
    }
}
