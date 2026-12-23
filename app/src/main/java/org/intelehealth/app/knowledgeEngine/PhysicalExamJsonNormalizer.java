package org.intelehealth.app.knowledgeEngine;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reshapes a physical exam mind map (physExam.json) into the layout the app works with, so a file
 * exported straight from the MindMap tool can be used without editing it by hand:
 * <pre>
 * Root
 *   Location            ("General Examination", "HEENT", ...)
 *     Exam              (one page; text = the question's text, language = the question's language)
 *       Question        (the question itself, language "%")
 *         Answers ...
 * </pre>
 * The MindMap export differs from that in three ways, all handled here:
 * <ul>
 *   <li>The exam is the question itself (Location &gt; Question &gt; Answers): the question is wrapped in an
 *   exam node.</li>
 *   <li>A location is split into sections (HEENT &gt; "Eyes Examination" &gt; "Left eye", "Right Eye"): a
 *   section is a node with an "index" whose children are questions, not answers. Its questions become
 *   exams of the location, and the section's name is remembered so a protocol can still ask for the
 *   whole section ("HEENT: Eyes examination").</li>
 *   <li>A location is itself a question ("Additional examination findings" &gt; Describe, Take a picture):
 *   it gets one exam holding it.</li>
 * </ul>
 * Files already in the app's layout (every exam with a single question child) pass through unchanged.
 * Nodes without an "id" get one, and nodes without a "text" use their "display", because {@link Node}
 * cannot read a node without them.
 */
public final class PhysicalExamJsonNormalizer {

    private static final String KEY_OPTIONS = "options";
    private static final String KEY_ID = "id";
    private static final String KEY_TEXT = "text";
    private static final String KEY_DISPLAY = "display";
    private static final String KEY_LANGUAGE = "language";
    private static final String KEY_INDEX = "index";
    private static final String KEY_INPUT_TYPE = "input-type";
    private static final String LANGUAGE_NONE = "%";

    /** A section of a location in the mind map: its names and the exams it holds. */
    public static final class Section {
        /** The section's text and display name, as written in the mind map. */
        public final List<String> names = new ArrayList<>();
        /** Texts of the exams in the section (and in its sub-sections), in mind map order. */
        public final List<String> examTexts = new ArrayList<>();
    }

    /** The reshaped mind map and, per location text, the sections its exams came from. */
    public static final class Result {
        public final JSONObject json;
        public final Map<String, List<Section>> sectionsByLocation;

        Result(JSONObject json, Map<String, List<Section>> sectionsByLocation) {
            this.json = json;
            this.sectionsByLocation = sectionsByLocation;
        }
    }

    private int generatedIds = 0;

    private PhysicalExamJsonNormalizer() {
    }

    /**
     * @param root the physical exam mind map as loaded from physExam.json; it is not changed
     * @return a reshaped copy, or the input itself (with no sections) if it cannot be read
     */
    public static Result normalize(JSONObject root) {
        if (root == null) return new Result(null, Collections.emptyMap());
        try {
            return new PhysicalExamJsonNormalizer().normalizeRoot(root);
        } catch (JSONException e) {
            // Never stop the visit because of the reshaping: use the file as it is
            return new Result(root, Collections.emptyMap());
        }
    }

    private Result normalizeRoot(JSONObject source) throws JSONException {
        JSONObject root = new JSONObject(source.toString());
        // Node needs both on every node, at every depth
        ensureIdAndText(root);
        Map<String, List<Section>> sectionsByLocation = new LinkedHashMap<>();
        JSONArray locations = root.optJSONArray(KEY_OPTIONS);
        if (locations == null) return new Result(root, sectionsByLocation);

        for (int i = 0; i < locations.length(); i++) {
            JSONObject location = locations.optJSONObject(i);
            if (location == null) continue;
            List<Section> sections = new ArrayList<>();
            JSONArray exams = new JSONArray();

            if (isQuestion(location)) {
                // The location is itself the question: one exam, named after the location
                JSONObject question = copyWithoutOptions(location);
                question.put(KEY_OPTIONS, location.optJSONArray(KEY_OPTIONS));
                exams.put(wrapQuestion(question, LANGUAGE_NONE));
            } else {
                JSONArray children = location.optJSONArray(KEY_OPTIONS);
                if (children != null) {
                    for (int j = 0; j < children.length(); j++) {
                        JSONObject child = children.optJSONObject(j);
                        if (child != null) collectExams(child, exams, sections, new ArrayList<>());
                    }
                }
            }
            location.put(KEY_OPTIONS, exams);
            if (!sections.isEmpty()) sectionsByLocation.put(location.getString(KEY_TEXT), sections);
        }
        return new Result(root, sectionsByLocation);
    }

    /**
     * Adds the exams found at this node of a location to {@code exams}.
     *
     * @param openSections the sections this node is inside of; each gets the exams found here
     */
    private void collectExams(JSONObject node, JSONArray exams, List<Section> sections,
                              List<Section> openSections) throws JSONException {
        JSONObject exam;
        if (isSection(node)) {
            Section section = new Section();
            addName(section.names, node.optString(KEY_TEXT));
            addName(section.names, node.optString(KEY_DISPLAY));
            sections.add(section);
            List<Section> inside = new ArrayList<>(openSections);
            inside.add(section);
            JSONArray children = node.getJSONArray(KEY_OPTIONS);
            for (int i = 0; i < children.length(); i++) {
                JSONObject child = children.optJSONObject(i);
                if (child != null) collectExams(child, exams, sections, inside);
            }
            return;
        } else if (isExamWithQuestion(node)) {
            // Already in the app's layout
            exam = node;
        } else {
            exam = wrapQuestion(node, null);
        }
        exams.put(exam);
        for (Section section : openSections) section.examTexts.add(exam.getString(KEY_TEXT));
    }

    /**
     * Makes the exam node holding a question: the exam carries the question's names and its language
     * (the heading of the exam in the visit note), the question keeps everything else and gets the
     * language "%" - the same as the hand-made physExam.json.
     *
     * @param examLanguage the exam's language, or null to take the question's
     */
    private JSONObject wrapQuestion(JSONObject question, String examLanguage) throws JSONException {
        JSONObject exam = new JSONObject();
        exam.put(KEY_ID, question.getString(KEY_ID) + "0");
        exam.put(KEY_TEXT, question.getString(KEY_TEXT));
        Iterator<String> keys = question.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (key.startsWith(KEY_DISPLAY)) exam.put(key, question.get(key));
        }
        if (examLanguage == null) {
            String questionLanguage = question.optString(KEY_LANGUAGE).trim();
            examLanguage = questionLanguage.isEmpty() || LANGUAGE_NONE.equals(questionLanguage)
                    ? question.getString(KEY_TEXT) : question.optString(KEY_LANGUAGE);
        }
        exam.put(KEY_LANGUAGE, examLanguage);
        question.put(KEY_LANGUAGE, LANGUAGE_NONE);
        JSONArray options = new JSONArray();
        options.put(question);
        exam.put(KEY_OPTIONS, options);
        return exam;
    }

    /** An answer: a node with nothing below it, or one that takes its own input (text, camera, ...). */
    private static boolean isAnswer(JSONObject node) {
        JSONArray options = node.optJSONArray(KEY_OPTIONS);
        return options == null || options.length() == 0 || !node.optString(KEY_INPUT_TYPE).trim().isEmpty();
    }

    /** A question: a node with at least one answer directly below it. */
    private static boolean isQuestion(JSONObject node) {
        JSONArray options = node.optJSONArray(KEY_OPTIONS);
        if (options == null) return false;
        for (int i = 0; i < options.length(); i++) {
            JSONObject option = options.optJSONObject(i);
            if (option != null && isAnswer(option)) return true;
        }
        return false;
    }

    /**
     * A section of a location: numbered in the mind map ("index": 3.2) and holding questions, not
     * answers. A question whose options are all follow-up questions ("Upper limbs" &gt; Tremors, Tone ...)
     * has no index, so it stays one exam.
     */
    private static boolean isSection(JSONObject node) {
        JSONArray options = node.optJSONArray(KEY_OPTIONS);
        return node.has(KEY_INDEX) && options != null && options.length() > 0 && !isQuestion(node);
    }

    /** An exam already in the app's layout: a single child that is a question, not an answer. */
    private static boolean isExamWithQuestion(JSONObject node) {
        JSONArray options = node.optJSONArray(KEY_OPTIONS);
        if (options == null || options.length() != 1) return false;
        JSONObject child = options.optJSONObject(0);
        return child != null && !isAnswer(child);
    }

    private static JSONObject copyWithoutOptions(JSONObject node) throws JSONException {
        JSONObject copy = new JSONObject();
        Iterator<String> keys = node.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!KEY_OPTIONS.equals(key)) copy.put(key, node.get(key));
        }
        return copy;
    }

    /** {@link Node} needs "id" and "text" on every node, at every depth. */
    private void ensureIdAndText(JSONObject node) throws JSONException {
        if (node.optString(KEY_ID).trim().isEmpty()) {
            node.put(KEY_ID, "physexam-generated-" + (++generatedIds));
        }
        if (node.optString(KEY_TEXT).trim().isEmpty()) {
            String display = node.optString(KEY_DISPLAY).trim();
            node.put(KEY_TEXT, display.isEmpty() ? node.optString(KEY_ID) : display);
        }
        JSONArray options = node.optJSONArray(KEY_OPTIONS);
        if (options == null) return;
        for (int i = 0; i < options.length(); i++) {
            JSONObject option = options.optJSONObject(i);
            if (option != null) ensureIdAndText(option);
        }
    }

    private static void addName(List<String> names, String name) {
        if (name != null && !name.trim().isEmpty() && !names.contains(name.trim())) names.add(name.trim());
    }
}
