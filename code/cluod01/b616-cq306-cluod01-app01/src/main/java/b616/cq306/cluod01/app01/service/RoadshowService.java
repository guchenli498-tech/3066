package b616.cq306.cluod01.app01.service;

import java.util.HashMap;
import java.util.Map;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import b616.cq306.cluod01.app01.constant.B616FieldConstants;
import b616.cq306.cluod01.app01.dto.ServiceResult;
import kd.bos.dataentity.entity.DynamicObject;
import kd.bos.servicehelper.DispatchServiceHelper;

public class RoadshowService {

    private static final String ROADSHOW_ASSISTANT_ID = "2513256407902478344";
    private static final String ROADSHOW_ASSISTANT_NUMBER = "ASS-047C93";

    private final ProjectStatusService projectStatusService = new ProjectStatusService();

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
            String message = "AI assistant call failed: " + ex.getMessage();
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
        Map<String, Object> context = new HashMap<String, Object>();
        context.put("studentNo", studentNo);
        context.put("projectNo", projectNo);
        context.put("page", "roadshow_drill_student");
        context.put("fields", fields == null ? new JSONObject() : fields);

        Map<String, Object> message = new HashMap<String, Object>();
        message.put("skillId", ROADSHOW_ASSISTANT_NUMBER);
        message.put("skillNumber", ROADSHOW_ASSISTANT_NUMBER);
        message.put("skillType", "AGENT");
        message.put("query", question);
        message.put("inputParams", context);

        Map<String, Object> params = new HashMap<String, Object>();
        params.put("assistantId", Long.valueOf(ROADSHOW_ASSISTANT_ID));
        params.put("assistantNumber", ROADSHOW_ASSISTANT_NUMBER);
        params.put("sessionId", sessionId(studentNo, projectNo));
        params.put("message", message);
        params.put("query", question);
        params.put("pageContent", JSON.toJSONString(context));

        Object response = DispatchServiceHelper.invokeBizService("ai", "gai", "GaiService", "chat", params);
        return extractAssistantText(response);
    }

    private String extractAssistantText(Object response) {
        if (response == null) {
            return "";
        }
        if (response instanceof String) {
            return (String) response;
        }
        Object json = JSON.toJSON(response);
        if (json instanceof JSONObject) {
            String text = findText((JSONObject) json);
            return B616DataHelper.blank(text) ? ((JSONObject) json).toJSONString() : text;
        }
        return JSON.toJSONString(response);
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

    private String nowShort() {
        java.text.SimpleDateFormat format = new java.text.SimpleDateFormat("HH:mm");
        return format.format(new java.util.Date());
    }

    private String safe(String value) {
        return value == null ? "" : value.trim();
    }

    private DynamicObject findOrCreate(String billno) {
        if (!B616DataHelper.blank(billno)) {
            DynamicObject drill = B616DataHelper.first(B616FieldConstants.ROADSHOW_DRILL,
                    "id,billno,b616_textfield,b616_textfield1,b616_textfield2,b616_textfield3,b616_textfield4,b616_textfield9,b616_integerfield6,createtime",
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
}
