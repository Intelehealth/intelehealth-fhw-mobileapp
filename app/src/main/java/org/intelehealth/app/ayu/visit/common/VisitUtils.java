package org.intelehealth.app.ayu.visit.common;

import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONException;
import org.json.JSONObject;
import org.intelehealth.app.knowledgeEngine.AgeLimit;
import org.intelehealth.app.knowledgeEngine.Node;
import org.intelehealth.app.utilities.CustomLog;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class VisitUtils {

    /*A POSITIVE  = 690
A NEGATIVE  = 692
B POSITIVE = 694
B NEGATIVE = 696
O POSITIVE  = 699
O NEGATIVE = 701
AB POSITIVE = 1230
AB NEGATIVE = 1231*/
    public static String getBloodPressureCode(String text) {
        if (text.equalsIgnoreCase("A+")) {
            return "9d2e98dc-538f-11e6-9cfe-86f436325720";
        } else if (text.equalsIgnoreCase("A-")) {
            return "9d2e999b-538f-11e6-9cfe-86f436325720";
        } else if (text.equalsIgnoreCase("B+")) {
            return "9d2e9a1f-538f-11e6-9cfe-86f436325720";
        } else if (text.equalsIgnoreCase("B-")) {
            return "9d2e9aa2-538f-11e6-9cfe-86f436325720";
        } else if (text.equalsIgnoreCase("O+")) {
            return "9d2e9b6a-538f-11e6-9cfe-86f436325720";
        } else if (text.equalsIgnoreCase("O-")) {
            return "9d2e9bf0-538f-11e6-9cfe-86f436325720";
        } else if (text.equalsIgnoreCase("AB+")) {
            return "9d30fe5a-538f-11e6-9cfe-86f436325720";
        } else if (text.equalsIgnoreCase("AB-")) {
            return "9d30fea0-538f-11e6-9cfe-86f436325720";
        }
        return "";
    }

    public static String getBloodPressureEnStringFromCode(String codeString) {
        if (codeString.equalsIgnoreCase("9d2e98dc-538f-11e6-9cfe-86f436325720") || codeString.equalsIgnoreCase("690")) {
            return "A+";
        } else if (codeString.equalsIgnoreCase("9d2e999b-538f-11e6-9cfe-86f436325720") || codeString.equalsIgnoreCase("692")) {
            return "A-";
        } else if (codeString.equalsIgnoreCase("9d2e9a1f-538f-11e6-9cfe-86f436325720") || codeString.equalsIgnoreCase("694")) {
            return "B+";
        } else if (codeString.equalsIgnoreCase("9d2e9aa2-538f-11e6-9cfe-86f436325720") || codeString.equalsIgnoreCase("696")) {
            return "B-";
        } else if (codeString.equalsIgnoreCase("9d2e9b6a-538f-11e6-9cfe-86f436325720") || codeString.equalsIgnoreCase("699")) {
            return "O+";
        } else if (codeString.equalsIgnoreCase("9d2e9bf0-538f-11e6-9cfe-86f436325720") || codeString.equalsIgnoreCase("701")) {
            return "O-";
        } else if (codeString.equalsIgnoreCase("9d30fe5a-538f-11e6-9cfe-86f436325720") || codeString.equalsIgnoreCase("1230")) {
            return "AB+";
        } else if (codeString.equalsIgnoreCase("9d30fea0-538f-11e6-9cfe-86f436325720") || codeString.equalsIgnoreCase("1231")) {
            return "AB-";
        }
        return "";
    }

    public static String getSplitLangByIndex(String text, int requiredIndex) {
        String[] val = text.trim().split(" ");
        if (val.length - 1 >= requiredIndex) {
            return val[requiredIndex];
        } else {
            return "";
        }
    }

    public static boolean checkNodeValidByGenderAndAge(String patientGender, float floatAgeYearMonth, String nodeGender, String minAge, String maxAge) {

        // Age limits apply even when the node has no gender restriction - e.g. options inside a
        // female-only protocol usually carry only age_min/age_max.
        float minAgeF = parseAge(minAge);
        float maxAgeF = parseAge(maxAge);
        boolean isValidByGender = true;
        // Patients may be stored as "M"/"F" or "Male"/"Female", and protocols mark female-only
        // nodes as 0 (or "female") and male-only ones as 1 (or "male")
        String patient = normalizeGender(patientGender);
        String node = normalizeGender(nodeGender);
        if (patient.equals("M") && node.equals("F")) {
            isValidByGender = false;
        } else if (patient.equals("F") && node.equals("M")) {
            isValidByGender = false;
        }

        if (isValidByGender) {
            if (minAgeF != 0f && maxAgeF != 0f) {
                isValidByGender = minAgeF <= floatAgeYearMonth && floatAgeYearMonth <= maxAgeF;
            } else if (minAgeF != 0f) {
                isValidByGender = floatAgeYearMonth >= minAgeF;
            } else if (maxAgeF != 0f) {
                isValidByGender = floatAgeYearMonth <= maxAgeF;
            }
        }
        return isValidByGender;
    }

    /**
     * @return "M", "F" or "" for a patient gender or a protocol node gender (0 = female, 1 = male)
     */
    private static String normalizeGender(String gender) {
        if (gender == null) return "";
        String value = gender.trim().toLowerCase();
        if (value.equals("0") || value.equals("f") || value.equals("female")) return "F";
        if (value.equals("1") || value.equals("m") || value.equals("male")) return "M";
        return "";
    }

    private static float parseAge(String age) {
        if (age == null || age.trim().isEmpty()) return 0f;
        try {
            return Float.parseFloat(age.trim());
        } catch (NumberFormatException e) {
            CustomLog.e("VisitUtils", "Invalid age limit in protocol: " + age);
            return 0f;
        }
    }

    /**
     * Removes options that are not valid for the patient's gender/age at every nesting level of
     * the given node, not just the first one or two.
     */
    public static void removeInvalidOptionsByGenderAndAge(Node node, String patientGender, float floatAgeYearMonth) {
        if (node == null || node.getOptionsList() == null) return;
        node.getOptionsList().removeIf(option -> !checkNodeValidByGenderAndAge(patientGender, floatAgeYearMonth, option.getGender(), option.getMin_age(), option.getMax_age()));
        for (Node option : node.getOptionsList()) {
            removeInvalidOptionsByGenderAndAge(option, patientGender, floatAgeYearMonth);
        }
    }


    /**
     * Same gender rules as {@link #checkNodeValidByGenderAndAge(String, float, String, String, String)}, with the
     * age limits in either the old numeric or the new {year, month, days} format. Unlike the float version,
     * the age limits are applied even when the node has no gender attribute.
     */
    public static boolean checkNodeValidByGenderAndAge(String patientGender, AgeLimit patientAge, String nodeGender, AgeLimit minAge, AgeLimit maxAge) {
        boolean isValidByGender = nodeGender == null || nodeGender.isEmpty()
                || checkNodeValidByGenderAndAge(patientGender, 0f, nodeGender, null, null);
        return isValidByGender && AgeLimit.isWithinVisitRange(patientAge, minAge, maxAge);
    }

    /**
     * Removes, at every level, the nodes that are not valid for the patient's gender and age.
     */
    public static void removeNodesInvalidByGenderAndAge(List<Node> nodes, String patientGender, AgeLimit patientAge) {
        if (nodes == null) return;
        nodes.removeIf(node -> !checkNodeValidByGenderAndAge(patientGender, patientAge, node.getGender(), node.getMinAgeLimit(), node.getMaxAgeLimit()));
        for (Node node : nodes) {
            removeNodesInvalidByGenderAndAge(node.getOptionsList(), patientGender, patientAge);
        }
    }

    /**
     * Merges the answers saved for a visit into a freshly built node tree: the rebuilt tree decides which
     * nodes exist (so nodes that no longer apply are dropped and newly applicable ones appear), and wherever
     * a node exists in both, the saved node (with its answers) is kept. Nodes are matched by id, then by text.
     */
    public static List<Node> mergeSavedAnswers(List<Node> rebuiltNodes, List<Node> savedNodes) {
        if (rebuiltNodes == null || savedNodes == null || savedNodes.isEmpty()) return rebuiltNodes;

        List<Node> mergedNodes = new ArrayList<>();
        for (Node rebuiltNode : rebuiltNodes) {
            Node savedNode = findMatchingNode(savedNodes, rebuiltNode);
            if (savedNode == null) {
                mergedNodes.add(rebuiltNode);
            } else {
                savedNode.setOptionsList(mergeSavedAnswers(rebuiltNode.getOptionsList(), savedNode.getOptionsList()));
                mergedNodes.add(savedNode);
            }
        }
        return mergedNodes;
    }

    private static Node findMatchingNode(List<Node> nodes, Node target) {
        for (Node node : nodes) {
            if (node != null && node.getId() != null && node.getId().equals(target.getId())) return node;
        }
        for (Node node : nodes) {
            if (node != null && node.getText() != null && node.getText().equals(target.getText())) return node;
        }
        return null;
    }

    /**
     * Fix for Vomiting under Associated symptoms (e.g. Abdominal distention, Abdominal pain): the app already
     * asks Yes / No for every Associated symptom, but these protocols also give the symptom its own "No" and
     * "Yes" options, with follow-up questions under "Yes" ("How does the vomited particles look?"). The user
     * was asked Yes / No a second time and then shown those child options. Expected: only the app's Yes / No,
     * with nothing more after Yes or No. So a symptom whose only options are a "No" without follow-ups and a
     * "Yes" becomes a plain Yes / No symptom: both options, and the follow-ups under "Yes", are removed.
     * Symptoms with any other options (e.g. Cough: Dry / Productive) are left as they are.
     */
    public static void removeYesNoOptionsFromAssociatedSymptoms(Node associateSymptoms) {
        if (associateSymptoms == null || associateSymptoms.getOptionsList() == null) return;
        for (Node symptom : associateSymptoms.getOptionsList()) {
            List<Node> options = symptom.getOptionsList();
            if (options == null || options.size() != 2) continue;
            Node yesOption = null;
            Node noOption = null;
            for (Node option : options) {
                String text = option.getText() == null ? "" : option.getText().trim();
                if (text.equalsIgnoreCase("Yes")) yesOption = option;
                else if (text.equalsIgnoreCase("No")) noOption = option;
            }
            if (yesOption == null || noOption == null) continue;
            if (noOption.getOptionsList() != null && !noOption.getOptionsList().isEmpty()) continue;
            // No options left: the symptom is answered with the app's own Yes / No only
            symptom.setOptionsList(new ArrayList<>());
        }
    }

    // The closing questions the protocols share, in the order they are asked after "Associated symptoms". Each
    // row lists the names the protocols use for one question.
    private static final String[][] COMMON_QUESTION_NAMES = {
            {"other associated symptoms", "any other associated symptoms", "any associated symptoms", "do you have any other symptoms"},
            {"any treatment sought", "have you taken any treatment (including self-medication or home remedies) or seen any health provider for this problem"},
            {"additional information"}};

    /**
     * @return the place of a common question among the common questions (0, 1, 2), or -1 for a question of
     * the protocol itself
     */
    private static int getCommonQuestionOrder(Node question) {
        if (question == null || question.getText() == null) return -1;
        String name = question.getText().replaceAll("[*?]", "").trim().replaceAll("\\s+", " ").toLowerCase(Locale.ENGLISH);
        for (int i = 0; i < COMMON_QUESTION_NAMES.length; i++) {
            if (Arrays.asList(COMMON_QUESTION_NAMES[i]).contains(name)) return i;
        }
        return -1;
    }

    public static boolean isCommonQuestion(Node question) {
        return getCommonQuestionOrder(question) >= 0;
    }

    public static boolean hasCommonQuestion(Node protocol) {
        if (protocol == null || protocol.getOptionsList() == null) return false;
        for (Node question : protocol.getOptionsList()) if (isCommonQuestion(question)) return true;
        return false;
    }

    /**
     * Fix for the common questions asked once per protocol when several are selected: "Other associated
     * symptoms", "Any treatment sought" and "Additional information" are taken out of every protocol and
     * asked once, after the questions of all the protocols and after "Associated symptoms". They are kept at
     * the end of the last protocol, so the saved visit reason keeps its format. The symptoms of all the
     * protocols' "Other associated symptoms" are joined into one list, without those "Associated symptoms"
     * already asks. With one protocol nothing changes.
     *
     * @param protocols         the selected protocols, without the common Associated symptoms section
     * @param associateSymptoms the common Associated symptoms section, or null when there is none
     */
    public static void moveCommonQuestionsToEnd(List<Node> protocols, Node associateSymptoms) {
        if (protocols == null || protocols.size() < 2) return;
        Node[] commonQuestions = new Node[COMMON_QUESTION_NAMES.length];
        for (Node protocol : protocols) {
            List<Node> ownQuestions = new ArrayList<>();
            for (Node question : protocol.getOptionsList()) if (!isCommonQuestion(question)) ownQuestions.add(question);
            // the question screen needs at least one question per protocol
            if (ownQuestions.isEmpty()) continue;
            for (Node question : protocol.getOptionsList()) {
                int order = getCommonQuestionOrder(question);
                if (order < 0) continue;
                if (commonQuestions[order] == null) commonQuestions[order] = question;
                else {
                    if (question.isRequired()) commonQuestions[order].setRequired(true);
                    if (order == 0) joinAnswers(commonQuestions[order], question);
                }
            }
            protocol.setOptionsList(ownQuestions);
            // "Associated symptoms" is no longer one of this protocol's numbered questions
            protocol.setAssociateSymptomsQuestionNumber(0);
        }
        if (commonQuestions[0] != null) removeAnswersAskedIn(associateSymptoms, commonQuestions[0]);

        Node lastProtocol = protocols.get(protocols.size() - 1);
        boolean hasAssociateSymptoms = associateSymptoms != null && associateSymptoms.getOptionsList() != null
                && !associateSymptoms.getOptionsList().isEmpty();
        if (hasAssociateSymptoms && !hasCommonQuestion(lastProtocol)) {
            lastProtocol.setAssociateSymptomsQuestionNumber(lastProtocol.getOptionsList().size() + 1);
        }
        for (Node question : commonQuestions) {
            if (question != null) lastProtocol.getOptionsList().add(question);
        }
    }

    /** Adds the answers of the other question that this one does not have; "Other" and "None" stay last. */
    private static void joinAnswers(Node question, Node other) {
        List<Node> answers = new ArrayList<>(question.getOptionsList());
        for (Node answer : other.getOptionsList()) {
            if (findAnswer(answers, answer) == null) answers.add(answer);
        }
        List<Node> last = new ArrayList<>();
        for (String name : new String[]{"other", "none"}) {
            for (Node answer : answers) if (answerName(answer).equals(name)) last.add(answer);
        }
        answers.removeAll(last);
        answers.addAll(last);
        question.setOptionsList(answers);
        question.setMultiChoice(true);
    }

    private static void removeAnswersAskedIn(Node associateSymptoms, Node question) {
        if (associateSymptoms == null || associateSymptoms.getOptionsList() == null) return;
        question.getOptionsList().removeIf(answer -> !answerName(answer).equals("other") && !answerName(answer).equals("none")
                && (answer.getOptionsList() == null || answer.getOptionsList().isEmpty())
                && findAnswer(associateSymptoms.getOptionsList(), answer) != null);
    }

    private static Node findAnswer(List<Node> answers, Node target) {
        for (Node answer : answers) if (answerName(answer).equals(answerName(target))) return answer;
        return null;
    }

    private static String answerName(Node answer) {
        String name = answer.getText() == null ? "" : answer.getText().trim().replaceAll("\\s+", " ").toLowerCase(Locale.ENGLISH);
        return name.equals("others") ? "other" : name;
    }

    /**
     * An "Other" answer is followed by a "Describe" text field in the protocols. Some protocols (e.g.
     * "Other associated symptoms" in Abdominal distention) leave "Other" without it, so the user could not
     * say what the other problem is. Add the missing "Describe" to every "Other" that has no follow-up and
     * no input type of its own, at any level below the given question. It copies a "Describe" found in the
     * same protocol, so it takes that field's labels (translated only if that field is translated).
     */
    public static void addMissingDescribeToOther(Node question, Node describeTemplate) {
        if (question == null || question.getOptionsList() == null) return;
        for (Node option : question.getOptionsList()) {
            boolean isOther = option.getText() != null && option.getText().trim().equalsIgnoreCase("Other");
            boolean hasNoFollowUp = option.getOptionsList() == null || option.getOptionsList().isEmpty();
            boolean hasNoInputType = option.getInputType() == null || option.getInputType().trim().isEmpty();
            if (isOther && hasNoFollowUp && hasNoInputType) {
                List<Node> describeOptions = new ArrayList<>();
                describeOptions.add(createDescribeNode(option.getId() + "_describe", describeTemplate));
                option.setOptionsList(describeOptions);
            } else {
                addMissingDescribeToOther(option, describeTemplate);
            }
        }
    }

    /**
     * @return the first free text "Describe" field at any level below the given node, or null
     */
    public static Node findDescribeNode(Node node) {
        if (node == null || node.getOptionsList() == null) return null;
        for (Node option : node.getOptionsList()) {
            boolean isLeaf = option.getOptionsList() == null || option.getOptionsList().isEmpty();
            if (isLeaf && option.getText() != null && option.getText().trim().equalsIgnoreCase("Describe")
                    && "text".equalsIgnoreCase(option.getInputType())) {
                return option;
            }
            Node found = findDescribeNode(option);
            if (found != null) return found;
        }
        return null;
    }

    private static Node createDescribeNode(String id, Node template) {
        Node describe;
        if (template != null) {
            describe = new Node(template);
        } else {
            try {
                JSONObject json = new JSONObject();
                json.put("id", id);
                json.put("text", "Describe");
                json.put("language", "%");
                json.put("input-type", "text");
                describe = new Node(json);
            } catch (JSONException e) {
                CustomLog.e("VisitUtils", "createDescribeNode: " + e.getMessage());
                describe = new Node(new JSONObject());
            }
        }
        describe.setId(id);
        describe.setOptionsList(new ArrayList<>());
        describe.setDataCaptured(false);
        return describe;
    }

    public static void scrollNow(RecyclerView recyclerView, long delayMills, int dx, int dy, boolean isEditMode, boolean isAlreadyLoaded) {
        CustomLog.v("VisitUtils", "scrollNow isEditMode - " + isEditMode + "\tisAlreadyLoaded - " + isAlreadyLoaded);
        if (!isEditMode && !isAlreadyLoaded)
            recyclerView.postDelayed(() -> recyclerView.smoothScrollBy(dx, dy), delayMills);
    }

    public static String replaceEnglishCommonString(String data, String locale) {
        CustomLog.v("VisitUtils", "RAW - " + data);
        String result = data;
        if (locale.equalsIgnoreCase("hi")) {

            result = result.replace("Question not answered", " सवाल का जवाब नहीं दिया")
                    .replace("Frequency", "आवृत्ति")
                    .replace("Patient reports -", " पेशेंट ने सूचित किया -")
                    .replace("Patient denies -", " पेशेंट ने मना कर दिया -")
                    .replace("Hours", "घंटे").replace("Days", "दिन")
                    .replace("Weeks", "हफ्तों").replace("Months", "महीने")
                    .replace("Years", "वर्ष")
                    .replace("times per hour", "प्रति घंटे बार")
                    .replace("time per day", "प्रति दिन का समय")
                    .replace("times per week", "प्रति सप्ताह बार")
                    .replace("times per month", "प्रति माह बार")
                    .replace("times per year", "प्रति वर्ष बार");
        } else if (locale.equalsIgnoreCase("or")) {
            result = result.replace("Question not answered", "ପ୍ରଶ୍ନର ଉତ୍ତର ନାହିଁ |")
                    .replace("Frequency", "ଆବୃତ୍ତି")
                    .replace("Patient reports -", " ରୋଗୀ ରିପୋର୍ଟ -")
                    .replace("Patient denies -", " ରୋଗୀ ଅସ୍ୱୀକାର କରନ୍ତି -")
                    .replace("Hours", "ଘଣ୍ଟା").replace("Days", "ଦିନ")
                    .replace("Weeks", "ସପ୍ତାହ").replace("Months", "ମାସ")
                    .replace("Years", "ବର୍ଷ")
                    .replace("times per hour", "ସମୟ ପ୍ରତି ଘଣ୍ଟା")
                    .replace("time per day", "ସମୟ ପ୍ରତିଦିନ")
                    .replace("times per week", "ସମୟ ପ୍ରତି ସପ୍ତାହ")
                    .replace("times per month", "ସମୟ ପ୍ରତି ମାସରେ |")
                    .replace("times per year", "ସମୟ ପ୍ରତିବର୍ଷ");
        } else if (locale.equalsIgnoreCase("gu")) {
            result = result.replace("Question not answered", "પ્રશ્નનો જવાબ મળ્યો નથી")
                    .replace("Patient reports -", "દરદી રિપોર્ટ કરે છે -")
                    .replace("Patient denies -", "દરદી મના કરે છે -")
                    .replace("Hours", "કલાક").replace("Days", "દિવસ")
                    .replace("Weeks", "અઠવાડિયું").replace("Months", "માસ")
                    .replace("Years", "વર્ષ")
                    .replace("times per hour", "કલાક દીઠ વખત")
                    .replace("time per day", "દિવસ દીઠ વખત")
                    .replace("times per week", "દર અઠવાડિયે વખત")
                    .replace("times per month", "દર મહિને વખત")
                    .replace("times per year", "વર્ષ દીઠ વખત");
        } else if (locale.equalsIgnoreCase("te")) {
            result = result.replace("Question not answered", "ప్రశ్నకు సమాధానం ఇవ్వలేదు")
                    .replace("Patient reports -", "రోగి నివేదికలు -")
                    .replace("Patient denies -", "రోగి నిరాకరించాడు -")
                    .replace("Hours", "గంటలు").replace("Days", "రోజులు")
                    .replace("Weeks", "వారాలు").replace("Months", "నెలల")
                    .replace("Years", "సంవత్సరాలు")
                    .replace("times per hour", "గంటకు సార్లు")
                    .replace("time per day", "రోజుకు సార్లు")
                    .replace("times per week", "వారానికి సార్లు")
                    .replace("times per month", "నెలకు సార్లు")
                    .replace("times per year", "సంవత్సరానికి సార్లు");
        } else if (locale.equalsIgnoreCase("mr")) {
            result = result.replace("Question not answered", "प्रश्नाचे उत्तर दिले नाही")
                    .replace("Patient reports -", "रुग्ण अहवाल-")
                    .replace("Patient denies -", "रुग्ण नकार देतो-")
                    .replace("Hours", "तास")
                    .replace("Days", "दिवस")
                    .replace("Weeks", "आठवडे")
                    .replace("Months", "महिने")
                    .replace("Years", "वर्षे")
                    .replace("times per hour", "प्रति तास")
                    .replace("time per day", "दररोज वेळा")
                    .replace("times per week", "आठवड्यातून काही वेळा")
                    .replace("times per month", "दरमहा वेळा")
                    .replace("times per year", "दरवर्षी वेळा");

        } else if (locale.equalsIgnoreCase("kn")) {
            result = result.replace("Question not answered", "ಪ್ರಶ್ನೆಗೆ ಉತ್ತರಿಸಲಾಗಿಲ್ಲ")
                    .replace("Patient reports -", "ರೋಗಿಯ ವರದಿಗಳು-")
                    .replace("Patient denies -", "ರೋಗಿಯು ನಿರಾಕರಿಸುತ್ತಾನೆ-")
                    .replace("Hours", "ಗಂಟೆಗಳು").replace("Days", "ದಿನಗಳು")
                    .replace("Weeks", "ವಾರಗಳು").replace("Months", "ತಿಂಗಳುಗಳು")
                    .replace("Years", "ವರ್ಷಗಳು")
                    .replace("times per hour", "ಗಂಟೆಗೆ ಬಾರಿ").replace("time per day", "ದಿನಕ್ಕೆ ಬಾರಿ")
                    .replace("times per week", "ವಾರಕ್ಕೆ ಬಾರಿ").replace("times per month", "ತಿಂಗಳಿಗೆ ಬಾರಿ")
                    .replace("times per year", "ವರ್ಷಕ್ಕೆ ಬಾರಿ");
        } else if (locale.equalsIgnoreCase("as")) {
            result = result.replace("Question not answered", "প্ৰশ্নৰ উত্তৰ দিয়া হোৱা নাই")
                    .replace("Patient reports -", "ৰোগীৰ প্ৰতিবেদন -")
                    .replace("Patient denies -", "ৰোগীয়ে অস্বীকাৰ কৰে -")
                    .replace("Hours", "ঘণ্টা").replace("Days", "দিনসমূহ")
                    .replace("Weeks", "সপ্তাহ").replace("Months", "মাহ")
                    .replace("Years", "বছৰ")
                    .replace("times per hour", "প্ৰতি ঘণ্টাত সময়")
                    .replace("time per day", "প্ৰতিদিনে সময়")
                    .replace("times per week", "প্ৰতি সপ্তাহত সময়")
                    .replace("times per month", "প্ৰতি মাহে সময়")
                    .replace("times per year", "প্ৰতি বছৰে সময়");
        }
        //Malyalam Language Support...
        else if (locale.equalsIgnoreCase("ml")) {
            result = result.replace("Question not answered", "ചോദ്യത്തിന് ഉത്തരം ലഭിച്ചില്ല")
                    .replace("Patient reports -", "രോഗിയുടെ റിപ്പോർട്ടുകൾ -")
                    .replace("Patient denies -", "രോഗി നിരസിക്കുന്നു -")
                    .replace("Hours", "മണിക്കൂറുകൾ").replace("Days", "ദിവസങ്ങളിൽ")
                    .replace("Weeks", "ആഴ്ചകൾ").replace("Months", "മാസങ്ങൾ")
                    .replace("Years", "വർഷങ്ങൾ")
                    .replace("times per hour", "മണിക്കൂറിൽ തവണ")
                    .replace("time per day", "പ്രതിദിനം തവണ")
                    .replace("times per week", "ആഴ്ചയിൽ തവണ")
                    .replace("times per month", "മാസത്തിൽ തവണ")
                    .replace("times per year", "വർഷത്തിൽ തവണ");
        } else if (locale.equalsIgnoreCase("bn")) {
            result = result.replace("Question not answered", "প্রশ্নের উত্তর দেওয়া হয়নি")
                    .replace("Patient reports -", "রোগীর রিপোর্ট-")
                    .replace("Patient denies -", "রোগী অস্বীকার করে-")
                    .replace("Hours", "ঘন্টার").replace("Days", "দিনগুলি")
                    .replace("Weeks", "সপ্তাহ").replace("Months", "মাস")
                    .replace("Years", "বছর")
                    .replace("times per hour", "প্রতি ঘন্টা")
                    .replace("time per day", "দিনে বার")
                    .replace("times per week", "প্রতি সপ্তাহে বার")
                    .replace("times per month", "প্রতি মাসে বার")
                    .replace("times per year", "প্রতি বছর বার");
        } else if (locale.equalsIgnoreCase("ta")) {
            result = result.replace("Question not answered", "கேள்விக்கு பதில் அளிக்கப்படவில்லை")
                    .replace("Patient reports -", "நோயாளி கூறுகிறார்-")
                    .replace("Patient denies -", "நோயாளி மறுக்கிறார்-")
                    .replace("Hours", "மணி").replace("Days", "நாட்கள்")
                    .replace("Weeks", "வாரங்கள்").replace("Months", "மாதங்கள்")
                    .replace("Years", "ஆண்டுகள்")
                    .replace("times per hour", "ஒரு மணி நேரத்திற்கு முறை")
                    .replace("time per day", "ஒரு நாளைக்கு முறை")
                    .replace("times per week", "வாரத்திற்கு முறை")
                    .replace("times per month", "மாதம் முறை")
                    .replace("times per year", "வருடத்திற்கு முறை");
        }
        CustomLog.v("VisitUtils", "OUT - " + result);

        return result;
    }

    public static String replaceToEnglishCommonString(String data, String locale) {
        CustomLog.v("VisitUtils", "replaceToEnglishCommonString - " + data);
        String result = data;
        if (locale.equalsIgnoreCase("hi")) {

            result = result.replace("घंटे", "Hours")
                    .replace("दिन", "Days")
                    .replace("हफ्तों", "Weeks")
                    .replace("महीने", "Months")
                    .replace("वर्ष", "Years");
        } else if (locale.equalsIgnoreCase("or")) {
            result = result.replace("ଘଣ୍ଟା", "Hours")
                    .replace("ଦିନ", "Days")
                    .replace("ସପ୍ତାହ", "Weeks")
                    .replace("ମାସ", "Months")
                    .replace("ବର୍ଷ", "Years");

        } else if (locale.equalsIgnoreCase("gu")) {
            result = result.replace("કલાક", "Hours")
                    .replace("દિવસ", "Days")
                    .replace("અઠવાડિયું", "Weeks")
                    .replace("માસ", "Months")
                    .replace("વર્ષ", "Years");

        } else if (locale.equalsIgnoreCase("te")) {
            result = result.replace("గంటలు", "Hours")
                    .replace("రోజులు", "Days")
                    .replace("వారాలు", "Weeks")
                    .replace("నెలల", "Months")
                    .replace("సంవత్సరాలు", "Years");

        } else if (locale.equalsIgnoreCase("mr")) {
            result = result.replace("तास", "Hours")
                    .replace("दिवस", "Days")
                    .replace("आठवडे", "Weeks")
                    .replace("महिने", "Months")
                    .replace("वर्षे", "Years");


        } else if (locale.equalsIgnoreCase("kn")) {
            result = result.replace("ಗಂಟೆಗಳು", "Hours")
                    .replace("ದಿನಗಳು", "Days")
                    .replace("ವಾರಗಳು", "Weeks")
                    .replace("ತಿಂಗಳುಗಳು", "Months")
                    .replace("ವರ್ಷಗಳು", "Years");

        } else if (locale.equalsIgnoreCase("as")) {
            result = result.replace("ঘণ্টা", "Hours")
                    .replace("দিনসমূহ", "Days")
                    .replace("সপ্তাহ", "Weeks")
                    .replace("মাহ", "Months")
                    .replace("বছৰ", "Years");

        }
        //Malyalam Language Support...
        else if (locale.equalsIgnoreCase("ml")) {
            result = result.replace("മണിക്കൂറുകൾ", "Hours")
                    .replace("ദിവസങ്ങളിൽ", "Days")
                    .replace("ആഴ്ചകൾ", "Weeks")
                    .replace("മാസങ്ങൾ", "Months")
                    .replace("വർഷങ്ങൾ", "Years");

        } else if (locale.equalsIgnoreCase("bn")) {
            result = result.replace("ঘন্টার", "Hours")
                    .replace("দিনগুলি", "Days")
                    .replace("সপ্তাহ", "Weeks")
                    .replace("মাস", "Months")
                    .replace("বছর", "Years");

        } else if (locale.equalsIgnoreCase("ta")) {
            result = result.replace("மணி", "Hours")
                    .replace("நாட்கள்", "Days")
                    .replace("வாரங்கள்", "Weeks")
                    .replace("மாதங்கள்", "Months")
                    .replace("ஆண்டுகள்", "Years");


        }
        CustomLog.v("VisitUtils", "OUT - " + result);

        return result;
    }

    public static String getTranslatedPatientDenies(String localeCode) {
        if (localeCode.equalsIgnoreCase("hi")) {
            return "पेशेंट ने मना कर दिया -";
        } else if (localeCode.equalsIgnoreCase("or")) {
            return "ରୋଗୀ ଅସ୍ୱୀକାର କରନ୍ତି -";
        } else {
            return "Patient denies -";
        }
    }

    public static String getTranslatedAssociatedSymptomQString(String localeCode) {
        if (localeCode.equalsIgnoreCase("hi")) {
            return "क्या आपको निम्न लक्षण है";
        } else if (localeCode.equalsIgnoreCase("or")) {
            return "ତମର ଏହି ଲକ୍ଷଣ ସବୁ ଅଛି କି?";
        } else {
            return "Do you have the following symptom(s)?";
        }
    }

    /**
     * "Patient denies -" exactly as it appears in the locale summary string. The string is
     * localized by replaceEnglishCommonString, so apply the same function here instead of relying
     * on getTranslatedPatientDenies (hi/or only).
     */
    public static String getPatientDeniesMarker(String localeCode) {
        String marker = replaceEnglishCommonString("Patient denies -", localeCode);
        if (marker == null || marker.trim().isEmpty()) return getTranslatedPatientDenies(localeCode);
        return marker.trim();
    }

    /**
     * Whether a "►" chunk of the locale visit reason summary is the Associated symptoms block.
     * When every symptom is answered Yes there is no "Patient denies -" marker, and protocols use
     * their own question wording, so also check the shape: complaint blocks always start with a
     * "●" question, while the Associated symptoms block lists the symptoms directly ("•...").
     */
    public static boolean isAssociatedSymptomsChunk(String chunk, String localeCode) {
        if (chunk == null) return false;
        String value = chunk.trim();
        if (value.contains(getPatientDeniesMarker(localeCode))
                || value.contains(getTranslatedPatientDenies(localeCode))
                || value.contains(getTranslatedAssociatedSymptomQString(localeCode))) {
            return true;
        }
        int titleEnd = value.indexOf("::");
        return titleEnd > 0 && value.substring(titleEnd + 2).trim().startsWith(Node.bullet_hollow);
    }


    public static String getTranslatedGeneralExamString(String localeCode) {
        if (localeCode.equalsIgnoreCase("hi")) {
            return "सामान्य परीक्षण:";
        } else if (localeCode.equalsIgnoreCase("or")) {
            return "ସାଧାରଣ ପରୀକ୍ଷା:";
        } else {
            return "General exams:";
        }
    }

    public static String convertFtoC(String TAG, String temperature) {
        CustomLog.i(TAG, "convertFtoC IN: " + temperature);
        if (temperature != null && temperature.length() > 0) {
            String result = "";
            double fTemp = Double.parseDouble(temperature);
            double cTemp = ((fTemp - 32) * 5 / 9);

//            DecimalFormat dtime = new DecimalFormat("#.##");
            DecimalFormat dtime = new DecimalFormat("#.#");
            cTemp = Double.parseDouble(dtime.format(cTemp));
            result = String.format("%.1f", cTemp);
            //result = String.valueOf(cTemp);
            CustomLog.i(TAG, "convertFtoC OUT: " + result);

            return result;
        }
        return "";

    }

    public static String convertCtoF(String TAG, String temperature) {
        CustomLog.i(TAG, "convertCtoF IN: " + temperature);

        if (temperature == null || temperature.isEmpty()) return "";
        String result = "";
        try{
            double a = Double.parseDouble(String.valueOf(temperature));
            Double b = (a * 9 / 5) + 32;

            //DecimalFormat dtime = new DecimalFormat("#.##");
            DecimalFormat dtime = new DecimalFormat("#.#");
            b = Double.parseDouble(dtime.format(b));
            result = String.format("%.1f", b);
            //result = String.valueOf(b);
            CustomLog.i(TAG, "convertCtoF OUT: " + result);
        }catch (Exception ignored){}
        return result;

    }

    private List<Node> tempList = new ArrayList<>();

    public void updateParentNodesIfSelectedAndDataCaptured(Node parentNode) {

        if (parentNode.getOptionsList() != null) {
            for (Node nestedNode : parentNode.getOptionsList()) {
                tempList.add(parentNode);
                //nestedNode.setParentNode(parentNode);
                if (nestedNode.isTerminal()) {
                    if (nestedNode.isSelected() && nestedNode.isDataCaptured()) {
                        for (int i = 0; i < tempList.size(); i++) {
                            tempList.get(i).setSelected(true);
                            tempList.get(i).setDataCaptured(true);
                        }
                    }
                    tempList.clear();
                    break;
                } else {
                    updateParentNodesIfSelectedAndDataCaptured(nestedNode);


                }
            }
        }

    }

}
