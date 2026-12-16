package org.intelehealth.app.ayu.visit.ncd;

import android.content.Context;
import android.content.res.Resources;

import androidx.annotation.Nullable;

import org.intelehealth.app.R;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The camp message of an NCD visit for the prescription's Notes & Precautions, shown below the
 * speciality notes: a title, an intro line, then the points. Only for a saved Eligible / Not eligible camp result.
 */
public final class NcdCampNotes {

    private final String title;
    private final String intro;
    private final List<String> points;

    NcdCampNotes(String title, String intro, List<String> points) {
        this.title = title;
        this.intro = intro;
        this.points = Collections.unmodifiableList(points);
    }

    // null for a Normal visit, or an NCD visit without an Eligible / Not eligible camp result
    @Nullable
    public static NcdCampNotes forVisit(Context context, @Nullable String visitUuid) {
        if (visitUuid == null || visitUuid.isEmpty()) return null;
        Boolean eligible = NcdScreeningRepository.loadCampEligible(visitUuid);
        if (eligible == null) return null;
        Resources res = context.getResources();
        String title = res.getString(eligible ? R.string.ncd_camp_eligible_notes_title : R.string.ncd_camp_not_eligible_notes_title);
        String intro = res.getString(eligible ? R.string.ncd_camp_eligible_notes_intro : R.string.ncd_camp_not_eligible_notes_intro);
        String[] points = res.getStringArray(eligible ? R.array.ncd_camp_eligible_notes_points : R.array.ncd_camp_not_eligible_notes_points);
        return new NcdCampNotes(title, intro, Arrays.asList(points));
    }

    public String getTitle() {
        return title;
    }

    public String getIntro() {
        return intro;
    }

    public List<String> getPoints() {
        return points;
    }

    // Title line, intro line, then one "• " line per point
    public String asText() {
        StringBuilder builder = new StringBuilder(title).append("\n").append(intro);
        for (String point : points) {
            builder.append("\n• ").append(point);
        }
        return builder.toString();
    }
}
