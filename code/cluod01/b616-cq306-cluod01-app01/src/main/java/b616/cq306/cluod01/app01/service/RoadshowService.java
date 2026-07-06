package b616.cq306.cluod01.app01.service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import b616.cq306.cluod01.app01.constant.B616FieldConstants;
import b616.cq306.cluod01.app01.dto.ServiceResult;
import kd.ai.sdk.SDKClient;
import kd.ai.sdk.model.agent.AgentMessage;
import kd.ai.sdk.model.agent.RunFlowRequest;
import kd.bos.dataentity.entity.DynamicObject;
import kd.bos.orm.query.QCP;
import kd.bos.orm.query.QFilter;
import kd.bos.servicehelper.BusinessDataServiceHelper;
import kd.bos.servicehelper.DispatchServiceHelper;

public class RoadshowService {

    private static final String ROADSHOW_ASSISTANT_ID = "2513256407902478344";
    private static final String ROADSHOW_ASSISTANT_NUMBER = "ASS-047C93";
    private static final String ROADSHOW_FLOW_NAME_KEYWORD = "\u8def\u6f14\u89e3\u6790";
    private static final String FIELD_ROUND_NO = "b616_integerfield";
    private static final String FIELD_LOGIC_SCORE = "b616_integerfield1";
    private static final String FIELD_EXPRESSION_SCORE = "b616_integerfield2";
    private static final String FIELD_PPT_SCORE = "b616_integerfield3";
    private static final String FIELD_INNOVATION_SCORE = "b616_integerfield4";
    private static final String FIELD_RESPONSE_SCORE = "b616_integerfield5";
    private static final String FIELD_FEEDBACK = "b616_textareafield";
    private static final String FIELD_ROADSHOW_TEXT = "b616_textareafield1";
    private static final String FIELD_PPT_SUMMARY = "b616_textareafield2";
    private static final String FIELD_QA_TEXT = "b616_textareafield3";
    private static final String FIELD_AI_BASIS = "b616_textareafield4";
    private static final String FIELD_AI_SUGGESTION = "b616_textareafield5";

    private final ProjectStatusService projectStatusService = new ProjectStatusService();
    private final SDKClient aiClient = SDKClient.create();

    public ServiceResult saveRoadshowDrill(String studentNo, String projectNo, JSONObject fields, boolean submit) {
        studentNo = projectStatusService.normalizeStudentNo(studentNo);
        projectNo = projectStatusService.normalizeProjectNo(studentNo, projectNo);
        if (B616DataHelper.blank(projectNo)) {
            return ServiceResult.fail("保存路演训练失败：未找到当前项目");
        }
        if (fields == null) {
            fields = new JSONObject();
        }

        DynamicObject drill = findOrCreate(fields.getString("billno"));
        String billno = B616DataHelper.text(drill, B616FieldConstants.BILLNO);
        if (B616DataHelper.blank(billno)) {
            billno = B616DataHelper.newBillNo("RD");
            drill.set(B616FieldConstants.BILLNO, billno);
        }

        drill.set(B616FieldConstants.ROADSHOW_STUDENT_NO, studentNo);
        drill.set(B616FieldConstants.ROADSHOW_PROJECT_NO, projectNo);
        drill.set(B616FieldConstants.ROADSHOW_TITLE, first(fields.getString("fk_b616_drill_title"),
                fields.getString("b616_textfield2"), "路演模拟训练"));
        drill.set(B616FieldConstants.ROADSHOW_TIME, B616DataHelper.now());
        drill.set(B616FieldConstants.ROADSHOW_STATUS, submit ? "已提交" : "草稿");
        drill.set(B616FieldConstants.ROADSHOW_ANALYSIS_STATUS, submit ? "待AI评分" : "未提交");
        drill.set(B616FieldConstants.ROADSHOW_SCORE, fields.getInteger("fk_b616_overall_score") == null
                ? fields.getIntValue("b616_integerfield6")
                : fields.getIntValue("fk_b616_overall_score"));
        B616DataHelper.save(B616FieldConstants.ROADSHOW_DRILL, drill);

        ServiceResult status = projectStatusService.refreshProjectStatus(studentNo, projectNo,
                submit ? "submitRoadshowDrill" : "saveRoadshowDrill", "roadshow", billno);
        return ServiceResult.ok(submit ? "路演训练已提交，等待AI评分工作流" : "路演训练草稿已保存")
                .put("drillNo", billno)
                .put("agentRequired", submit)
                .put("missingAgent", submit ? "roadshow_score_workflow" : "")
                .put("status", status.getData());
    }

    public ServiceResult scoreWithWorkflow(String studentNo, String projectNo, JSONObject fields, JSONArray materials,
            JSONArray messages) {
        studentNo = projectStatusService.normalizeStudentNo(studentNo);
        projectNo = projectStatusService.normalizeProjectNo(studentNo, projectNo);
        if (fields == null) {
            fields = new JSONObject();
        }
        if (B616DataHelper.blank(projectNo)) {
            return ServiceResult.fail("Roadshow workflow call failed: projectNo is empty.")
                    .put("agentMessages", normalizeMessages(messages, "Roadshow workflow call failed: projectNo is empty."));
        }

        JSONArray nextMessages = withoutPending(messages);
        String traceId = "ROADSHOW_SCORE_" + System.currentTimeMillis();
        String pptSummary = firstNonBlank(materialText(materials, "ppt"), fields.getString("ppt_summary"));
        String roadshowText = firstNonBlank(materialText(materials, "plan"), fields.getString("roadshow_text"));
        String reportText = firstNonBlank(materialText(materials, "report"), fields.getString("report_text"));
        String qaText = firstNonBlank(materialText(materials, "qa"), fields.getString("qa_text"));
        String materialSummary = firstNonBlank(fields.getString("uploaded_file_summary"), materialSummary(materials));
        String materialSource = firstNonBlank(fields.getString("material_source"), "student_upload");

        try {
            String processNumber = firstNonBlank(fields.getString("workflowNumber"), resolveRoadshowProcessNumber());
            if (B616DataHelper.blank(processNumber)) {
                throw new IllegalStateException("Roadshow analysis workflow number not found. Please check task flow name contains roadshow analysis or pass workflowNumber.");
            }

            Map<String, String> vars = new HashMap<String, String>();
            vars.put("traceId", traceId);
            vars.put("student_no", studentNo);
            vars.put("studentNo", studentNo);
            vars.put("project_no", projectNo);
            vars.put("projectNo", projectNo);
            vars.put("roadshow_text", roadshowText);
            vars.put("ppt_summary", pptSummary);
            vars.put("report_text", reportText);
            vars.put("qa_text", qaText);
            vars.put("uploaded_file_summary", materialSummary);
            vars.put("material_source", materialSource);

            String query = firstNonBlank(roadshowText, firstNonBlank(pptSummary, firstNonBlank(reportText, qaText)));
            if (B616DataHelper.blank(query)) {
                query = materialSummary;
            }
            if (B616DataHelper.blank(query)) {
                query = "Score the current roadshow materials.";
            }

            String latestBeforeFlow = latestRoadshowBillno(studentNo, projectNo);
            RunFlowRequest request = RunFlowRequest.builder()
                    .traceId(traceId)
                    .flowNumber(processNumber)
                    .query(query)
                    .params(vars)
                    .build();

            final StringBuilder chatText = new StringBuilder();
            final JSONObject endOutput = new JSONObject();
            System.out.println("[B616_ROADSHOW_SCORE] runFlow traceId=" + traceId + ", flowNumber=" + processNumber);
            aiClient.getAgentService().runFlow(request).forEach(message -> collectFlowMessage(traceId, message, chatText, endOutput));

            String raw = firstNonBlank(extractFlowText(endOutput), chatText.toString());
            JSONObject score = parseScoreJson(raw);
            String latestAfterFlow = latestRoadshowBillno(studentNo, projectNo);
            String drillNo = firstNonBlank(firstNonBlank(latestAfterFlow, latestBeforeFlow),
                    firstNonBlank(fields.getString("billno"), score.getString("drill_no")));

            String answer = firstNonBlank(score.getString("drill_feedback"), score.getString("feedback"));
            answer = firstNonBlank(answer, score.getString("suggestion"));
            if (B616DataHelper.blank(answer)) {
                answer = "Roadshow AI scoring completed.";
            }
            JSONObject agent = new JSONObject();
            agent.put("role", "agent");
            agent.put("time", nowShort());
            agent.put("text", answer);
            nextMessages.add(agent);
            return ServiceResult.ok("Roadshow AI workflow scored successfully.")
                    .put("studentNo", studentNo)
                    .put("projectNo", projectNo)
                    .put("traceId", traceId)
                    .put("workflowCalled", true)
                    .put("workflowNumber", processNumber)
                    .put("workflowResult", endOutput)
                    .put("aiRaw", raw)
                    .put("roadshowScore", score)
                    .put("drillNo", drillNo)
                    .put("roadshowAgentAnswer", answer)
                    .put("agentMessages", nextMessages);
        } catch (Throwable ex) {
            String detail = ex.getMessage();
            String message = "Roadshow workflow call failed: " + (B616DataHelper.blank(detail) ? ex.getClass().getName() : detail);
            JSONObject agent = new JSONObject();
            agent.put("role", "agent");
            agent.put("time", nowShort());
            agent.put("text", message);
            agent.put("error", true);
            nextMessages.add(agent);
            return ServiceResult.fail(message)
                    .put("studentNo", studentNo)
                    .put("projectNo", projectNo)
                    .put("traceId", traceId)
                    .put("workflowCalled", true)
                    .put("agentMessages", nextMessages)
                    .put("error", ex.getClass().getName() + ": " + ex.getMessage());
        }
    }


    public ServiceResult chatWithAssistant(String studentNo, String projectNo, String question, JSONObject fields, JSONArray messages) {
        studentNo = projectStatusService.normalizeStudentNo(studentNo);
        projectNo = projectStatusService.normalizeProjectNo(studentNo, projectNo);
        question = safe(question);
        if (B616DataHelper.blank(question)) {
            return ServiceResult.fail("Roadshow assistant question is empty.")
                    .put("agentMessages", normalizeMessages(messages, "Please enter a question first."));
        }
        JSONArray nextMessages = withoutPending(messages);
        try {
            String answer = callAssistant(studentNo, projectNo, question, fields);
            if (B616DataHelper.blank(answer)) {
                answer = "The assistant returned an empty response. Please try again.";
            }
            JSONObject agent = new JSONObject();
            agent.put("role", "agent");
            agent.put("time", nowShort());
            agent.put("text", answer);
            nextMessages.add(agent);
            return ServiceResult.ok("Roadshow assistant replied.")
                    .put("studentNo", studentNo)
                    .put("projectNo", projectNo)
                    .put("assistantId", ROADSHOW_ASSISTANT_ID)
                    .put("assistantNumber", ROADSHOW_ASSISTANT_NUMBER)
                    .put("roadshowAgentAnswer", answer)
                    .put("agentMessages", nextMessages);
        } catch (Throwable ex) {
            String message = "路演助手暂时获取失败，请稍后再试。";
            JSONObject agent = new JSONObject();
            agent.put("role", "agent");
            agent.put("time", nowShort());
            agent.put("text", message);
            agent.put("error", true);
            nextMessages.add(agent);
            return ServiceResult.fail(message)
                    .put("studentNo", studentNo)
                    .put("projectNo", projectNo)
                    .put("assistantId", ROADSHOW_ASSISTANT_ID)
                    .put("assistantNumber", ROADSHOW_ASSISTANT_NUMBER)
                    .put("agentMessages", nextMessages)
                    .put("error", ex.getClass().getName() + ": " + ex.getMessage());
        }
    }

    private String callAssistant(String studentNo, String projectNo, String question, JSONObject fields) {
        try {
            return callAssistant(studentNo, projectNo, question, fields, "AGENT");
        } catch (RuntimeException ex) {
            return callAssistant(studentNo, projectNo, question, fields, "PROCESS");
        }
    }

    private String callAssistant(String studentNo, String projectNo, String question, JSONObject fields, String skillType) {
        Map<String, String> inputParams = new HashMap<String, String>();
        inputParams.put("studentNo", studentNo);
        inputParams.put("projectNo", projectNo);
        inputParams.put("page", "roadshow_drill_student");
        inputParams.put("fields", JSON.toJSONString(fields == null ? new JSONObject() : fields));

        Map<String, Object> message = new HashMap<String, Object>();
        message.put("skillNumber", ROADSHOW_ASSISTANT_NUMBER);
        message.put("skillType", skillType);
        message.put("query", question);
        message.put("inputParams", inputParams);

        Map<String, Object> params = new HashMap<String, Object>();
        params.put("sessionId", platformSessionId(studentNo, projectNo));
        params.put("chatTraceId", traceId(studentNo, projectNo));
        params.put("message", message);

        Object response = DispatchServiceHelper.invokeBizService("ai", "gai", "GaiService", "chat", JSON.toJSONString(params));
        return extractAssistantText(response);
    }

    private String platformSessionId(String studentNo, String projectNo) {
        String localSessionId = sessionId(studentNo, projectNo);
        try {
            Object response = DispatchServiceHelper.invokeBizService("ai", "gai", "GaiSDKService", "getOrCreateSession",
                    localSessionId, Long.valueOf(ROADSHOW_ASSISTANT_ID));
            String sessionId = extractSessionId(response);
            if (!B616DataHelper.blank(sessionId)) {
                return sessionId;
            }
        } catch (Throwable ex) {
            // Fallback to the lower-level GaiService session API used by older environments.
        }

        Map<String, Object> params = new HashMap<String, Object>();
        params.put("assistantId", Long.valueOf(ROADSHOW_ASSISTANT_ID));
        params.put("clientType", "B616");
        Object response = DispatchServiceHelper.invokeBizService("ai", "gai", "GaiService", "newSession", JSON.toJSONString(params));
        String sessionId = extractSessionId(response);
        if (B616DataHelper.blank(sessionId)) {
            throw new IllegalStateException("AI session create failed.");
        }
        return sessionId;
    }

    private String extractSessionId(Object response) {
        if (response == null) {
            return "";
        }
        if (response instanceof String) {
            String raw = safe((String) response);
            if (looksJson(raw)) {
                Object parsed = JSON.parse(raw);
                if (parsed instanceof JSONObject) {
                    return extractSessionId(parsed);
                }
            }
            return raw;
        }
        Object json = JSON.toJSON(response);
        if (json instanceof JSONObject) {
            JSONObject object = (JSONObject) json;
            ensureSuccess(object);
            String sessionId = object.getString("sessionId");
            if (!B616DataHelper.blank(sessionId)) {
                return sessionId;
            }
            sessionId = object.getString("id");
            if (!B616DataHelper.blank(sessionId)) {
                return sessionId;
            }
            Object dataValue = object.get("data");
            if (dataValue instanceof String) {
                String data = safe((String) dataValue);
                if (looksJson(data)) {
                    return extractSessionId(JSON.parseObject(data));
                }
                return data;
            }
            if (dataValue instanceof JSONObject) {
                return extractSessionId(dataValue);
            }
        }
        return "";
    }

    private String extractAssistantText(Object response) {
        if (response == null) {
            return "";
        }
        if (response instanceof String) {
            String raw = safe((String) response);
            if (looksJson(raw)) {
                Object parsed = JSON.parse(raw);
                if (parsed instanceof JSONObject) {
                    return extractAssistantText(parsed);
                }
            }
            return raw;
        }
        Object json = JSON.toJSON(response);
        if (json instanceof JSONObject) {
            JSONObject object = (JSONObject) json;
            ensureSuccess(object);
            String text = findText(object);
            return B616DataHelper.blank(text) ? "" : text;
        }
        return JSON.toJSONString(response);
    }

    private void ensureSuccess(JSONObject object) {
        if (object == null) {
            return;
        }
        String errorCode = object.getString("errorCode");
        Boolean success = object.getBoolean("success");
        if (!B616DataHelper.blank(errorCode) || Boolean.FALSE.equals(success)) {
            String message = object.getString("message");
            if (B616DataHelper.blank(message)) {
                message = object.getString("errorMsg");
            }
            throw new IllegalStateException(B616DataHelper.blank(message) ? "AI service returned an error." : message);
        }
    }

    private String findText(JSONObject object) {
        if (object == null) {
            return "";
        }
        String[] keys = new String[] { "content", "answer", "text", "llmValue", "result", "output", "message" };
        for (int i = 0; i < keys.length; i++) {
            String value = object.getString(keys[i]);
            if (!B616DataHelper.blank(value)) {
                return value;
            }
        }
        JSONObject data = object.getJSONObject("data");
        String nested = findText(data);
        if (!B616DataHelper.blank(nested)) {
            return nested;
        }
        JSONArray messages = object.getJSONArray("messages");
        if (messages != null && !messages.isEmpty()) {
            for (int i = messages.size() - 1; i >= 0; i--) {
                String value = findText(messages.getJSONObject(i));
                if (!B616DataHelper.blank(value)) {
                    return value;
                }
            }
        }
        return "";
    }

    private void collectFlowMessage(String traceId, AgentMessage message, StringBuilder chatText, JSONObject endOutput) {
        if (message == null) {
            return;
        }
        System.out.println("[B616_ROADSHOW_SCORE] flow message traceId=" + traceId + ", type=" + message.getDataType());
        if (message.isError()) {
            String error = message.getErrorData() == null ? message.toString() : message.getErrorData().getDesc();
            throw new IllegalStateException(error);
        }
        if (message.isChat() && message.getChatData() != null) {
            chatText.append(message.getChatData().getMessage());
        }
        if (message.isEndOutput() && message.getEndOutputData() != null && message.getEndOutputData().getOutput() != null) {
            endOutput.putAll(message.getEndOutputData().getOutput());
        }
    }

    private String resolveRoadshowProcessNumber() {
        try {
            DynamicObject process = BusinessDataServiceHelper.loadSingle("gai_process", "number,name",
                    new QFilter[] { new QFilter("name", QCP.like, "%" + ROADSHOW_FLOW_NAME_KEYWORD + "%") });
            if (process != null) {
                return B616DataHelper.text(process, "number");
            }
        } catch (Throwable ex) {
            System.out.println("[B616_ROADSHOW_SCORE] resolve process failed: " + ex.getMessage());
        }
        return "";
    }

    private String extractFlowText(JSONObject resultJson) {
        if (resultJson == null) {
            return "";
        }
        JSONObject data = resultJson.getJSONObject("data");
        if (data == null) {
            data = resultJson;
        }
        String value = firstNonBlank(data.getString("score_json"), data.getString("scoreJson"));
        value = firstNonBlank(value, data.getString("analysis_json"));
        value = firstNonBlank(value, data.getString("analysisJson"));
        value = firstNonBlank(value, data.getString("prompt_output"));
        value = firstNonBlank(value, data.getString("ai_result"));
        value = firstNonBlank(value, data.getString("result"));
        value = firstNonBlank(value, data.getString("output"));
        value = firstNonBlank(value, data.getString("llmValue"));
        value = firstNonBlank(value, data.getString("message"));
        return B616DataHelper.blank(value) ? data.toJSONString() : value;
    }

    private JSONObject parseScoreJson(String raw) {
        String json = raw == null ? "" : raw.trim();
        if (json.startsWith("```")) {
            json = json.replaceFirst("^```[a-zA-Z]*\\s*", "").replaceFirst("\\s*```$", "").trim();
        }
        int start = json.indexOf('{');
        int end = json.lastIndexOf('}');
        if (start >= 0 && end > start) {
            json = json.substring(start, end + 1);
        }
        JSONObject score = new JSONObject();
        if (!B616DataHelper.blank(json)) {
            try {
                score = JSON.parseObject(json);
            } catch (Exception ex) {
                score.put("rawPreview", B616DataHelper.left(raw, 180));
            }
        }
        normalizeScore(score);
        return score;
    }

    private void normalizeScore(JSONObject score) {
        score.put("logic_score", intValue(score, "logic_score", "logicScore", FIELD_LOGIC_SCORE));
        score.put("expression_score", intValue(score, "expression_score", "expressionScore", FIELD_EXPRESSION_SCORE));
        score.put("ppt_score", intValue(score, "ppt_score", "pptScore", FIELD_PPT_SCORE));
        score.put("innovation_score", intValue(score, "innovation_score", "innovationScore", FIELD_INNOVATION_SCORE));
        score.put("response_score", intValue(score, "response_score", "responseScore", FIELD_RESPONSE_SCORE));
        int overall = intValue(score, "overall_score", "overallScore", FIELD_OVERALL_ALIAS());
        if (overall <= 0) {
            overall = (score.getIntValue("logic_score") + score.getIntValue("expression_score")
                    + score.getIntValue("ppt_score") + score.getIntValue("innovation_score")
                    + score.getIntValue("response_score")) / 5;
        }
        score.put("overall_score", overall);
    }

    private String FIELD_OVERALL_ALIAS() {
        return B616FieldConstants.ROADSHOW_SCORE;
    }

    private DynamicObject saveScoreResult(String studentNo, String projectNo, JSONObject fields, JSONObject score,
            String preferredBillno, String roadshowText, String pptSummary, String reportText, String qaText) {
        DynamicObject drill = findOrCreate(firstNonBlank(preferredBillno,
                firstNonBlank(fields.getString("billno"), score.getString("drill_no"))));
        String billno = B616DataHelper.text(drill, B616FieldConstants.BILLNO);
        if (B616DataHelper.blank(billno)) {
            billno = firstNonBlank(score.getString("drill_no"), B616DataHelper.newBillNo("RD"));
            drill.set(B616FieldConstants.BILLNO, billno);
        }
        set(drill, B616FieldConstants.ROADSHOW_STUDENT_NO, studentNo);
        set(drill, B616FieldConstants.ROADSHOW_PROJECT_NO, projectNo);
        set(drill, B616FieldConstants.ROADSHOW_TITLE, firstNonBlank(score.getString("drill_title"),
                firstNonBlank(fields.getString("fk_b616_drill_title"), "Roadshow AI scoring")));
        set(drill, B616FieldConstants.ROADSHOW_TIME, firstNonBlank(score.getString("drill_time"), B616DataHelper.now()));
        set(drill, B616FieldConstants.ROADSHOW_STATUS, firstNonBlank(score.getString("drill_status"), "AI scored"));
        set(drill, B616FieldConstants.ROADSHOW_ANALYSIS_STATUS, "AI scored");
        set(drill, FIELD_ROUND_NO, intValue(score, "round_no", "roundNo", FIELD_ROUND_NO));
        set(drill, FIELD_LOGIC_SCORE, score.getIntValue("logic_score"));
        set(drill, FIELD_EXPRESSION_SCORE, score.getIntValue("expression_score"));
        //set(drill, FIELD_PPT_SCORE, score.getIntValue("ppt_score"));
        set(drill, FIELD_INNOVATION_SCORE, score.getIntValue("innovation_score"));
        set(drill, FIELD_RESPONSE_SCORE, score.getIntValue("response_score"));
        set(drill, B616FieldConstants.ROADSHOW_SCORE, score.getIntValue("overall_score"));
        set(drill, FIELD_FEEDBACK, firstNonBlank(score.getString("drill_feedback"),
                firstNonBlank(score.getString("feedback"), score.getString("suggestion"))));
        //set(drill, FIELD_ROADSHOW_TEXT, B616DataHelper.left(roadshowText, 4000));
       // set(drill, FIELD_PPT_SUMMARY, B616DataHelper.left(pptSummary, 4000));
        //set(drill, FIELD_QA_TEXT, B616DataHelper.left(firstNonBlank(qaText, reportText), 4000));
        //set(drill, FIELD_AI_BASIS, B616DataHelper.left(firstNonBlank(score.getString("score_basis"), score.getString("ai_basis")), 4000));
        set(drill, FIELD_AI_SUGGESTION, B616DataHelper.left(firstNonBlank(score.getString("optimization_suggestions"), score.getString("next_steps")), 4000));
        B616DataHelper.save(B616FieldConstants.ROADSHOW_DRILL, drill);
        return drill;
    }

    private String latestRoadshowBillno(String studentNo, String projectNo) {
        DynamicObject drill = B616DataHelper.first(B616FieldConstants.ROADSHOW_DRILL,
                "billno,createtime",
                new QFilter[] {
                        B616DataHelper.eq(B616FieldConstants.ROADSHOW_STUDENT_NO, studentNo),
                        B616DataHelper.eq(B616FieldConstants.ROADSHOW_PROJECT_NO, projectNo) },
                B616FieldConstants.CREATE_TIME + " desc");
        return B616DataHelper.text(drill, B616FieldConstants.BILLNO);
    }

    private int intValue(JSONObject object, String first, String second, String third) {
        if (object == null) {
            return 0;
        }
        return clamp(firstInt(object, first, firstInt(object, second, firstInt(object, third, 0))));
    }

    private int firstInt(JSONObject object, String key, int fallback) {
        if (object == null || B616DataHelper.blank(key)) {
            return fallback;
        }
        Object value = object.get(key);
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (value != null) {
            try {
                return Integer.parseInt(String.valueOf(value).replaceAll("[^0-9]", ""));
            } catch (Exception ignore) {
                return fallback;
            }
        }
        return fallback;
    }

    private int clamp(int score) {
        if (score < 0) {
            return 0;
        }
        if (score > 100) {
            return 100;
        }
        return score;
    }

    private void set(DynamicObject object, String field, Object value) {
        if (object == null || B616DataHelper.blank(field)) {
            return;
        }
        try {
            object.set(field, value);
        } catch (Throwable ignore) {
            // Some local forms may not contain every roadshow analysis field.
        }
    }

    private String materialText(JSONArray materials, String type) {
        if (materials == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < materials.size(); i++) {
            JSONObject item = materials.getJSONObject(i);
            if (item == null || !type.equals(item.getString("type"))) {
                continue;
            }
            String text = firstNonBlank(item.getString("contentText"), item.getString("text"));
            if (B616DataHelper.blank(text)) {
                text = extractFileText(item.getString("name"), item.getString("mimeType"), item.getString("fileBase64"));
            }
            if (B616DataHelper.blank(text)) {
                text = item.getString("summary");
            }
            if (!B616DataHelper.blank(text)) {
                if (builder.length() > 0) {
                    builder.append("\n\n");
                }
                builder.append("[").append(item.getString("name")).append("]\n").append(text);
            }
        }
        return B616DataHelper.left(builder.toString(), 12000);
    }

    private String materialSummary(JSONArray materials) {
        if (materials == null || materials.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < materials.size(); i++) {
            JSONObject item = materials.getJSONObject(i);
            if (item == null) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append("; ");
            }
            builder.append(item.getString("type")).append(":")
                    .append(item.getString("name")).append("(")
                    .append(item.getString("sizeText")).append(")");
        }
        return builder.toString();
    }

    private String extractFileText(String fileName, String fileType, String fileBase64) {
        if (B616DataHelper.blank(fileBase64)) {
            return "";
        }
        String lower = (safe(fileName) + " " + safe(fileType)).toLowerCase();
        if (lower.indexOf(".docx") >= 0 || lower.indexOf("wordprocessingml.document") >= 0) {
            return extractZipXmlText(fileBase64, "word/document.xml");
        }
        if (lower.indexOf(".pptx") >= 0 || lower.indexOf("presentationml.presentation") >= 0) {
            return extractPptxText(fileBase64);
        }
        return "";
    }

    private String extractPptxText(String fileBase64) {
        try {
            byte[] bytes = Base64.getDecoder().decode(fileBase64);
            ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes));
            ZipEntry entry;
            StringBuilder builder = new StringBuilder();
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if (name != null && name.startsWith("ppt/slides/slide") && name.endsWith(".xml")) {
                    if (builder.length() > 0) {
                        builder.append("\n\n");
                    }
                    builder.append(xmlToText(readZipEntry(zip)));
                }
            }
            return builder.toString().trim();
        } catch (Throwable ignore) {
            return "";
        }
    }

    private String extractZipXmlText(String fileBase64, String targetEntry) {
        try {
            byte[] bytes = Base64.getDecoder().decode(fileBase64);
            ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes));
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (targetEntry.equals(entry.getName())) {
                    return xmlToText(readZipEntry(zip));
                }
            }
        } catch (Throwable ignore) {
            return "";
        }
        return "";
    }

    private String readZipEntry(ZipInputStream zip) throws java.io.IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int len;
        while ((len = zip.read(buffer)) >= 0) {
            out.write(buffer, 0, len);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private String xmlToText(String xml) {
        if (xml == null) {
            return "";
        }
        String value = xml.replaceAll("</a:p>|</w:p>", "\n")
                .replaceAll("<[^>]+>", "")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&apos;", "'");
        return value.replaceAll("[ \\t\\f\\r]+", " ").replaceAll("\\n{3,}", "\\n\\n").trim();
    }

    private JSONArray withoutPending(JSONArray messages) {
        JSONArray result = new JSONArray();
        if (messages == null) {
            return result;
        }
        for (int i = 0; i < messages.size(); i++) {
            JSONObject item = messages.getJSONObject(i);
            if (item != null && !item.getBooleanValue("pending")) {
                result.add(item);
            }
        }
        return result;
    }

    private JSONArray normalizeMessages(JSONArray messages, String fallback) {
        JSONArray result = withoutPending(messages);
        JSONObject agent = new JSONObject();
        agent.put("role", "agent");
        agent.put("time", nowShort());
        agent.put("text", fallback);
        result.add(agent);
        return result;
    }

    private String sessionId(String studentNo, String projectNo) {
        return ("b616_roadshow_" + safe(studentNo) + "_" + safe(projectNo)).replaceAll("[^A-Za-z0-9_\\-]", "_");
    }

    private String traceId(String studentNo, String projectNo) {
        return sessionId(studentNo, projectNo) + "_" + System.currentTimeMillis();
    }

    private String nowShort() {
        java.text.SimpleDateFormat format = new java.text.SimpleDateFormat("HH:mm");
        return format.format(new java.util.Date());
    }

    private String safe(String value) {
        return value == null ? "" : value.trim();
    }

    private boolean looksJson(String value) {
        return !B616DataHelper.blank(value) && value.startsWith("{") && value.endsWith("}");
    }

    private DynamicObject findOrCreate(String billno) {
        if (!B616DataHelper.blank(billno)) {
            DynamicObject drill = B616DataHelper.first(B616FieldConstants.ROADSHOW_DRILL,
                    "id,billno,b616_textfield,b616_textfield1,b616_textfield2,b616_textfield3,b616_textfield4,b616_textfield9,b616_integerfield,b616_integerfield1,b616_integerfield2,b616_integerfield3,b616_integerfield4,b616_integerfield5,b616_integerfield6,b616_textareafield,b616_textareafield1,b616_textareafield2,b616_textareafield3,b616_textareafield4,b616_textareafield5,createtime",
                    new kd.bos.orm.query.QFilter[] { B616DataHelper.eq(B616FieldConstants.BILLNO, billno) }, null);
            if (drill != null) {
                return drill;
            }
        }
        return B616DataHelper.newObject(B616FieldConstants.ROADSHOW_DRILL);
    }

    private String first(String first, String second, String fallback) {
        if (!B616DataHelper.blank(first)) {
            return first;
        }
        if (!B616DataHelper.blank(second)) {
            return second;
        }
        return fallback;
    }

    private String firstNonBlank(String first, String second) {
        return !B616DataHelper.blank(first) ? first : safe(second);
    }
}
