package b616.cq306.cluod01.app01.service;

import java.util.HashMap;
import java.util.Map;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import b616.cq306.cluod01.app01.constant.B616FieldConstants;
import b616.cq306.cluod01.app01.dto.ServiceResult;
import kd.ai.sdk.SDKClient;
import kd.ai.sdk.config.SDKConfig;
import kd.ai.sdk.model.assistant.ConversationMessage;
import kd.ai.sdk.model.assistant.ConversationRequest;
import kd.ai.sdk.model.assistant.SkillTypeEnum;
import kd.ai.sdk.model.agent.AgentMessage;
import kd.ai.sdk.model.agent.RunFlowRequest;
import kd.bos.dataentity.entity.DynamicObject;
import kd.bos.orm.query.QFilter;
import kd.bos.servicehelper.DispatchServiceHelper;

public class BpAssistantService {

    private static final String BP_ASSISTANT_ID = "2513256407902478344";
    private static final String BP_ASSISTANT_NUMBER = "ASS-047C93";
    private static final String BP_PROCESS_NUMBER = "process-260609C132943A";

    private final ProjectStatusService projectStatusService = new ProjectStatusService();
    private final SDKClient aiClient = SDKClient.create();


    public ServiceResult generateBpWithWorkflow(String studentNo, String projectNo, JSONObject payload, JSONArray messages) {
        studentNo = projectStatusService.normalizeStudentNo(studentNo);
        projectNo = projectStatusService.normalizeProjectNo(studentNo, projectNo);
        JSONArray nextMessages = withoutPending(messages);
        if (B616DataHelper.blank(projectNo)) {
            return ServiceResult.fail("BP workflow call failed: projectNo is empty.")
                    .put("studentNo", studentNo)
                    .put("projectNo", projectNo)
                    .put("agentMessages", normalizeMessages(messages, "BP workflow call failed: projectNo is empty."));
        }
        try {
            String traceId = "BP_GENERATE_" + System.currentTimeMillis();
            JSONObject projectContext = buildProjectContext(studentNo, projectNo, payload);
            Map<String, String> vars = new HashMap<String, String>();
            vars.put("traceId", traceId);
            vars.put("student_no", studentNo);
            vars.put("studentNo", studentNo);
            vars.put("project_no", projectNo);
            vars.put("projectNo", projectNo);
            vars.put("project_name", projectContext.getString("projectName"));
            vars.put("projectName", projectContext.getString("projectName"));
            vars.put("project_title", projectContext.getString("projectName"));
            vars.put("projectTitle", projectContext.getString("projectName"));
            vars.put("project_description", projectContext.getString("description"));
            vars.put("projectDescription", projectContext.getString("description"));
            vars.put("original_idea", projectContext.getString("originalIdea"));
            vars.put("projectOriginalIdea", projectContext.getString("originalIdea"));
            vars.put("ai_scheme", projectContext.getString("aiScheme"));
            vars.put("projectAiScheme", projectContext.getString("aiScheme"));
            vars.put("skill_direction", projectContext.getString("skillDirection"));
            vars.put("projectSkillDirection", projectContext.getString("skillDirection"));
            vars.put("current_direction", projectContext.getString("currentDirection"));
            vars.put("projectCurrentDirection", projectContext.getString("currentDirection"));
            vars.put("selectedProject", projectContext.toJSONString());
            vars.put("payload", JSON.toJSONString(payload == null ? new JSONObject() : payload));

            String query = enrichQuestion("Generate a complete BP for the selected project and return JSON only.", projectContext, "");
            RunFlowRequest request = RunFlowRequest.builder()
                    .traceId(traceId)
                    .flowNumber(BP_PROCESS_NUMBER)
                    .query(query)
                    .params(vars)
                    .build();
            final StringBuilder chatText = new StringBuilder();
            final JSONObject endOutput = new JSONObject();
            System.out.println("[B616_BP_GENERATE] runFlow traceId=" + traceId + ", flowNumber=" + BP_PROCESS_NUMBER + ", projectNo=" + projectNo);
            aiClient.getAgentService().runFlow(request).forEach(message -> collectFlowMessage(traceId, message, chatText, endOutput));
            String raw = firstNonBlank(extractFlowText(endOutput), chatText.toString());
            String draft = normalizeDraft(raw);
            JSONObject saved = latestBpRecord(projectNo, draft);
            JSONObject agent = new JSONObject();
            agent.put("role", "agent");
            agent.put("time", nowShort());
            agent.put("text", B616DataHelper.blank(raw) ? "BP workflow completed." : raw);
            nextMessages.add(agent);
            return ServiceResult.ok("BP workflow generated successfully.")
                    .put("studentNo", studentNo)
                    .put("projectNo", projectNo)
                    .put("traceId", traceId)
                    .put("workflowCalled", true)
                    .put("workflowNumber", BP_PROCESS_NUMBER)
                    .put("workflowResult", endOutput)
                    .put("aiRaw", raw)
                    .put("bpDraft", draft)
                    .put("bpRecord", saved)
                    .put("recordBillNo", saved.getString("billno"))
                    .put("agentMessages", nextMessages);
        } catch (Throwable ex) {
            String detail = ex.getMessage();
            String message = "BP workflow call failed: " + (B616DataHelper.blank(detail) ? ex.getClass().getName() : detail);
            JSONObject agent = new JSONObject();
            agent.put("role", "agent");
            agent.put("time", nowShort());
            agent.put("text", message);
            agent.put("error", true);
            nextMessages.add(agent);
            return ServiceResult.fail(message)
                    .put("studentNo", studentNo)
                    .put("projectNo", projectNo)
                    .put("workflowCalled", true)
                    .put("workflowNumber", BP_PROCESS_NUMBER)
                    .put("agentMessages", nextMessages)
                    .put("error", ex.getClass().getName() + ": " + ex.getMessage());
        }
    }
    public ServiceResult chatWithAssistant(String studentNo, String projectNo, String question,
            JSONObject payload, JSONArray messages) {
        studentNo = projectStatusService.normalizeStudentNo(studentNo);
        projectNo = projectStatusService.normalizeProjectNo(studentNo, projectNo);
        question = safe(question);
        if (B616DataHelper.blank(question)) {
            return ServiceResult.fail("请输入要和 BP 助手沟通的内容。")
                    .put("agentMessages", normalizeMessages(messages, "请输入要和 BP 助手沟通的内容。"));
        }

        JSONArray nextMessages = withoutPending(messages);
        if (payload == null) {
            payload = new JSONObject();
        }
        String currentDraft = firstNonBlank(payload.getString("lastDraft"), latestDraftFromMessages(nextMessages));
        if (isConfirmInstruction(question)) {
            if (B616DataHelper.blank(currentDraft)) {
                JSONObject agent = new JSONObject();
                agent.put("role", "agent");
                agent.put("time", nowShort());
                agent.put("text", "\u8fd8\u6ca1\u6709\u53ef\u4fdd\u5b58\u7684 BP \u8349\u7a3f\uff0c\u8bf7\u5148\u8ba9\u6211\u751f\u6210\u6216\u4fee\u6539\u4e00\u7248\u5185\u5bb9\u3002");
                nextMessages.add(agent);
                return ServiceResult.fail("\u8bf7\u5148\u751f\u6210 BP \u8349\u7a3f\u540e\u518d\u786e\u8ba4\u4fdd\u5b58\u3002")
                        .put("studentNo", studentNo)
                        .put("projectNo", projectNo)
                        .put("agentMessages", nextMessages);
            }
            JSONObject saved = saveFinalBp(studentNo, projectNo, currentDraft);
            JSONObject agent = new JSONObject();
            agent.put("role", "agent");
            agent.put("time", nowShort());
            agent.put("text", "\u5df2\u786e\u8ba4\u5e76\u4fdd\u5b58\u4e3a\u6700\u7ec8 BP\u3002\u4f60\u53ef\u4ee5\u5728\u53f3\u4fa7\u751f\u6210\u8bb0\u5f55\u91cc\u67e5\u770b\u6216\u4e0b\u8f7d\u3002");
            nextMessages.add(agent);
            return ServiceResult.ok("\u6700\u7ec8 BP \u5df2\u4fdd\u5b58")
                    .put("studentNo", studentNo)
                    .put("projectNo", projectNo)
                    .put("bpFinal", currentDraft)
                    .put("bpRecord", saved)
                    .put("recordBillNo", saved.getString("billno"))
                    .put("agentMessages", nextMessages);
        }
        try {
            String answer = callAssistant(studentNo, projectNo, question, payload);
            if (B616DataHelper.blank(answer)) {
                answer = "BP 助手暂时没有返回内容，请再试一次。";
            }
            String draft = normalizeDraft(answer);
            JSONObject saved = saveFinalBp(studentNo, projectNo, draft);
            JSONObject agent = new JSONObject();
            agent.put("role", "agent");
            agent.put("time", nowShort());
            agent.put("text", answer);
            nextMessages.add(agent);
            return ServiceResult.ok("BP 助手已回复。")
                    .put("studentNo", studentNo)
                    .put("projectNo", projectNo)
                    .put("assistantId", BP_ASSISTANT_ID)
                    .put("assistantNumber", BP_ASSISTANT_NUMBER)
                    .put("bpAgentAnswer", answer)
                    .put("bpDraft", draft)
                    .put("bpRecord", saved)
                    .put("recordBillNo", saved.getString("billno"))
                    .put("agentMessages", nextMessages);
        } catch (Throwable ex) {
            String detail = ex.getMessage();
            String message = "BP assistant call failed: " + (B616DataHelper.blank(detail) ? ex.getClass().getName() : detail);
            JSONObject agent = new JSONObject();
            agent.put("role", "agent");
            agent.put("time", nowShort());
            agent.put("text", message);
            agent.put("error", true);
            nextMessages.add(agent);
            return ServiceResult.fail(message)
                    .put("studentNo", studentNo)
                    .put("projectNo", projectNo)
                    .put("assistantId", BP_ASSISTANT_ID)
                    .put("assistantNumber", BP_ASSISTANT_NUMBER)
                    .put("agentMessages", nextMessages)
                    .put("error", ex.getClass().getName() + ": " + ex.getMessage());
        }
    }

    private String callAssistant(String studentNo, String projectNo, String question, JSONObject payload) {
        AssistantSession session = assistantSession(studentNo, projectNo);
        return callAssistant(studentNo, projectNo, question, payload, session);
    }

    private String callAssistant(String studentNo, String projectNo, String question, JSONObject payload, AssistantSession session) {
        JSONObject projectContext = buildProjectContext(studentNo, projectNo, payload);
        String previousDraft = payload == null ? "" : safe(payload.getString("lastDraft"));
        String enrichedQuestion = enrichQuestion(question, projectContext, previousDraft);
        Map<String, String> inputParams = new HashMap<String, String>();
        inputParams.put("studentNo", studentNo);
        inputParams.put("projectNo", projectNo);
        inputParams.put("projectName", projectContext.getString("projectName"));
        inputParams.put("projectTitle", projectContext.getString("projectName"));
        inputParams.put("projectDescription", projectContext.getString("description"));
        inputParams.put("projectOriginalIdea", projectContext.getString("originalIdea"));
        inputParams.put("projectAiScheme", projectContext.getString("aiScheme"));
        inputParams.put("projectSkillDirection", projectContext.getString("skillDirection"));
        inputParams.put("projectBpContent", projectContext.getString("bpContent"));
        inputParams.put("previousDraft", previousDraft);
        inputParams.put("selectedProject", projectContext.toJSONString());
        inputParams.put("page", "bpgenerator");
        inputParams.put("payload", JSON.toJSONString(payload == null ? new JSONObject() : payload));

        Map<String, Object> message = new HashMap<String, Object>();
        if (!B616DataHelper.blank(session.skillId)) {
            message.put("skillId", session.skillId);
        }
        message.put("skillNumber", session.skillNumber);
        message.put("skillType", session.skillType);
        message.put("query", enrichedQuestion);
        message.put("inputParams", inputParams);

        Map<String, Object> params = new HashMap<String, Object>();
        params.put("sessionId", session.sessionId);
        params.put("chatTraceId", traceId(studentNo, projectNo));
        params.put("message", message);

       // Object response = DispatchServiceHelper.invokeBizService("ai", "gai", "GaiService", "chat", JSON.toJSONString(params));

        SDKConfig config = SDKConfig.builder()
                .debug(true)         // 启用调试模式
                .build();
        SDKClient client = new SDKClient(config);
        ConversationRequest chatRequest = ConversationRequest.builder()
                .sessionId(session.sessionId)
                .message(ConversationMessage.builder()
                        .query(enrichedQuestion)
                        .skillNumber(session.skillId)
                        .skillType(SkillTypeEnum.PROCESS)
                        .inputParams(inputParams)
                        .build())
                .chatTraceId(traceId(studentNo, projectNo))
                .build();
        StringBuilder messageBuilder = new StringBuilder();
        // 流式对话
        client.getAssistantService().chat(chatRequest)
                .forEach(message1 -> {
                    // 消息处理回调(**共23种消息**)，以下只是其中的部分消息
                    if (message1.isChat()) {
                        System.out.println("消息: " + message1.getChatData().getMessage());
                        messageBuilder.append(message1.getChatData().getMessage()).append("\n");
                    } else if (message1.isStreamStart()) {
                        //System.err.println("流式消息: " + message.getStreamStart().getId());
                    } else if (message1.isStreamDone()) {
                        // System.err.println("流式消息结束: " + message.getStreamDone().getId());
                    } else if (message1.isError()) {
                        System.err.println("错误: " + message1.getErrorData().toString());
                    }
                });


        return extractAssistantText(messageBuilder.toString());
    }

    private JSONObject buildProjectContext(String studentNo, String projectNo, JSONObject payload) {
        JSONObject context = new JSONObject();
        JSONObject selected = payload == null ? null : payload.getJSONObject("selectedProject");
        DynamicObject project = projectStatusService.findProject(studentNo, projectNo);
        context.put("projectNo", projectNo);
        context.put("projectName", firstNonBlank(text(project, B616FieldConstants.PROJECT_NAME),
                firstNonBlank(text(selected, "projectName"), text(selected, "title"))));
        context.put("description", firstNonBlank(text(project, B616FieldConstants.PROJECT_AI_SCHEME),
                firstNonBlank(text(project, B616FieldConstants.PROJECT_ORIGINAL_IDEA), text(selected, "desc"))));
        context.put("originalIdea", text(project, B616FieldConstants.PROJECT_ORIGINAL_IDEA));
        context.put("aiScheme", text(project, B616FieldConstants.PROJECT_AI_SCHEME));
        context.put("skillDirection", text(project, B616FieldConstants.PROJECT_SKILL_DIRECTION));
        context.put("experience", text(project, B616FieldConstants.PROJECT_EXPERIENCE));
        context.put("currentDirection", text(project, B616FieldConstants.PROJECT_CURRENT_DIRECTION));
        context.put("bpContent", text(project, B616FieldConstants.PROJECT_BP_CONTENT));
        context.put("mentorName", text(project, B616FieldConstants.PROJECT_MENTOR_NAME));
        return context;
    }

  private String enrichQuestion(String question, JSONObject context, String previousDraft) {
        if (context == null) {
            return question;
        }
        StringBuilder builder = new StringBuilder();
        builder.append("Please generate or revise the BP draft strictly based on the selected project application and student profile.\n");
        builder.append("Return JSON only. Suggested keys: project_name, bp_summary, application_value, product_solution, market_analysis, business_model, risk_analysis, optimization_suggestions, next_step_suggestions, generate_status.\n");
        builder.append("Do not mention unrelated projects. Keep the content readable for frontend display.\n");
        builder.append("Project No: ").append(context.getString("projectNo")).append("\n");
        builder.append("Project Name: ").append(context.getString("projectName")).append("\n");
        builder.append("Project Description: ").append(context.getString("description")).append("\n");
        builder.append("Skill Direction: ").append(context.getString("skillDirection")).append("\n");
        builder.append("Current Direction: ").append(context.getString("currentDirection")).append("\n");
        if (!B616DataHelper.blank(previousDraft)) {
            builder.append("Previous BP Draft JSON: ").append(previousDraft).append("\n");
            builder.append("Revise the previous draft according to the user request, and output the full revised draft again.\n");
        }
        builder.append("User Request: ").append(question);
        return builder.toString();
    }

    private void collectFlowMessage(String traceId, AgentMessage message, StringBuilder chatText, JSONObject endOutput) {
        if (message == null) {
            return;
        }
        System.out.println("[B616_BP_GENERATE] flow message traceId=" + traceId + ", type=" + message.getDataType());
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

    private String extractFlowText(JSONObject resultJson) {
        if (resultJson == null) {
            return "";
        }
        JSONObject data = resultJson.getJSONObject("data");
        if (data == null) {
            data = resultJson;
        }
        String value = firstNonBlank(data.getString("bp_json"), data.getString("bpJson"));
        value = firstNonBlank(value, data.getString("bp_content"));
        value = firstNonBlank(value, data.getString("bpContent"));
        value = firstNonBlank(value, data.getString("prompt_output"));
        value = firstNonBlank(value, data.getString("ai_result"));
        value = firstNonBlank(value, data.getString("result"));
        value = firstNonBlank(value, data.getString("output"));
        value = firstNonBlank(value, data.getString("llmValue"));
        value = firstNonBlank(value, data.getString("message"));
        return B616DataHelper.blank(value) ? data.toJSONString() : value;
    }
    private AssistantSession assistantSession(String studentNo, String projectNo) {
        Map<String, Object> params = new HashMap<String, Object>();
        params.put("assistantId", Long.valueOf(BP_ASSISTANT_ID));
        params.put("clientType", "B616");
        Object response = DispatchServiceHelper.invokeBizService("ai", "gai", "GaiService", "newSession", JSON.toJSONString(params));
        AssistantSession session = extractAssistantSession(response);
        if (B616DataHelper.blank(session.sessionId)) {
            try {
                Object sdkResponse = DispatchServiceHelper.invokeBizService("ai", "gai", "GaiSDKService", "getOrCreateSession",
                        sessionId(studentNo, projectNo), Long.valueOf(BP_ASSISTANT_ID));
                session.sessionId = extractSessionId(sdkResponse);
            } catch (Throwable ex) {
                // Keep the original session parse result and fail below if it is still empty.
            }
        }
        if (B616DataHelper.blank(session.sessionId)) {
            throw new IllegalStateException("AI session create failed.");
        }
        if (B616DataHelper.blank(session.skillId)) {
            throw new IllegalStateException("AI session created but no assistant skillId was returned.");
        }
        if (B616DataHelper.blank(session.skillNumber)) {
            throw new IllegalStateException("AI session created but no assistant skillNumber was returned.");
        }
        if (B616DataHelper.blank(session.skillType)) {
            session.skillType = "AGENT";
        }
        return session;
    }

    private AssistantSession extractAssistantSession(Object response) {
        AssistantSession session = new AssistantSession();
        if (response == null) {
            return session;
        }
        if (response instanceof String) {
            String raw = safe((String) response);
            if (looksJson(raw)) {
                Object parsed = JSON.parse(raw);
                if (parsed instanceof JSONObject) {
                    return extractAssistantSession(parsed);
                }
            }
            session.sessionId = raw;
            return session;
        }
        Object json = JSON.toJSON(response);
        if (json instanceof JSONObject) {
            JSONObject object = (JSONObject) json;
           // ensureSuccess(object);
            session.sessionId = firstNonBlank(object.getString("sessionId"), object.getString("chatSessionId"), object.getString("id"));
            Object dataValue = object.get("data");
            if (dataValue instanceof String && looksJson(safe((String) dataValue))) {
                AssistantSession nested = extractAssistantSession(JSON.parseObject(safe((String) dataValue)));
                session.merge(nested);
            } else if (dataValue instanceof JSONObject) {
                AssistantSession nested = extractAssistantSession(dataValue);
                session.merge(nested);
            }
            JSONArray skills = object.getJSONArray("skills");
            if ((skills == null || skills.isEmpty()) && object.getJSONObject("data") != null) {
                skills = object.getJSONObject("data").getJSONArray("skills");
            }
            if (skills != null && !skills.isEmpty()) {
                JSONObject skill = skills.getJSONObject(0);
                session.skillId = firstNonBlank(skill.getString("id"), skill.getString("skillId"));
                session.skillNumber = firstNonBlank(skill.getString("number"), skill.getString("skillNumber"));
                session.skillType = firstNonBlank(skill.getString("type"), skill.getString("skillType"));
            }
        }
        return session;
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
           // ensureSuccess(object);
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
        //Boolean success = object.getBoolean("success");
        String message = object.getString("message");
        if (B616DataHelper.blank(errorCode) || (!"0".equals(errorCode))) {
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
        String[] keys = new String[] { "content", "answer", "text", "llmValue", "result", "output","Thought" };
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
        Object dataValue = object.get("data");
        if (dataValue instanceof String) {
            String value = safe((String) dataValue);
            if (looksJson(value)) {
                Object parsed = JSON.parse(value);
                if (parsed instanceof JSONObject) {
                    return findText((JSONObject) parsed);
                }
            } else if (!isSuccessMessage(value)) {
                return value;
            }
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
        return object.toJSONString();
    }

    private boolean isSuccessMessage(String value) {
        String text = safe(value);
        return "获取成功".equals(text) || "success".equalsIgnoreCase(text) || "ok".equalsIgnoreCase(text);
    }

    private boolean isConfirmInstruction(String question) {
        String value = safe(question).toLowerCase();
        if (B616DataHelper.blank(value)) {
            return false;
        }
        return value.indexOf("\u786e\u8ba4") >= 0
                || value.indexOf("\u5b9a\u7a3f") >= 0
                || value.indexOf("\u4fdd\u5b58") >= 0
                || value.indexOf("\u6700\u7ec8") >= 0
                || value.indexOf("final") >= 0
                || value.indexOf("confirm") >= 0;
    }

    private String latestDraftFromMessages(JSONArray messages) {
        if (messages == null) {
            return "";
        }
        for (int i = messages.size() - 1; i >= 0; i--) {
            JSONObject item = messages.getJSONObject(i);
            if (item == null || item.getBooleanValue("pending") || item.getBooleanValue("error")) {
                continue;
            }
            String role = item.getString("role");
            if (!"agent".equals(role) && !"assistant".equals(role)) {
                continue;
            }
            String draft = normalizeDraft(item.getString("text"));
            if (!B616DataHelper.blank(draft)) {
                return draft;
            }
        }
        return "";
    }

    private String normalizeDraft(String answer) {
        String value = safe(answer);
        if (B616DataHelper.blank(value)) {
            return "";
        }
        if (looksJson(value)) {
            return value;
        }
        int start = value.indexOf('{');
        int end = value.lastIndexOf('}');
        if (start >= 0 && end > start) {
            String json = value.substring(start, end + 1);
            if (looksJson(json)) {
                return json;
            }
        }
        return value;
    }

    private JSONObject saveFinalBp(String studentNo, String projectNo, String draft) {
        DynamicObject project = projectStatusService.findProject(studentNo, projectNo);
        String projectName = firstNonBlank(text(project, B616FieldConstants.PROJECT_NAME), draftTitle(draft));
        String studentName = text(project, B616FieldConstants.PROJECT_STUDENT_NAME);
        DynamicObject record = B616DataHelper.newObject(B616FieldConstants.BP_RECORD);
        String billNo = B616DataHelper.newBillNo("BP");
        record.set(B616FieldConstants.BILLNO, billNo);
        record.set(B616FieldConstants.BP_PROJECT_NO, projectNo);
        record.set(B616FieldConstants.BP_PROJECT_NAME, projectName);
        record.set(B616FieldConstants.BP_STUDENT_NAME, studentName);
        record.set(B616FieldConstants.BP_STATUS, "\u5df2\u751f\u6210");
        record.set(B616FieldConstants.BP_CONTENT, B616DataHelper.left(summaryText(draft), 240));
        B616DataHelper.save(B616FieldConstants.BP_RECORD, record);
        if (project != null) {
            project.set(B616FieldConstants.PROJECT_BP_CONTENT, B616DataHelper.left(summaryText(draft), 240));
            B616DataHelper.save(B616FieldConstants.PROJECT_APPLY, project);
        }
        projectStatusService.refreshProjectStatus(studentNo, projectNo, "bpAgentConfirm", "bp_assistant", billNo);
        JSONObject result = new JSONObject();
        result.put("billno", billNo);
        result.put("projectNo", projectNo);
        result.put("projectName", projectName);
        result.put("status", "\u5df2\u751f\u6210");
        result.put("content", draft);
        return result;
    }

    private JSONObject latestBpRecord(String projectNo, String draft) {
        DynamicObject record = B616DataHelper.first(B616FieldConstants.BP_RECORD,
                "billno," + B616FieldConstants.BP_PROJECT_NO + "," + B616FieldConstants.BP_PROJECT_NAME + ","
                        + B616FieldConstants.BP_STATUS + "," + B616FieldConstants.BP_CONTENT + ","
                        + B616FieldConstants.CREATE_TIME,
                new QFilter[] { B616DataHelper.eq(B616FieldConstants.BP_PROJECT_NO, projectNo) },
                B616FieldConstants.CREATE_TIME + " desc");
        JSONObject result = new JSONObject();
        result.put("billno", B616DataHelper.text(record, B616FieldConstants.BILLNO));
        result.put("projectNo", projectNo);
        result.put("projectName", B616DataHelper.text(record, B616FieldConstants.BP_PROJECT_NAME));
        result.put("status", B616DataHelper.text(record, B616FieldConstants.BP_STATUS));
        result.put("content", firstNonBlank(B616DataHelper.text(record, B616FieldConstants.BP_CONTENT), draft));
        return result;
    }

    private String summaryText(String draft) {
        String value = normalizeDraft(draft);
        if (looksJson(value)) {
            try {
                JSONObject object = JSON.parseObject(value);
                String summary = firstNonBlank(object.getString("bp_summary"),
                        firstNonBlank(object.getString("summary"), object.getString("project_overview")));
                if (!B616DataHelper.blank(summary)) {
                    return summary;
                }
            } catch (Exception ignore) {
                return value;
            }
        }
        return value;
    }

    private String draftTitle(String draft) {
        String value = normalizeDraft(draft);
        if (!looksJson(value)) {
            return "";
        }
        try {
            JSONObject object = JSON.parseObject(value);
            return firstNonBlank(object.getString("project_name"), firstNonBlank(object.getString("projectName"), object.getString("title")));
        } catch (Exception ex) {
            return "";
        }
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
        return ("b616_bp_" + safe(studentNo) + "_" + safe(projectNo)).replaceAll("[^A-Za-z0-9_\\-]", "_");
    }

    private String traceId(String studentNo, String projectNo) {
        return sessionId(studentNo, projectNo) + "_" + System.currentTimeMillis();
    }

    private String firstNonBlank(String first, String second) {
        return B616DataHelper.blank(first) ? safe(second) : safe(first);
    }

    private String firstNonBlank(String first, String second, String third) {
        String value = firstNonBlank(first, second);
        return B616DataHelper.blank(value) ? safe(third) : value;
    }

    private String text(DynamicObject object, String field) {
        return B616DataHelper.text(object, field);
    }

    private String text(JSONObject object, String field) {
        return object == null ? "" : safe(object.getString(field));
    }

    private static class AssistantSession {
        private String sessionId = "";
        private String skillId = "";
        private String skillNumber = "";
        private String skillType = "";

        private void merge(AssistantSession other) {
            if (other == null) {
                return;
            }
            if (B616DataHelper.blank(sessionId)) {
                sessionId = other.sessionId;
            }
            if (B616DataHelper.blank(skillId)) {
                skillId = other.skillId;
            }
            if (B616DataHelper.blank(skillNumber)) {
                skillNumber = other.skillNumber;
            }
            if (B616DataHelper.blank(skillType)) {
                skillType = other.skillType;
            }
        }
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
}
