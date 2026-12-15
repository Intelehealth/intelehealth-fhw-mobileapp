package org.intelehealth.app.utilities;

import android.text.InputFilter;

/**
 * Builds and reads the label stored in a physical exam image obs's {@code comments} column.
 * <p>
 * Format: {@code <exam node trace>[ | <user label>]}, e.g.
 * {@code "Head Examination - Head - Injury - Inspect the head... | Left temple swelling"}.
 * The node trace itself uses " - " between levels, so a different separator is used for the
 * user's text so it can be read back exactly.
 */
public final class PhysicalExamImageLabel {

    public static final String USER_LABEL_SEPARATOR = " | ";
    /** Max length of the user-entered label (matches the input field's maxLength). */
    public static final int MAX_USER_LABEL_LENGTH = 50;
    /** OpenMRS obs.comments is varchar(255). */
    public static final int MAX_COMMENT_LENGTH = 255;
    private static final String ELLIPSIS = "…";
    private static final String TRACE_SEPARATOR = " - ";

    /** Drops characters the user label doesn't allow, whether typed or pasted. */
    public static final InputFilter USER_LABEL_INPUT_FILTER = (source, start, end, dest, dstart, dend) -> {
        for (int i = start; i < end; i++) {
            if (!isAllowedUserLabelChar(source.charAt(i))) {
                return removeDisallowedChars(source.subSequence(start, end).toString());
            }
        }
        return null; // all allowed, keep as typed
    };

    private PhysicalExamImageLabel() {
    }

    /** User label allows only A–Z, a–z, 0–9, Marathi (Devanagari), space, comma and dot. */
    public static boolean isAllowedUserLabelChar(char c) {
        return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                || (c >= 0x0900 && c <= 0x097F) // Devanagari, same range as the registration fields
                || c == ' ' || c == ',' || c == '.';
    }

    /** @return the text without the characters the user label doesn't allow; "" for null. */
    public static String removeDisallowedChars(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (isAllowedUserLabelChar(c)) sb.append(c);
        }
        return sb.toString();
    }

    /**
     * Joins the node trace and the user's label. If the result is too long for obs.comments,
     * the trace is shortened, never the user's label.
     */
    public static String buildComment(String nodeTrace, String userLabel) {
        String trace = nodeTrace == null ? "" : nodeTrace.trim();
        // Same rule as the input field, so nothing disallowed is ever saved
        String label = removeDisallowedChars(userLabel).trim();
        if (label.length() > MAX_USER_LABEL_LENGTH) label = label.substring(0, MAX_USER_LABEL_LENGTH);

        if (label.isEmpty()) {
            return trace.length() > MAX_COMMENT_LENGTH
                    ? trace.substring(0, MAX_COMMENT_LENGTH - ELLIPSIS.length()) + ELLIPSIS
                    : trace;
        }
        if (trace.isEmpty()) return label;

        int traceBudget = MAX_COMMENT_LENGTH - USER_LABEL_SEPARATOR.length() - label.length();
        if (trace.length() > traceBudget) {
            trace = trace.substring(0, Math.max(0, traceBudget - ELLIPSIS.length())).trim() + ELLIPSIS;
        }
        return trace + USER_LABEL_SEPARATOR + label;
    }

    /** @return the user-entered part of the comment, or "" if there is none. */
    public static String getUserLabel(String comments) {
        if (comments == null) return "";
        int idx = comments.indexOf(USER_LABEL_SEPARATOR);
        return idx < 0 ? "" : comments.substring(idx + USER_LABEL_SEPARATOR.length()).trim();
    }

    /** @return the node-trace part of the comment (everything before the user label). */
    public static String getNodeTrace(String comments) {
        if (comments == null) return "";
        int idx = comments.indexOf(USER_LABEL_SEPARATOR);
        return (idx < 0 ? comments : comments.substring(0, idx)).trim();
    }

    /**
     * Short caption for a thumbnail: the user's label if present, otherwise the first
     * {@code maxLevels} levels of the node trace. Returns "" if the comment is empty.
     */
    public static String getShortCaption(String comments, int maxLevels) {
        String userLabel = getUserLabel(comments);
        if (!userLabel.isEmpty()) return userLabel;
        String trace = getNodeTrace(comments);
        if (trace.isEmpty()) return "";
        String[] parts = trace.split(TRACE_SEPARATOR);
        if (parts.length <= maxLevels) return trace;
        StringBuilder sb = new StringBuilder(parts[0]);
        for (int i = 1; i < maxLevels; i++) sb.append(TRACE_SEPARATOR).append(parts[i]);
        return sb.toString();
    }
}
