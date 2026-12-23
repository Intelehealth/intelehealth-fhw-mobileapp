package org.intelehealth.app.knowledgeEngine;

import org.intelehealth.app.ayu.visit.common.VisitUtils;
import org.intelehealth.app.utilities.CustomLog;

import org.apache.commons.lang3.StringUtils;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Physical Exam information class
 * The creation of this class was so that the original physical exam engine can be modified for each specific use of it.
 */

/**
 * Created by Amal Afroz Alam on 28, April, 2016.
 * Contact me: contact@amal.io
 */
public class PhysicalExam extends Node {

    private static final String TAG = PhysicalExam.class.getSimpleName();

    private ArrayList<String> selection;
    private List<Node> selectedNodes;
    private int totalExams;
    private List<String> pageTitles, pageTitlesLocale;
    private String engineVersionRoot;
    /**
     * Per location text, the sections of the mind map its exams came from ("HEENT Examination" >
     * "Eyes Examination" = Left eye, Right Eye), so a protocol can ask for a whole section.
     */
    private Map<String, List<PhysicalExamJsonNormalizer.Section>> sectionsByLocation = Collections.emptyMap();

    /**
     * The mind map is reshaped first ({@link PhysicalExamJsonNormalizer}), so a physExam.json exported
     * straight from the MindMap tool (Location &gt; Question &gt; answers, numbered HEENT sections, "Other
     * Examination" as its own question) works without editing it by hand.
     */
    public PhysicalExam(JSONObject jsonObject, ArrayList<String> selection) {
        this(PhysicalExamJsonNormalizer.normalize(jsonObject), selection);
    }

    public PhysicalExam(JSONObject jsonObject) {
        this(PhysicalExamJsonNormalizer.normalize(jsonObject));
    }

    private PhysicalExam(PhysicalExamJsonNormalizer.Result normalized) {
        super(normalized.json);
        this.sectionsByLocation = normalized.sectionsByLocation;
    }

    private PhysicalExam(PhysicalExamJsonNormalizer.Result normalized, ArrayList<String> selection) {
        this(normalized);
        this.selection = selection;
        this.selectedNodes = matchSelections();
        this.totalExams = calculateTotal();
        this.pageTitles = determineTitles();
        this.pageTitlesLocale = determineTitlesLocale();

    }

    public void refresh(ArrayList<String> selection) {
        this.selection = selection;
        this.selectedNodes = matchSelections();
        this.totalExams = calculateTotal();
        this.pageTitles = determineTitles();
        this.pageTitlesLocale = determineTitlesLocale();
    }

    public void refreshOnlyLocaleTitle() {
        this.pageTitlesLocale = determineTitlesLocale();
    }

    /**
     * When this object is first created, the constructor requires an input string of the exams for the current patient.
     * These exams are located first, and a copy of the original mind map is created using only those required exams.
     * If no exams are selected, the general exams are triggered instead.
     * Currently, exams are stored as follows:
     * Location Node 1 {
     * Exam Node 1 {
     * Question Node 1.1
     * Question Node 1.2
     * Question Node 1.3
     * }
     * }
     */
    private List<Node> matchSelections() {
        List<Node> newOptionsList = new ArrayList<>();
        List<String> foundLocations = new ArrayList<>();
        Node generalExams = getOption(0);
        generalExams.setRequired(true);
        // The general exams stay first, but - like every other location - only with the exams the
        // protocol's perform-physical-exam asks for. Adding the whole location showed all of its exams
        // for every complaint. It is filled by the loop below and dropped again if nothing matched.
        Node generalExamsSelected = new Node(generalExams);
        generalExamsSelected.removeOptionsList();
        newOptionsList.add(generalExamsSelected);
        foundLocations.add(generalExams.getText());

        //TODO: Physical exam mind map needs to be modified to include required attribute
        if (getOption(0).getOptionsList() != null) {
            for (int i = 0; i < getOption(0).getOptionsList().size(); i++) {
                getOption(0).getOption(i).setRequired(true);
                if (getOption(0).getOption(i).getOptionsList() != null) {
                    for (int j = 0; j < getOption(0).getOption(i).getOptionsList().size(); j++) {
                        getOption(0).getOption(i).getOption(j).setRequired(true);
                    }
                }
            }


            //Find the other exams that need to be conducted and add them in
            if (selection == null || selection.isEmpty()) {
                //If no exams were required, just do the general ones
                newOptionsList.set(0, generalExams);
                return newOptionsList;
            } else {
                for (String current : selection) {
                    if (!current.trim().isEmpty()) {
                /*
                First, the selection texts are taken individually, and split up into location:exam
                The location knowledgeEngine is identified first, and then the exam nodes
                 */

                        if (current != null && !current.isEmpty()) {

                            String[] split = current.split(":");
                            if (split.length > 1) {
                                // Protocols list exams as "; "-separated and sometimes as "Location: Exam",
                                // so trim both parts before matching against the exam mind map
                                String location = split[0].trim();
                                String exam = current.substring(current.indexOf(':') + 1).trim();
                                if (!location.isEmpty() && !exam.isEmpty()) {
                                    List<Node> locationNodeRefs = findOptionsByName(this, location);
                                    Node locationNodeRef = locationNodeRefs.size() == 1 ? locationNodeRefs.get(0) : null;
                                    // Re-exported mind maps rename locations ("HEENT Examination" for "HEENT",
                                    // "Genereral Examination" for "General Examination"): only when nothing
                                    // matched above, accept the loose name or a small typo
                                    if (locationNodeRef == null) locationNodeRef = findOptionByLooseName(this, location, true);

                                    List<Node> examNodeRefs = new ArrayList<>();
                                    if (locationNodeRef != null) {
                                        CustomLog.i(TAG, "matchSelections: [Location]" + location);
                                        location = locationNodeRef.getText();
                                        examNodeRefs.addAll(findExams(locationNodeRef, exam));
                                        if (examNodeRefs.isEmpty()) {
                                            // Fix for an exam missing from the physical exam (e.g. Pelvic pain,
                                            // "Abdomen Examination: Distention, Surgical scars"): a protocol may
                                            // list several exams of one location in one entry, separated by
                                            // commas. Only when the whole name matches no exam, match each part.
                                            // Commas inside brackets belong to one exam's name ("Pallor (eyes,
                                            // tongue, nails & palms)"), so the name is not split there.
                                            for (String part : splitOutsideBrackets(exam)) {
                                                List<Node> partNodeRefs = findExams(locationNodeRef, part);
                                                if (!partNodeRefs.isEmpty()) examNodeRefs.addAll(partNodeRefs);
                                                else CustomLog.i(TAG, "matchSelections: [Not Found]" + location + ":" + part);
                                            }
                                        }
                                    }
                                    if (examNodeRefs.isEmpty()) {
                                        CustomLog.i(TAG, "matchSelections: [Not Found]" + current);
                                    }
                                    for (Node examNodeRef : examNodeRefs) {


                                        //The foundLocation list is to ensure that the same exam isn't display twice
                                        if (foundLocations.contains(location)) {
                                            int locationIndex = foundLocations.indexOf(location);
                                            Node foundLocationNode = newOptionsList.get(locationIndex);
                                            if (!hasOptionWithText(foundLocationNode, examNodeRef.getText()))
                                                foundLocationNode.addOptions(new Node(examNodeRef));
                                        } else {
                                            //If it's a new exam, the location needs to be added to the list of things to check
                                            foundLocations.add(location);
                                            Node locationNode = new Node(locationNodeRef);
                                            locationNode.removeOptionsList();
                                            locationNode.addOptions(new Node(examNodeRef));
                                            newOptionsList.add(locationNode);
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        // A location is only shown when the protocol asked for at least one of its exams
        newOptionsList.removeIf(location -> location.getOptionsList() == null || location.getOptionsList().isEmpty());
        if (newOptionsList.isEmpty()) {
            // Nothing in the protocol matched the exam mind map: fall back to the general exams so
            // the screen still has a page to show
            newOptionsList.add(generalExams);
        }
        return newOptionsList;
    }

    /**
     * Finds an option of the exam mind map by the name used in a protocol's perform-physical-exam.
     * Names are matched ignoring case and extra spaces, and a protocol may use the short form of
     * an exam ("Hydration status" for "Hydration status (eyes, mouth & skin pinch)") - that is
     * only accepted when exactly one option matches. An option's display name is accepted as well
     * (the "General exams" location is shown, and named by protocols, as "General Examination";
     * the exam "Nutrition" is shown, and named by protocols, as "Nutrition status").
     */
    private static Node findOptionByName(Node parent, String name) {
        if (parent == null || parent.getOptionsList() == null || name == null) return null;
        String target = normalizeName(name);
        if (target.isEmpty()) return null;
        Node shortFormMatch = null;
        int shortFormMatches = 0;
        String targetShortForm = normalizeName(target.replaceAll("\\(.*?\\)", ""));
        for (Node option : parent.getOptionsList()) {
            String text = normalizeName(option.getText());
            String display = normalizeName(option.getDisplay());
            if (text.equals(target) || display.equals(target)) return option;
            // Short form, on the exam's name or on its display name: the exam mind map now names exams
            // briefly ("Hydration") and keeps the full name in display ("Hydration status (eyes, mouth &
            // skin pinch)"), which protocols use in its short form ("Hydration status").
            boolean shortFormOfText = normalizeName(text.replaceAll("\\(.*?\\)", "")).equals(targetShortForm);
            boolean shortFormOfDisplay = !display.isEmpty() && normalizeName(display.replaceAll("\\(.*?\\)", "")).equals(targetShortForm);
            if (shortFormOfText || shortFormOfDisplay) {
                shortFormMatch = option;
                shortFormMatches++;
            }
        }
        if (shortFormMatches == 1) return shortFormMatch;
        // Fix for exams missing from the physical exam (e.g. Absence of menstruation, "Breast Examination:
        // Right breast examination" for the exam "Right breast"; Limping, "Nervous System Examination" for the
        // location "Nervous System"): protocols sometimes add the word "examination" (or "exam") to the name.
        // Only when nothing else matched, compare without that trailing word, and only accept one match.
        String targetWithoutSuffix = targetShortForm.replaceAll("\\s+(examination|exam)$", "");
        if (!targetWithoutSuffix.equals(targetShortForm) && !targetWithoutSuffix.isEmpty()) {
            Node suffixMatch = null;
            int suffixMatches = 0;
            for (Node option : parent.getOptionsList()) {
                String textShortForm = normalizeName(normalizeName(option.getText()).replaceAll("\\(.*?\\)", ""));
                String display = normalizeName(option.getDisplay());
                String displayShortForm = display.isEmpty() ? "" : normalizeName(display.replaceAll("\\(.*?\\)", ""));
                if (textShortForm.equals(targetWithoutSuffix) || displayShortForm.equals(targetWithoutSuffix)) {
                    suffixMatch = option;
                    suffixMatches++;
                }
            }
            if (suffixMatches == 1) return suffixMatch;
        }
        return null;
    }

    /**
     * Finds the exams (or the location) a protocol's perform-physical-exam name stands for: the one option
     * {@link #findOptionByName(Node, String)} finds; otherwise, as fixes for exams missing from the physical
     * exam (e.g. Vomiting, "HEENT: Eye examination" and "General Examination: Level of conciousness"):
     * <ul>
     * <li>both sides: "Eye examination" / "Eyes examination" stands for the pair "Left eye" and "Right eye"
     * (likewise ears, breasts) - the exam mind map has an exam per side and none for both;</li>
     * <li>a spelling mistake of one or two letters ("conciousness", "Toenails", "Skin Examinations"), only
     * for names of at least 8 letters and only when exactly one option is that close.</li>
     * </ul>
     * Each rule is tried only when the ones before found nothing, so names that matched before still match
     * the same option.
     *
     * @return the matching options, empty when none
     */
    private static List<Node> findOptionsByName(Node parent, String name) {
        List<Node> found = new ArrayList<>();
        Node single = findOptionByName(parent, name);
        if (single != null) {
            found.add(single);
            return found;
        }
        if (parent == null || parent.getOptionsList() == null || name == null) return found;
        String target = normalizeName(normalizeName(name).replaceAll("\\(.*?\\)", ""))
                .replaceAll("\\s+(examination|exam)$", "");
        if (target.isEmpty()) return found;

        // both sides: "eye" or "eyes" -> "left eye" + "right eye"
        List<String> sideNames = new ArrayList<>();
        sideNames.add(target);
        if (target.endsWith("s")) sideNames.add(target.substring(0, target.length() - 1));
        for (String sideName : sideNames) {
            List<Node> sides = new ArrayList<>();
            for (Node option : parent.getOptionsList()) {
                for (String optionName : shortNames(option)) {
                    if (optionName.equals("left " + sideName) || optionName.equals("right " + sideName)) {
                        sides.add(option);
                        break;
                    }
                }
            }
            if (sides.size() == 2) return sides;
        }

        // a spelling mistake of one or two letters, when exactly one option is that close
        if (target.length() >= 8) {
            Node closest = null;
            int closestDistance = 3;
            int closestCount = 0;
            for (Node option : parent.getOptionsList()) {
                int distance = Integer.MAX_VALUE;
                for (String optionName : shortNames(option)) distance = Math.min(distance, editDistance(target, optionName));
                if (distance < closestDistance) {
                    closest = option;
                    closestDistance = distance;
                    closestCount = 1;
                } else if (distance == closestDistance) {
                    closestCount++;
                }
            }
            if (closest != null && closestDistance <= 2 && closestCount == 1) found.add(closest);
        }
        return found;
    }

    /**
     * @return the option's name and display name, ignoring case, extra spaces and anything in brackets
     */
    private static List<String> shortNames(Node option) {
        List<String> names = new ArrayList<>();
        String text = normalizeName(normalizeName(option.getText()).replaceAll("\\(.*?\\)", ""));
        if (!text.isEmpty()) names.add(text);
        String display = normalizeName(option.getDisplay());
        if (!display.isEmpty()) names.add(normalizeName(display.replaceAll("\\(.*?\\)", "")));
        return names;
    }

    /**
     * @return how many letters have to be added, removed or changed to turn one name into the other
     */
    private static int editDistance(String a, String b) {
        int[] previous = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) previous[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int[] current = new int[b.length() + 1];
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(previous[j] + 1, current[j - 1] + 1), previous[j - 1] + cost);
            }
            previous = current;
        }
        return previous[b.length()];
    }

    /**
     * The exams of a location a protocol's name stands for: {@link #findOptionsByName(Node, String)} first,
     * so names that matched before still match the same exams; only when that finds nothing, the loose name
     * of a re-exported mind map ({@link #findOptionByLooseName}) or a whole section of the location
     * ("HEENT: Eyes examination" = Left eye, Right Eye, see {@link #findSectionExams}).
     */
    private List<Node> findExams(Node location, String name) {
        List<Node> found = findOptionsByName(location, name);
        if (!found.isEmpty()) return found;
        Node loose = findOptionByLooseName(location, name, false);
        if (loose != null) {
            found.add(loose);
            return found;
        }
        found = findSectionExams(location, name);
        if (!found.isEmpty()) return found;
        // Fix for "Other Examination: Free text" not shown (Injury, Swelling, Vertigo, Tiredness, Wheezing, ...):
        // in the mind map "Other Examination" is itself the question (Describe / Take a picture), so it has one
        // exam with its own name and no exam called "Free text". Whatever exam a protocol names under such a
        // location, it can only mean that one exam.
        Node ownQuestion = locationAsQuestion(location);
        if (ownQuestion != null) found.add(ownQuestion);
        return found;
    }

    /**
     * The only exam of a location that is itself a question ({@link PhysicalExamJsonNormalizer}: "Other
     * Examination" &gt; Describe, Take a picture becomes one exam named after the location), or null.
     */
    private static Node locationAsQuestion(Node location) {
        if (location == null || location.getOptionsList() == null || location.getOptionsList().size() != 1)
            return null;
        Node exam = location.getOptionsList().get(0);
        return normalizeName(exam.getText()).equals(normalizeName(location.getText())) ? exam : null;
    }

    /**
     * Finds an option by the name a protocol uses, for names of a re-exported mind map. Each option is known
     * by its text, its display name, its language, and each part of a name written with "/" ("Skin/Skin
     * Examination"). Names are compared in steps, from strict to loose, and a loose step only accepts the
     * name when exactly one option matches it: the same name; without brackets; without a trailing
     * "examination(s)"/"exam(s)", spaces, punctuation and a plural "s" on both sides ("HEENT" for "HEENT
     * Examination"); and only when {@code allowTypos} (locations), one or two letters different in a long
     * name ("Genereral Examination").
     */
    private static Node findOptionByLooseName(Node parent, String name, boolean allowTypos) {
        if (parent == null || parent.getOptionsList() == null) return null;
        int index = findBestName(namesOfOptions(parent.getOptionsList()), name, allowTypos);
        return index < 0 ? null : parent.getOptionsList().get(index);
    }

    /**
     * The exams of a section of this location that the protocol names ("HEENT: Eyes examination" for the
     * section "Eyes Examination", which the mind map holds as Left eye and Right Eye), or an empty list.
     */
    private List<Node> findSectionExams(Node location, String name) {
        List<Node> exams = new ArrayList<>();
        List<PhysicalExamJsonNormalizer.Section> sections = location == null || sectionsByLocation == null ? null
                : sectionsByLocation.get(location.getText());
        if (sections == null || sections.isEmpty() || location.getOptionsList() == null) return exams;
        List<List<String>> names = new ArrayList<>();
        for (PhysicalExamJsonNormalizer.Section section : sections) names.add(section.names);
        int index = findBestName(names, name, false);
        if (index < 0) return exams;
        for (String examText : sections.get(index).examTexts) {
            for (Node option : location.getOptionsList()) {
                if (examText.equals(option.getText())) {
                    exams.add(option);
                    break;
                }
            }
        }
        return exams;
    }

    private static List<List<String>> namesOfOptions(List<Node> options) {
        List<List<String>> names = new ArrayList<>();
        for (Node option : options) {
            List<String> optionNames = new ArrayList<>();
            // The language is the name the visit note uses; "%" means it has none
            for (String optionName : new String[]{option.getText(), option.getDisplay(), option.getLanguage()}) {
                if (optionName == null || optionName.trim().isEmpty() || optionName.trim().startsWith("%")) continue;
                optionNames.add(optionName);
                // "Skin/Skin Examination": each part is a name too
                if (optionName.contains("/")) {
                    for (String alias : optionName.split("/")) {
                        if (!alias.trim().isEmpty()) optionNames.add(alias);
                    }
                }
            }
            names.add(optionNames);
        }
        return names;
    }

    /**
     * @param candidates the names of each candidate (an option or a section)
     * @return the index of the candidate the name means, or -1 when none or more than one match it
     */
    private static int findBestName(List<List<String>> candidates, String name, boolean allowTypos) {
        if (name == null) return -1;
        String target = normalizeName(name);
        if (target.isEmpty()) return -1;
        for (int i = 0; i < candidates.size(); i++) {
            for (String candidate : candidates.get(i)) {
                if (normalizeName(candidate).equals(target)) return i;
            }
        }
        int index = findSingleMatch(candidates, shortForm(target), PhysicalExam::shortForm);
        if (index >= 0) return index;
        index = findSingleMatch(candidates, looseForm(target), PhysicalExam::looseForm);
        if (index >= 0 || !allowTypos) return index;
        String targetLetters = lettersOnly(target);
        if (targetLetters.length() < 8) return -1;
        int match = -1;
        for (int i = 0; i < candidates.size(); i++) {
            for (String candidate : candidates.get(i)) {
                String candidateLetters = lettersOnly(normalizeName(candidate));
                if (candidateLetters.length() >= 8 && editDistance(candidateLetters, targetLetters) <= 2) {
                    if (match >= 0 && match != i) return -1;
                    match = i;
                }
            }
        }
        return match;
    }

    private interface NameForm {
        String of(String name);
    }

    /** The one candidate whose name has the same form as the target, or -1 when none or more than one. */
    private static int findSingleMatch(List<List<String>> candidates, String target, NameForm form) {
        if (target.isEmpty()) return -1;
        int match = -1;
        for (int i = 0; i < candidates.size(); i++) {
            for (String candidate : candidates.get(i)) {
                if (form.of(normalizeName(candidate)).equals(target)) {
                    if (match >= 0 && match != i) return -1;
                    match = i;
                }
            }
        }
        return match;
    }

    /** Without brackets, also an unclosed one ("Pallor( (eyes, tongue" ...). */
    private static String shortForm(String name) {
        return normalizeName(name.replaceAll("\\(.*?\\)", " ").replaceAll("\\(.*$", " "));
    }

    /** The short form without a trailing "examination(s)"/"exam(s)", spaces, punctuation and plural "s". */
    private static String looseForm(String name) {
        String loose = shortForm(name).replaceAll("\\s*\\b(examinations?|exams?)$", "");
        loose = lettersOnly(loose);
        if (loose.length() > 3 && loose.endsWith("s")) loose = loose.substring(0, loose.length() - 1);
        return loose;
    }

    private static String lettersOnly(String name) {
        return name.replaceAll("[^\\p{L}\\p{N}]", "");
    }

    /**
     * Fix for an exam missing from the physical exam (e.g. Pelvic pain, "Distention, Surgical scars"):
     * splits a protocol's exam entry on the commas that are not inside brackets, trimmed, empty parts left out.
     */
    private static List<String> splitOutsideBrackets(String names) {
        List<String> parts = new ArrayList<>();
        if (names == null) return parts;
        StringBuilder part = new StringBuilder();
        int depth = 0;
        for (char ch : names.toCharArray()) {
            if (ch == '(' || ch == '[') depth++;
            else if ((ch == ')' || ch == ']') && depth > 0) depth--;
            if (ch == ',' && depth == 0) {
                if (!part.toString().trim().isEmpty()) parts.add(part.toString().trim());
                part.setLength(0);
            } else {
                part.append(ch);
            }
        }
        if (!part.toString().trim().isEmpty()) parts.add(part.toString().trim());
        return parts;
    }

    private static String normalizeName(String name) {
        return name == null ? "" : name.trim().replaceAll("\\s+", " ").toLowerCase();
    }

    private static boolean hasOptionWithText(Node parent, String text) {
        if (parent.getOptionsList() == null) return false;
        for (Node option : parent.getOptionsList()) {
            if (option.getText() != null && option.getText().equals(text)) return true;
        }
        return false;
    }

    public List<Node> getSelectedNodes() {
        return selectedNodes;
    }

    /**
     * Fix for answers shown for every age although the mind map limits them (e.g. General Signs: Hydration
     * &gt; "Depressed fontanelle", for patients up to 1 year): the complaint and history questions are filtered
     * by the node's "age-min" / "age-max" (VisitUtils.removeNodesInvalidByGenderAndAge), the physical exam
     * was not. Removes, below every exam's questions, the answers and follow-ups outside the patient's age,
     * with the same rule (AgeLimit.isWithinVisitRange, limits inclusive). Only the age is applied here: the
     * exam mind map marks a few "Take a picture" answers with a gender that was never applied to the exam,
     * so they keep showing for every patient as before. The exams and their questions themselves are kept,
     * so every exam on the page still has its question.
     *
     * @param patientAge   the patient's age; nothing is removed when it is null
     * @param keepSelected keep an answer that is already selected (a visit saved before this check, opened
     *                     again for editing), so a saved answer is not dropped without the user seeing it
     */
    /**
     * The age limits of the exam mind map ("age-min" / "age-max"), on whole exams (e.g. General Examination:
     * Orientation, from 5 years) and on answers (e.g. Hydration &gt; Depressed fontanelle, up to 1 year). See
     * {@link #removeExamsInvalidForAge(AgeLimit, boolean)} and {@link #removeAnswersInvalidForAge(AgeLimit, boolean)}.
     *
     * @param keepAnswered edit mode: keep what was already answered (a visit saved before these limits)
     */
    public void applyAgeLimits(AgeLimit patientAge, boolean keepAnswered) {
        applyAgeLimits(patientAge, null, keepAnswered);
    }

    /**
     * {@link #applyAgeLimits(AgeLimit, boolean)} and the gender limits of the answers ("gender": 0 female,
     * 1 male), see {@link #removeAnswersInvalidForAge(AgeLimit, String, boolean)}.
     *
     * @param patientGender the patient's gender as stored ("M", "F", ...); no gender limit when empty
     */
    public void applyAgeLimits(AgeLimit patientAge, String patientGender, boolean keepAnswered) {
        removeExamsInvalidForAge(patientAge, keepAnswered);
        removeAnswersInvalidForAge(patientAge, patientGender, keepAnswered);
    }

    /**
     * Fix for exams shown for every age although the mind map limits them (e.g. General Examination:
     * Orientation (person, place &amp; time), "age-min" 5 years, asked by 12 protocols): removes from the page
     * the exams the patient is outside the age limits of, with the same rule as the other questions of the
     * visit (AgeLimit.isWithinVisitRange). The limit may be on the exam or, in a mind map where the exam is
     * the question itself, on its question. A location left without exams goes too, and the page count and
     * titles are worked out again (the page titles in the app language are refreshed by the caller, as
     * after loading). Nothing is removed if no exam would be left on the page.
     *
     * @param keepAnswered keep an exam that was already answered, skipped or has a picture (edit mode)
     */
    public void removeExamsInvalidForAge(AgeLimit patientAge, boolean keepAnswered) {
        if (patientAge == null || selectedNodes == null) return;
        List<Node> toRemove = new ArrayList<>();
        for (Node location : selectedNodes) {
            if (location.getOptionsList() == null) continue;
            for (Node exam : location.getOptionsList()) {
                if (keepAnswered && isAnsweredOrSkipped(exam)) continue;
                if (!isExamForAge(exam, patientAge)) toRemove.add(exam);
            }
        }
        if (toRemove.isEmpty() || toRemove.size() >= calculateTotal()) return;
        for (Node location : selectedNodes) {
            if (location.getOptionsList() != null) location.getOptionsList().removeAll(toRemove);
        }
        selectedNodes.removeIf(location -> location.getOptionsList() == null || location.getOptionsList().isEmpty());
        totalExams = calculateTotal();
        pageTitles = determineTitles();
    }

    private static boolean isExamForAge(Node exam, AgeLimit patientAge) {
        if (!AgeLimit.isWithinVisitRange(patientAge, exam.getMinAgeLimit(), exam.getMaxAgeLimit())) return false;
        // the exam is the question itself (e.g. Orientation): its limits are on the question
        if (exam.getOptionsList() != null && exam.getOptionsList().size() == 1) {
            Node question = exam.getOptionsList().get(0);
            return AgeLimit.isWithinVisitRange(patientAge, question.getMinAgeLimit(), question.getMaxAgeLimit());
        }
        return true;
    }

    private static boolean isAnsweredOrSkipped(Node exam) {
        if (exam.isSkipped() || hasSelectedAnswer(exam) || PictureAnswers.hasPicture(exam)) return true;
        if (exam.getOptionsList() == null) return false;
        for (Node question : exam.getOptionsList()) if (question.isSkipped()) return true;
        return false;
    }

    public void removeAnswersInvalidForAge(AgeLimit patientAge, boolean keepSelected) {
        removeAnswersInvalidForAge(patientAge, null, keepSelected);
    }

    /**
     * {@link #removeAnswersInvalidForAge(AgeLimit, boolean)}, also removing the answers marked for the other
     * gender. Fix for "Take a picture" shown for every patient although the mind map marks it male only
     * ("gender": 1 on Heart Examination: Front of chest (precordium), Abdomen Examination: Surgical scars and
     * Swelling, e.g. Oedema protocol): the gender of physical exam answers was never applied. The same rule as
     * the other questions of the visit is used (VisitUtils.checkNodeValidByGenderAndAge): an answer without a
     * gender, or a patient without one, is kept.
     */
    public void removeAnswersInvalidForAge(AgeLimit patientAge, String patientGender, boolean keepSelected) {
        if (patientAge == null || selectedNodes == null) return;
        for (Node location : selectedNodes) {
            if (location.getOptionsList() == null) continue;
            for (Node exam : location.getOptionsList()) {
                if (exam.getOptionsList() == null) continue;
                for (Node question : exam.getOptionsList())
                    removeInvalidForAge(question.getOptionsList(), patientAge, patientGender, keepSelected);
            }
        }
    }

    private static void removeInvalidForAge(List<Node> options, AgeLimit patientAge, String patientGender, boolean keepSelected) {
        if (options == null) return;
        options.removeIf(option -> !(keepSelected && option.isSelected())
                && !VisitUtils.checkNodeValidByGenderAndAge(patientGender, patientAge, option.getGender(),
                option.getMinAgeLimit(), option.getMaxAgeLimit()));
        for (Node option : options) removeInvalidForAge(option.getOptionsList(), patientAge, patientGender, keepSelected);
    }

    private int calculateTotal() {
        int examTotal = 0;
        for (Node node : selectedNodes) {
            for (Node node1 : node.getOptionsList()) {
                examTotal++;
            }
        }

        return examTotal;
    }

    private List<String> determineTitles() {
        List<String> titles = new ArrayList<>();

        for (Node node : selectedNodes) {
            for (Node subNode : node.getOptionsList()) {
                titles.add(node.getText() + " : " + subNode.getText());
            }
        }

        return titles;
    }

    private List<String> determineTitlesLocale() {
        List<String> titles = new ArrayList<>();

        for (Node node : selectedNodes) {
            for (Node subNode : node.getOptionsList()) {
                titles.add(node.findDisplay() + " : " + subNode.findDisplay());
            }
        }

        return titles;
    }

    public int getTotalNumberOfExams() {
        return totalExams;
    }

    public List<String> getAllTitles() {
        return pageTitles;
    }

    public String getTitle(int index) {
        return pageTitles.get(index);
    }

    /**
     * Once the list of exams has been generated, this is used to populate the views for each exam.
     *
     * @param index View number
     * @return Exam for that particular view
     */
    public Node getExamNode(int index) {

        Node lvlTwoNode = null;

        String title = getTitle(index);
        String[] split = title.split(" : ");
        String levelOne = split[0];
        String levelTwo = split[1];

        for (Node selectedNode : selectedNodes) {
            if (selectedNode.getText().equals(levelOne)) {
                for (Node node : selectedNode.getOptionsList()) {
                    if (node.getText().equals(levelTwo)) {
                        lvlTwoNode = node;
                    }
                }
            }
        }

        return lvlTwoNode;

    }

    public String getExamParentNodeNameForImage(int index) {

        String title = getTitle(index);
        String[] split = title.split(" : ");

        String parent_node = split[0];

        for (Node selectedNode : selectedNodes) {
            if (selectedNode.getText().equals(split[0])) {
                //physical exam images were not uploading properly with others language. eg.hi,bn,ta
                //hence taking english name only
                parent_node = selectedNode.getDisplay();
            }
        }
        return parent_node;

    }

    public String getExamParentNodeName(int index) {

        String title = getTitle(index);
        String[] split = title.split(" : ");

        String parent_node = split[0];

        for (Node selectedNode : selectedNodes) {
            if (selectedNode.getText().equals(split[0])) {
                parent_node = selectedNode.findDisplay();
                //  parent_node = selectedNode.getText();
            }
        }
        return parent_node;

    }

    public String getExamParentNodeName_NAS(int index) {
        String title = getTitle(index);
        String[] split = title.split(" : ");

        String parent_node = split[0];

        for (Node selectedNode : selectedNodes) {
            if (selectedNode.getText().equals(split[0])) {
                parent_node = selectedNode.getText();
            }
        }
        return parent_node;

    }

    //Check to see if all required exams have been answered before moving on.
    public boolean areRequiredAnswered() {

        boolean allAnswered = true;

        int total = this.totalExams;
        for (int i = 0; i < total; i++) {
            Node node = getExamNode(i);
            if (node.isRequired() && !node.anySubSelected()) {
                allAnswered = false;
                break;
            }
        }
        return allAnswered;
    }

    /**
     * Fix for Confirm on the physical examination step not showing a validation message (e.g. Painful
     * periods, edit mode): {@link #areRequiredAnswered()} only checks exams marked "isRequired", and the
     * exam mind map marks none, so Confirm went through with exams left empty. In the normal flow every
     * exam is either answered or skipped before the step ends; in edit mode an answer can be unselected
     * and Confirm tapped. An exam counts as done when an option is selected, a picture was taken, or it
     * was skipped.
     *
     * @return true when every exam on the page is answered, has a picture, or was skipped
     */
    public boolean areAllExamsAnsweredOrSkipped() {
        return getUnansweredExams(false).isEmpty();
    }

    /**
     * Fix for the "Please answer all general exam questions" alert not saying which question is missing
     * (e.g. Dry eyes physical exam, edit mode: Hydration left without an answer while the screen showed the
     * last questions): the exams Confirm stops at, in screen order, so the alert can name them.
     *
     * @param requiredOnly only the exams marked required ({@link #areRequiredAnswered()}); otherwise every
     *                     exam that is not answered, has no picture and was not skipped
     *                     ({@link #areAllExamsAnsweredOrSkipped()})
     */
    public List<Node> getUnansweredExams(boolean requiredOnly) {
        List<Node> unanswered = new ArrayList<>();
        for (int i = 0; i < this.totalExams; i++) {
            Node exam = getExamNode(i);
            if (exam == null) continue;
            if (requiredOnly) {
                if (exam.isRequired() && !exam.anySubSelected()) unanswered.add(exam);
                continue;
            }
            // Fix for the "Please answer all general exam questions" alert showing although every exam was
            // answered: the exam screen shows, and updates, the exam's question (getExamNode(i).getOption(0)),
            // not the exam node itself. Skip and pictures are stored on that question, so look at both.
            Node question = exam.getOptionsList() != null && !exam.getOptionsList().isEmpty() ? exam.getOption(0) : null;
            boolean skipped = exam.isSkipped() || (question != null && question.isSkipped());
            // A picture taken anywhere under the exam counts, also one asked in a nested question
            // (e.g. Oedema > Yes > Take a picture), see PictureAnswers
            boolean hasPicture = PictureAnswers.hasPicture(exam);
            if (!hasSelectedAnswer(exam) && !hasPicture && !skipped) unanswered.add(exam);
        }
        return unanswered;
    }

    /**
     * Marks the "Take a picture" answers of every exam as answered exactly when a picture was taken for
     * them (see {@link PictureAnswers#syncAnswers(Node)}). Called before the exam is validated and its
     * summary is built, so both read the answers the screen shows.
     */
    public void syncPictureAnswers() {
        for (int i = 0; i < this.totalExams; i++) {
            Node exam = getExamNode(i);
            if (exam == null || exam.getOptionsList() == null) continue;
            for (Node question : exam.getOptionsList()) PictureAnswers.syncAnswers(question);
        }
    }

    /**
     * Fix for Confirm on the physical examination step not showing a validation message (helper of
     * {@link #areAllExamsAnsweredOrSkipped()}): once an option can be unselected (Painful periods Q2), the
     * exam's own selected flag no longer proves an answer.
     * Whether an answer is actually selected under this node. An exam holds an inner node (e.g. "Nutrition"
     * under the exam "Nutrition") that can stay marked selected after all its options were unselected, so
     * a selected node only counts when it is a leaf, takes its own input, or has a selected answer below it.
     * The question and nested question nodes above an answer are not always marked selected (Fix for the
     * alert showing although every exam was answered), so the search also goes below unselected nodes: an
     * exam is answered when any answer below it is selected. Answers under an unselected option are cleared
     * when that option is unselected, so they do not count by mistake.
     */
    private static boolean hasSelectedAnswer(Node node) {
        if (node.getOptionsList() == null) return false;
        for (Node option : node.getOptionsList()) {
            boolean isLeaf = option.getOptionsList() == null || option.getOptionsList().isEmpty();
            boolean takesOwnInput = option.getInputType() != null && !option.getInputType().trim().isEmpty();
            if (option.isSelected() && (isLeaf || takesOwnInput)) return true;
            // an answer whose follow-up questions were skipped is still an answer (e.g. Skin > Skin lesions
            // present, with Type / Distribution pattern skipped)
            if (option.isSelected() && followUpsSkipped(option)) return true;
            if (hasSelectedAnswer(option)) return true;
        }
        return false;
    }

    private static boolean followUpsSkipped(Node answer) {
        if (answer.isSkipped()) return true;
        if (answer.getOptionsList() == null) return false;
        for (Node followUp : answer.getOptionsList()) {
            if (followUp.isSkipped()) return true;
        }
        return false;
    }

    /**
     *
     * @param node
     */
    private void cleanUpTheImages(Node node){
        if(!node.isDataCaptured()){
            for (int i = 0; i < node.getImagePathList().size(); i++) {
                String image = node.getImagePathList().get(i);
                getImagePathList().remove(image);
            }
        }
    }
    //TODO: Physical exam map needs to modified to make language generation easier.
    public String generateFindings() {
        String mLanguage = "";
        Set<String> rootStrings = new HashSet<>();
        List<String> stringsList = new ArrayList<>();

        int total = this.totalExams;
        for (int i = 0; i < total; i++) {
            Node node = getExamNode(i);

            String title = getTitle(i);
            String[] split = title.split(" : ");
            String levelOne = split[0];
            if ((node.isSelected() | node.anySubSelected())) {
                boolean checkSet = rootStrings.add(levelOne);
                cleanUpTheImages(node);
                if (checkSet)
                    stringsList.add(bullet_arrow + "<b>" + levelOne + ": " + "</b>" + bullet + " " + node.getLanguage());
                else stringsList.add(bullet + " " + node.getLanguage());
                if (!node.isTerminal()) {
                    String lang = node.formLanguage();
                    CustomLog.i(TAG, "generateFindings: " + lang);
                    stringsList.add(lang);
                }
            }
        }


        String languageSeparator = next_line;

        for (int i = 0; i < stringsList.size(); i++) {
            mLanguage = mLanguage.concat(stringsList.get(i) + languageSeparator);
//            if (i == 0) {
//                if (!stringsList.get(i).isEmpty()) {
//                    mLanguage = mLanguage.concat(stringsList.get(i));
//                }
//            } else {
//                if (!stringsList.get(i).isEmpty()) {
//                    mLanguage = mLanguage.concat(languageSeparator + stringsList.get(i));
//                }
//            }
        }

//        mLanguage = removeCharsFindings(mLanguage);
        mLanguage = mLanguage.replaceAll("\\. -", ".");
        mLanguage = mLanguage.replaceAll("\\.", "\\. ");
        mLanguage = mLanguage.replaceAll("\\: -", "\\: ");
        mLanguage = mLanguage.replaceAll("% - ", "");
        mLanguage = mLanguage.replace(next_line, "-");
        mLanguage = mLanguage.replaceAll("-" + bullet, next_line + bullet);
        mLanguage = mLanguage.replaceAll(bullet_arrow + "<b>", next_line + bullet_arrow + "<b>");
        mLanguage = mLanguage.replaceAll("-" + "<b>", next_line + "<b>");
        mLanguage = mLanguage.replaceAll("</b>" + bullet, "</b>" + next_line + bullet);

        if (StringUtils.right(mLanguage, 2).equals(" -")) {
            mLanguage = mLanguage.substring(0, mLanguage.length() - 2);
        }

        mLanguage = mLanguage.replaceAll("%-", " ");
        return mLanguage;
    }

    public String generateFindingsByLocale(String localeCode) {
        String mLanguage = "";
        Set<String> rootStrings = new HashSet<>();
        List<String> stringsList = new ArrayList<>();

        int total = this.totalExams;
        for (int i = 0; i < total; i++) {
            Node node = getExamNode(i);
            CustomLog.v(TAG, "getExamNode - " + node.toString());

            String title = getPageTitlesLocale().get(i);
            CustomLog.v(TAG, "getPageTitlesLocale - " + node.toString());
            String[] split = title.split(" : ");
            String levelOne = split[0];
            CustomLog.v(TAG, "levelOne - " + levelOne);
            if ((node.isSelected() | node.anySubSelected())) {
                cleanUpTheImages(node);
                boolean checkSet = rootStrings.add(levelOne);
                CustomLog.i(TAG, "rootStrings: " + rootStrings);
                if (checkSet)
                    //stringsList.add(bullet_arrow+"<b>"+levelOne + ": "+"</b>" + bullet + " " + node.getLanguage());
                    stringsList.add(bullet_arrow + "<b>" + levelOne + ": " + "</b>" + bullet + " " + node.findDisplay());
                    //else stringsList.add(bullet + " " + node.getLanguage());
                else stringsList.add(bullet + " " + node.findDisplay());
                CustomLog.i(TAG, "stringsList: " + stringsList);
                if (!node.isTerminal()) {
                    //String lang = node.formLanguage();
                    String lang = withAnswerBullet(node.formQuestionAnswer(0, false));
                    CustomLog.i(TAG, "generateFindings: " + lang);
                    stringsList.add(lang);
                    CustomLog.i(TAG, "Not isTerminal - stringsList: " + stringsList);
                }

            }
        }


        String languageSeparator = next_line;

        for (int i = 0; i < stringsList.size(); i++) {
            mLanguage = mLanguage.concat(stringsList.get(i) + languageSeparator);
//            if (i == 0) {
//                if (!stringsList.get(i).isEmpty()) {
//                    mLanguage = mLanguage.concat(stringsList.get(i));
//                }
//            } else {
//                if (!stringsList.get(i).isEmpty()) {
//                    mLanguage = mLanguage.concat(languageSeparator + stringsList.get(i));
//                }
//            }
        }

//        mLanguage = removeCharsFindings(mLanguage);
        mLanguage = mLanguage.replaceAll("\\. -", ".");
        mLanguage = mLanguage.replaceAll("\\.", "\\. ");
        mLanguage = mLanguage.replaceAll("\\: -", "\\: ");
        mLanguage = mLanguage.replaceAll("% - ", "");
        mLanguage = mLanguage.replace(next_line, "-");
        mLanguage = mLanguage.replaceAll("-" + bullet, next_line + bullet);
        mLanguage = mLanguage.replaceAll("-" + "<b>", next_line + "<b>");
        mLanguage = mLanguage.replaceAll("</b>" + bullet, "</b>" + next_line + bullet);

        if (StringUtils.right(mLanguage, 2).equals(" -")) {
            mLanguage = mLanguage.substring(0, mLanguage.length() - 2);
        }

        mLanguage = mLanguage.replaceAll("%-", " ");
        return mLanguage;
    }


    /**
     * Fix for typed values missing from the physical examination summary (e.g. Absence of menstruation,
     * "Nutrition status" > Other > Describe; also typed durations under an option): the summary screen
     * (PhysicalExamSummaryFragment) splits each location's text on the bullet and reads the parts as
     * question / answer pairs. An exam's answer that is a nested one ("Other" with its typed "Describe")
     * started with the nested-answer arrow instead of the bullet, so it was read as part of the question,
     * every following pair shifted, and the typed text (and the next exam's answer) was not shown.
     * Makes the exam's answer, after its "● title" line, start with the bullet. Answers that already start
     * with it are returned unchanged.
     */
    private static String withAnswerBullet(String examAnswer) {
        if (examAnswer == null || examAnswer.isEmpty()) return examAnswer;
        String head = "";
        String rest = examAnswer;
        if (examAnswer.startsWith(big_bullet) && examAnswer.contains(next_line)) {
            int answerStart = examAnswer.indexOf(next_line) + next_line.length();
            head = examAnswer.substring(0, answerStart);
            rest = examAnswer.substring(answerStart);
        }
        if (!rest.isEmpty() && !rest.startsWith(bullet)) {
            rest = rest.startsWith(right_pointing) ? bullet + rest.substring(right_pointing.length()).trim() : bullet + rest;
        }
        return head + rest;
    }

    private String removeCharsFindings(String raw) {
        String formatted;
        if (Character.toString(raw.charAt(0)).equals(",")) {
            formatted = raw.substring(2);
        } else {
            formatted = raw;
        }
        return formatted;
    }


    public List<String> getPageTitlesLocale() {
        return pageTitlesLocale;
    }

    public void setPageTitlesLocale(List<String> pageTitlesLocale) {
        this.pageTitlesLocale = pageTitlesLocale;
    }
    /*Node Engine - 3.0 support with new UI*/
    public String getEngineVersion() {
        return engineVersionRoot;
    }

    public void setEngineVersion(String engineVersion) {
        this.engineVersionRoot = engineVersion;
    }

    /*End*/

}
