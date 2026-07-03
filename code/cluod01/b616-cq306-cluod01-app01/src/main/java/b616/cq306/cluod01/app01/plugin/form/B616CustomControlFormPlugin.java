package b616.cq306.cluod01.app01.plugin.form;

import java.util.EventObject;
import java.util.HashMap;
import java.util.Map;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import b616.cq306.cluod01.app01.constant.B616PageConstants;
import b616.cq306.cluod01.app01.dto.ServiceResult;
import b616.cq306.cluod01.app01.service.DashboardService;
import b616.cq306.cluod01.app01.service.MentorFeedbackService;
import b616.cq306.cluod01.app01.service.ProfileAiParseService;
import b616.cq306.cluod01.app01.service.ProjectRecommendationService;
import b616.cq306.cluod01.app01.service.ProjectStatusService;
import b616.cq306.cluod01.app01.service.RoadshowService;
import b616.cq306.cluod01.app01.service.StudentProfileService;
import kd.bos.ext.form.control.CustomControl;
import kd.bos.form.FormShowParameter;
import kd.bos.form.ShowType;
import kd.bos.form.events.CustomEventArgs;
import kd.bos.form.plugin.AbstractFormPlugin;

public class B616CustomControlFormPlugin extends AbstractFormPlugin {

    private static final String EVENT_B616 = "b616Event";

    private final DashboardService dashboardService = new DashboardService();
    private final MentorFeedbackService feedbackService = new MentorFeedbackService();
    private final ProjectStatusService statusService = new ProjectStatusService();
    private final StudentProfileService studentProfileService = new StudentProfileService();
    private final ProfileAiParseService profileAiParseService = new ProfileAiParseService();
    private final ProjectRecommendationService recommendationService = new ProjectRecommendationService();
    private final RoadshowService roadshowService = new RoadshowService();
    private String currentCustomControlKey;

    @Override
    public void afterBindData(EventObject e) {
        super.afterBindData(e);
        pushData("load");
    }

    @Override
    public void customEvent(CustomEventArgs e) {
        super.customEvent(e);
        if (!blank(e.getKey())) {
            currentCustomControlKey = e.getKey();
        }
        JSONObject args = parseArgs(e.getEventArgs());
        String action = args.getString("action");
        if (blank(action) && EVENT_B616.equals(e.getEventName())) {
            action = args.getString("type");
        }
        if (blank(action)) {
            action = e.getEventName();
        }

        if ("openPage".equals(action)) {
            openPage(args);
        } else if ("refreshData".equals(action) || "reload".equals(action)) {
            pushData("refresh");
        } else if ("refreshProjectStatus".equals(action)) {
            refreshProjectStatus(args);
        } else if ("replyFeedback".equals(action) || "submitStudentReply".equals(action)) {
            replyFeedback(args, action);
        } else if ("submitFeedback".equals(action)) {
            submitFeedback(args);
        } else if ("submitRoadshowDrill".equals(action) || "saveRoadshowDrill".equals(action)) {
            saveRoadshow(args, "submitRoadshowDrill".equals(action));
        } else if ("roadshowAgentScore".equals(action) || "roadshowAgentChat".equals(action) || "sendRoadshowToAgent".equals(action)) {
            roadshowAssistant(args, action);
        } else if ("generateBp".equals(action)) {
            missingAgent(action, "bp_generation_workflow", "Missing Agent workflow: bp_generation_workflow");
        } else if ("saveProfile".equals(action)) {
            saveProfile(args);
        } else if ("parseProfileFile".equals(action)) {
            parseProfileFile(args);
        } else if ("joinProject".equals(action)) {
            joinProject(args);
        } else if ("recommendTopics".equals(action) || "sendNeed".equals(action) || "changeBatch".equals(action)) {
            recommendTopics(args);
        } else if ("openAssistant".equals(action)) {
            acknowledge(action, "Assistant event received.");
        } else if (isUiOnlyEvent(action)) {
            acknowledge(action, "Event received: " + action);
        } else {
            Map<String, Object> data = new HashMap<String, Object>();
            data.put("success", false);
            data.put("message", "Unknown frontend event: " + action);
            setCurrentControlData(data);
        }
    }

    private void openPage(JSONObject args) {
        String target = args.getString("target");
        String formId = formId(target);
        if (formId == null) {
            this.getView().showMessage("Unknown target page: " + target);
            return;
        }
        String studentNo = firstNonBlank(args.getString("studentNo"), getParam("studentNo"));
        String projectNo = firstNonBlank(args.getString("projectNo"), getParam("projectNo"));
        String actionCode = args.getString("actionCode");

        FormShowParameter parameter = new FormShowParameter();
        parameter.setFormId(formId);
        parameter.getOpenStyle().setShowType(ShowType.NewTabPage);
        parameter.setCustomParam("studentNo", studentNo);
        parameter.setCustomParam("projectNo", projectNo);
        parameter.setCustomParam("sourceForm", "b616");
        parameter.setCustomParam("actionCode", actionCode);
        this.getView().showForm(parameter);
    }

    private void refreshProjectStatus(JSONObject args) {
        ServiceResult result = statusService.refreshProjectStatus(
                firstNonBlank(readText(args, "studentNo", "fk_b616_student_no", "b616_textfield"), getParam("studentNo")),
                firstNonBlank(readText(args, "projectNo", "fk_b616_project_no", "b616_textfield1"), getParam("projectNo")),
                firstNonBlank(args.getString("triggerEvent"), "customControl"),
                firstNonBlank(args.getString("sourceFlow"), "custom_control"),
                firstNonBlank(args.getString("relatedBillNo"), readText(args, "billno", "billNo", "drillNo")));
        pushResultAndDashboard(result);
    }

    private void replyFeedback(JSONObject args, String action) {
        ServiceResult result = feedbackService.replyFeedback(
                firstNonBlank(readText(args, "studentNo", "fk_b616_student_no", "b616_textfield1"), getParam("studentNo")),
                firstNonBlank(readText(args, "projectNo", "fk_b616_project_no", "b616_textfield"), getParam("projectNo")),
                readText(args, "feedbackNo", "billno", "billNo"),
                readText(args, "todoNo", "relatedTodoNo", "fk_b616_related_todo_no"),
                readText(args, "replyContent", "fk_b616_reply_content", "b616_textareafield1"));
        result.put("frontAction", action);
        pushResultAndDashboard(result);
    }

    private void submitFeedback(JSONObject args) {
        ServiceResult result = feedbackService.submitFeedback(
                firstNonBlank(readText(args, "studentNo", "fk_b616_student_no", "b616_textfield1"), getParam("studentNo")),
                firstNonBlank(readText(args, "projectNo", "fk_b616_project_no", "b616_textfield"), getParam("projectNo")),
                readText(args, "mentorNo", "fk_b616_mentor_no", "b616_textfield2"),
                readText(args, "mentorName", "fk_b616_mentor_name", "b616_textfield3"),
                readText(args, "feedbackTitle", "title", "b616_textfield4"),
                readText(args, "feedbackType", "type", "b616_textfield5"),
                readText(args, "feedbackContent", "content", "b616_textareafield"));
        pushResultAndDashboard(result);
    }

    private void saveProfile(JSONObject args) {
        String studentNo = firstNonBlank(readText(args, "studentNo", "fk_b616_student_no", "b616_textfield"), getParam("studentNo"));
        JSONObject profile = args.getJSONObject("profile");
        ServiceResult result = studentProfileService.saveProfile(studentNo, profile);
        pushResultAndDashboard(result);
    }

    private void parseProfileFile(JSONObject args) {
        String studentNo = firstNonBlank(readText(args, "studentNo", "fk_b616_student_no", "b616_textfield"), getParam("studentNo"));
        String fileName = readText(args, "fileName", "name", "filename");
        String fileId = readText(args, "fileId", "attachmentId", "fileUrl");
        String text = readText(args, "text", "content", "documentText");
        long fileSize = 0L;
        try {
            fileSize = args.getLongValue("fileSize");
        } catch (Exception ignore) {
            fileSize = 0L;
        }
        ServiceResult result = studentProfileService.recordProfileFile(studentNo, fileName, fileSize);
        if (!blank(fileId) || !blank(text)) {
            result = profileAiParseService.parseProfile(studentNo, fileId, fileName, text);
            JSONObject aiProfile = aiProfile(result);
            if (aiProfile != null) {
                studentProfileService.saveProfile(studentNo, normalizeProfile(aiProfile));
            }
        }
        pushResultAndDashboard(result);
    }

    private JSONObject aiProfile(ServiceResult result) {
        if (result == null || result.getData() == null) {
            return null;
        }
        Object value = result.getData().get("aiProfile");
        return value instanceof JSONObject ? (JSONObject) value : null;
    }

    private JSONObject normalizeProfile(JSONObject aiProfile) {
        JSONObject profile = new JSONObject();
        profile.put("name", firstNonBlank(aiProfile.getString("name"), ""));
        profile.put("school", firstNonBlank(aiProfile.getString("college"), aiProfile.getString("school")));
        profile.put("major", aiProfile.getString("major"));
        profile.put("grade", aiProfile.getString("grade"));
        String intro = firstNonBlank(aiProfile.getString("intro"), aiProfile.getString("summary"));
        if (blank(intro)) {
            intro = aiProfile.getString("researchDirection");
        }
        profile.put("bio", intro);
        if (aiProfile.getJSONArray("skillTags") != null) {
            profile.put("tags", aiProfile.getJSONArray("skillTags"));
        } else if (aiProfile.getJSONArray("keywords") != null) {
            profile.put("tags", aiProfile.getJSONArray("keywords"));
        } else if (aiProfile.getJSONArray("tags") != null) {
            profile.put("tags", aiProfile.getJSONArray("tags"));
        }
        return profile;
    }


    private void recommendTopics(JSONObject args) {
        String studentNo = firstNonBlank(readText(args, "studentNo", "fk_b616_student_no", "b616_textfield"), getParam("studentNo"));
        String need = firstNonBlank(readText(args, "need", "text", "query"), "");
        JSONObject payload = args.getJSONObject("payload");
        if (payload != null && blank(need)) {
            need = firstNonBlank(payload.getString("need"), firstNonBlank(payload.getString("text"), payload.getString("query")));
        }
        ServiceResult result = recommendationService.recommendTopics(studentNo, need);
        pushResultAndDashboard(result);
    }
    private void joinProject(JSONObject args) {
        String studentNo = firstNonBlank(readText(args, "studentNo", "fk_b616_student_no", "b616_textfield"), getParam("studentNo"));
        JSONObject topic = args.getJSONObject("topic");
        if (topic == null) {
            topic = args.getJSONObject("data");
        }
        ServiceResult result = recommendationService.joinProject(studentNo, topic);
        pushResultAndDashboard(result);
    }


    private void roadshowAssistant(JSONObject args, String action) {
        String question = firstNonBlank(readText(args, "question", "query", "text"), defaultRoadshowQuestion(action));
        JSONObject fields = args.getJSONObject("fields");
        if (fields == null) {
            fields = args.getJSONObject("data");
        }
        JSONArray messages = args.getJSONArray("agentMessages");
        JSONObject data = args.getJSONObject("data");
        if (messages == null && data != null) {
            messages = data.getJSONArray("agentMessages");
        }
        ServiceResult result = roadshowService.chatWithAssistant(
                firstNonBlank(readText(args, "studentNo", "fk_b616_student_no", "b616_textfield"), getParam("studentNo")),
                firstNonBlank(readText(args, "projectNo", "fk_b616_project_no", "b616_textfield1"), getParam("projectNo")),
                question,
                fields,
                messages);
        result.put("frontAction", action);
        pushResultAndDashboard(result);
    }

    private String defaultRoadshowQuestion(String action) {
        if ("roadshowAgentScore".equals(action)) {
            return "Please score the current roadshow materials and give improvement suggestions.";
        }
        return "Please review the current roadshow training record and suggest the next practice plan.";
    }

    private void saveRoadshow(JSONObject args, boolean submit) {
        JSONObject fields = args.getJSONObject("fields");
        if (fields == null) {
            fields = args.getJSONObject("data");
        }
        ServiceResult result = roadshowService.saveRoadshowDrill(
                firstNonBlank(readText(args, "studentNo", "fk_b616_student_no", "b616_textfield"), getParam("studentNo")),
                firstNonBlank(readText(args, "projectNo", "fk_b616_project_no", "b616_textfield1"), getParam("projectNo")),
                fields,
                submit);
        pushResultAndDashboard(result);
    }

    private void missingAgent(String action, String workflowKey, String message) {
        ServiceResult result = ServiceResult.fail(message)
                .put("frontAction", action)
                .put("missingAgent", workflowKey)
                .put("agentRequired", true);
        pushResultAndDashboard(result);
    }

    private void pushResultAndDashboard(ServiceResult result) {
        Map<String, Object> data = new HashMap<String, Object>();
        data.put("result", result);
        data.put("dashboard", dashboardService.getStudentDashboard(getParam("studentNo"), getParam("projectNo")));
        setCurrentControlData(data);
        if (result.isSuccess()) {
            this.getView().showSuccessNotification(result.getMessage());
        } else {
            this.getView().showMessage(result.getMessage());
        }
    }

    private void pushData(String reason) {
        Map<String, Object> data = new HashMap<String, Object>();
        data.put("reason", reason);
        data.put("dashboard", dashboardService.getStudentDashboard(getParam("studentNo"), getParam("projectNo")));
        setCurrentControlData(data, !"load".equals(reason));
    }

    private void acknowledge(String action, String message) {
        Map<String, Object> data = new HashMap<String, Object>();
        data.put("success", true);
        data.put("action", action);
        data.put("message", message);
        data.put("dashboard", dashboardService.getStudentDashboard(getParam("studentNo"), getParam("projectNo")));
        setCurrentControlData(data);
        this.getView().showSuccessNotification(message);
    }

    private boolean isUiOnlyEvent(String action) {
        return "selectProject".equals(action)
                || "selectOption".equals(action)
                || "attachFile".equals(action)
                || "viewAllRecords".equals(action)
                || "downloadRecord".equals(action)
                || "previewRecord".equals(action)
                || "removeSkillTag".equals(action)
                || "addSkillTag".equals(action)
                || "requestProjectDirection".equals(action)
                || "profileTab".equals(action)
                || "updateProject".equals(action)
                || "tagClick".equals(action)

                || "refreshPortrait".equals(action)
                || "viewTopicDetail".equals(action)
                || "selectMentorFeedbackProject".equals(action)
                || "selectFeedback".equals(action)
                || "filterFeedback".equals(action)
                || "startEditReply".equals(action)
                || "saveStudentReply".equals(action)
                || "mentorFeedbackAskAgent".equals(action)
                || "selectRoadshowProject".equals(action)
                || "setRoadshowPanel".equals(action)
                || "removeRoadshowMaterial".equals(action)
                || "removeMaterial".equals(action)
                || "roadshowMaterialSelected".equals(action)
                || "pickFile".equals(action);
    }

    private void setCurrentControlData(Object data) {
        setCurrentControlData(data, true);
    }

    private void setCurrentControlData(Object data, boolean warnWhenMissing) {
        CustomControl control = findCurrentControl();
        if (control != null) {
            control.setData(data);
        } else if (warnWhenMissing) {
            // The plugin can be mounted on host pages without a custom control; keep silent in that case.
        }
    }

    private CustomControl findCurrentControl() {
        String[] keys = new String[] {
                currentCustomControlKey,
                B616PageConstants.CTRL_STUDENT_DASHBOARD,
                B616PageConstants.CTRL_BP_GENERATOR,
                B616PageConstants.CTRL_CAMP_DASHBOARD,
                B616PageConstants.CTRL_APP_HOME,
                B616PageConstants.CTRL_MENTOR_FEEDBACK,
                B616PageConstants.CTRL_ROADSHOW,
                B616PageConstants.CTRL_TOPIC_RECOMMENDATION,
                "studentaidashboard",
                "studentaidashboard1",
                "b616_student_dashboard",
                "b616_studentaidashboard",
                "b616_studentaidashboard1",
                "studentdashboard",
                "student_dashboard",
                "studentworkbench",
                "b616_studentworkbench",
                "customcontrol",
                "customcontrol1",
                "customcontrolap",
                "b616_customcontrol",
                "b616_customcontrol1",
                "mentor_feedback_student",
                "mentor_feedback_student1",
                "b616_mentorfeedback",
                "b616_mentor_feedback_student",
                "roadshow_drill_student",
                "b616_roadshow",
                "b616_roadshow_drill_student",
                "topicrecommendation",
                "topcirecommendation",
                "topic_recommendation",
                "b616_topicrecommendation",
                "bpgenerator",
                "b616_bpgenerator",
                "b616_helloworld" };
        for (int i = 0; i < keys.length; i++) {
            CustomControl control = this.getView().getControl(keys[i]);
            if (control != null) {
                return control;
            }
        }
        return null;
    }

    private JSONObject parseArgs(String eventArgs) {
        if (eventArgs == null || eventArgs.trim().length() == 0) {
            return new JSONObject();
        }
        try {
            return JSON.parseObject(eventArgs);
        } catch (Exception ex) {
            JSONObject object = new JSONObject();
            object.put("raw", eventArgs);
            return object;
        }
    }

    private String readText(JSONObject args, String preferred, String alias1, String alias2) {
        String value = args.getString(preferred);
        if (!blank(value)) {
            return value;
        }
        value = args.getString(alias1);
        if (!blank(value)) {
            return value;
        }
        value = args.getString(alias2);
        if (!blank(value)) {
            return value;
        }
        JSONObject data = args.getJSONObject("data");
        if (data != null) {
            value = firstNonBlank(data.getString(preferred), firstNonBlank(data.getString(alias1), data.getString(alias2)));
            if (!blank(value)) {
                return value;
            }
        }
        JSONObject fields = args.getJSONObject("fields");
        if (fields != null) {
            value = firstNonBlank(fields.getString(preferred), firstNonBlank(fields.getString(alias1), fields.getString(alias2)));
            if (!blank(value)) {
                return value;
            }
        }
        return "";
    }

    private String getParam(String key) {
        FormShowParameter parameter = this.getView().getFormShowParameter();
        return parameter == null ? null : parameter.getCustomParam(key);
    }

    private String formId(String target) {
        if (B616PageConstants.TARGET_DASHBOARD.equals(target)) return B616PageConstants.FORM_STUDENT_DASHBOARD;
        if (B616PageConstants.TARGET_BP.equals(target)) return B616PageConstants.FORM_BP_GENERATOR;
        if (B616PageConstants.TARGET_CAMP_DASHBOARD.equals(target)) return B616PageConstants.FORM_CAMP_DASHBOARD;
        if (B616PageConstants.TARGET_APP_HOME.equals(target)) return B616PageConstants.FORM_APP_HOME;
        if (B616PageConstants.TARGET_FEEDBACK.equals(target)) return B616PageConstants.FORM_MENTOR_FEEDBACK;
        if (B616PageConstants.TARGET_ROADSHOW.equals(target)) return B616PageConstants.FORM_ROADSHOW;
        if (B616PageConstants.TARGET_RECOMMENDATION.equals(target)) return B616PageConstants.FORM_TOPIC_RECOMMENDATION;
        return null;
    }

    private String firstNonBlank(String first, String second) {
        return first != null && first.trim().length() > 0 ? first : second;
    }

    private boolean blank(String value) {
        return value == null || value.trim().length() == 0;
    }
}


