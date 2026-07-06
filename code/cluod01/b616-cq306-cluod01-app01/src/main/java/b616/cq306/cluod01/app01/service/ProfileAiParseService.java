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
import com.alibaba.fastjson.JSONObject;

import b616.cq306.cluod01.app01.dto.ServiceResult;
import kd.ai.sdk.SDKClient;
import kd.ai.sdk.model.agent.AgentMessage;
import kd.ai.sdk.model.agent.RunFlowRequest;
import kd.bos.dataentity.entity.DynamicObject;
import kd.bos.orm.query.QCP;
import kd.bos.orm.query.QFilter;
import kd.bos.servicehelper.BusinessDataServiceHelper;

public class ProfileAiParseService {

    private static final String PROFILE_PARSE_PROCESS_NUMBER = "process-260702B734364B";
    private final SDKClient aiClient = SDKClient.create();

    public ServiceResult parseProfile(String studentNo, String text) {
        return parseProfile(studentNo, "", "", text);
    }

    public ServiceResult parseProfile(String studentNo, String fileId, String fileName, String text) {
        return parseProfile(studentNo, fileId, fileName, "", "", text, "");
    }

    public ServiceResult parseProfile(String studentNo, String fileId, String fileName, String fileType, String fileBase64, String text, String profileText) {
        studentNo = B616DataHelper.blank(studentNo) ? "S001" : studentNo;
        fileId = safe(fileId);
        fileName = safe(fileName);
        fileType = safe(fileType);
        fileBase64 = safe(fileBase64);
        text = safe(text);
        profileText = safe(profileText);
        String traceId = "PROFILE_PARSE_" + System.currentTimeMillis();
        String extractedText = extractFileText(fileName, fileType, fileBase64);
        if (!B616DataHelper.blank(extractedText)) {
            text = extractedText;
        } else if (!B616DataHelper.blank(fileBase64)) {
            text = "";
        }
        System.out.println("[B616_PROFILE_PARSE] traceId=" + traceId + ", studentNo=" + studentNo + ", fileName=" + fileName + ", fileType=" + fileType + ", fileBase64=" + !B616DataHelper.blank(fileBase64) + ", extractedTextLength=" + text.length());

        if (B616DataHelper.blank(fileId) && B616DataHelper.blank(text) && B616DataHelper.blank(fileBase64)) {
            return ServiceResult.fail("No fileId or text for AI profile parsing.")
                    .put("studentNo", studentNo)
                    .put("workflowNumber", PROFILE_PARSE_PROCESS_NUMBER);
        }

        try {
            String workflowDocument = firstNonBlank(text, profileText);
            if (B616DataHelper.blank(workflowDocument)) {
                workflowDocument = firstNonBlank(fileName, fileId);
            }
            Map<String, String> vars = new HashMap<String, String>();
            vars.put("traceId", traceId);
            vars.put("studentNo", studentNo);
            vars.put("fileId", fileId);
            vars.put("fileName", fileName);
            vars.put("fileType", fileType);
            vars.put("profileText", profileText);
            vars.put("text", workflowDocument);
            vars.put("input", workflowDocument);
            vars.put("inputDocument", workflowDocument);
            vars.put("document", workflowDocument);
            vars.put("documentContent", workflowDocument);
            vars.put("content", workflowDocument);
            vars.put("docText", workflowDocument);
            vars.put("documentText", workflowDocument);
            vars.put("extractedText", workflowDocument);
            vars.put("resumeText", workflowDocument);
            vars.put("resumeContent", workflowDocument);
            vars.put("studentResume", workflowDocument);
            vars.put("\u8f93\u5165\u6587\u6863", workflowDocument);
            vars.put("\u6587\u6863\u5185\u5bb9", workflowDocument);
            vars.put("\u4e0a\u4f20\u6587\u6863", workflowDocument);
            vars.put("\u7b80\u5386\u5185\u5bb9", workflowDocument);
            vars.put("\u7b80\u5386\u6587\u672c", workflowDocument);
            vars.put("\u5b66\u751f\u7b80\u5386", workflowDocument);

            RunFlowRequest request = RunFlowRequest.builder()
                    .traceId(traceId)
                    .flowNumber(PROFILE_PARSE_PROCESS_NUMBER)
                    .query(firstNonBlank(workflowDocument, "Parse the uploaded student profile document and return JSON."))
                    .params(vars)
                    .build();

            final StringBuilder chatText = new StringBuilder();
            final JSONObject endOutput = new JSONObject();
            System.out.println("[B616_PROFILE_PARSE] runFlow traceId=" + traceId + ", flowNumber=" + PROFILE_PARSE_PROCESS_NUMBER);
            aiClient.getAgentService().runFlow(request).forEach(message -> collectFlowMessage(traceId, message, chatText, endOutput));

            String raw = firstNonBlank(extractFlowText(endOutput), chatText.toString());
            JSONObject profile = parseJson(raw, firstNonBlank(text, profileText));
            return ServiceResult.ok("AI profile parsed by workflow.")
                    .put("studentNo", studentNo)
                    .put("traceId", traceId)
                    .put("workflowCalled", true)
                    .put("extractedTextLength", text.length())
                    .put("fileId", fileId)
                    .put("fileName", fileName)
                    .put("fileType", fileType)
                    .put("fileBase64Received", !B616DataHelper.blank(fileBase64))
                    .put("aiProfile", profile)
                    .put("aiRaw", raw)
                    .put("workflowNumber", PROFILE_PARSE_PROCESS_NUMBER)
                    .put("workflowResult", endOutput);
        } catch (Throwable ex) {
            System.out.println("[B616_PROFILE_PARSE] workflow failed traceId=" + traceId + ", error=" + ex.getClass().getName() + ": " + ex.getMessage());
            return ServiceResult.fail("AI workflow call failed: " + ex.getMessage())
                    .put("studentNo", studentNo)
                    .put("traceId", traceId)
                    .put("workflowCalled", true)
                    .put("extractedTextLength", text.length())
                    .put("fileId", fileId)
                    .put("fileName", fileName)
                    .put("fileType", fileType)
                    .put("fileBase64Received", !B616DataHelper.blank(fileBase64))
                    .put("workflowNumber", PROFILE_PARSE_PROCESS_NUMBER)
                    .put("error", ex.getClass().getName() + ": " + ex.getMessage());
        }    }


    private void collectFlowMessage(String traceId, AgentMessage message, StringBuilder chatText, JSONObject endOutput) {
        if (message == null) {
            return;
        }
        System.out.println("[B616_PROFILE_PARSE] flow message traceId=" + traceId + ", type=" + message.getDataType());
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
    private String extractFileText(String fileName, String fileType, String fileBase64) {
        if (B616DataHelper.blank(fileBase64)) {
            return "";
        }
        String lower = (safe(fileName) + " " + safe(fileType)).toLowerCase();
        if (lower.indexOf(".docx") < 0 && lower.indexOf("wordprocessingml.document") < 0) {
            return "";
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(fileBase64);
            ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes));
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if ("word/document.xml".equals(entry.getName())) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buffer = new byte[4096];
                    int len;
                    while ((len = zip.read(buffer)) >= 0) {
                        out.write(buffer, 0, len);
                    }
                    return xmlToText(new String(out.toByteArray(), StandardCharsets.UTF_8));
                }
            }
        } catch (Throwable ignore) {
            return "";
        }
        return "";
    }

    private String xmlToText(String xml) {
        if (xml == null) {
            return "";
        }
        String value = xml.replaceAll("</w:p>", "\n")
                .replaceAll("<[^>]+>", "")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&apos;", "'");
        return value.replaceAll("[ \\t\\f\\r]+", " ").replaceAll("\\n{3,}", "\\n\\n").trim();
    }
    private long getProcessFid(String billNo) {
        DynamicObject process = BusinessDataServiceHelper.loadSingle("gai_process",
                "number,id",
                new QFilter[] { new QFilter("number", QCP.equals, billNo) });
        if (process == null) {
            throw new IllegalStateException("AI workflow not found: " + billNo);
        }
        return process.getLong("id");
    }

    private String extractFlowText(JSONObject resultJson) {
        JSONObject data = resultJson.getJSONObject("data");
        if (data == null) {
            data = resultJson;
        }
        String value = firstNonBlank(data.getString("profile_json"), data.getString("profileJson"));
        value = firstNonBlank(value, data.getString("prompt_output"));
        value = firstNonBlank(value, data.getString("msg"));
        value = firstNonBlank(value, data.getString("parsedJson"));
        value = firstNonBlank(value, data.getString("aiProfile"));
        value = firstNonBlank(value, data.getString("profileJson"));
        value = firstNonBlank(value, data.getString("result"));
        value = firstNonBlank(value, data.getString("output"));
        value = firstNonBlank(value, data.getString("llmValue"));
        value = firstNonBlank(value, data.getString("text"));
        if (!B616DataHelper.blank(value)) {
            return value;
        }
        return data.toJSONString();
    }

    private JSONObject parseJson(String raw, String sourceText) {
        String json = raw == null ? "" : raw.trim();
        if (json.startsWith("```")) {
            json = json.replaceFirst("^```[a-zA-Z]*\\s*", "").replaceFirst("\\s*```$", "").trim();
        }
        int start = json.indexOf('{');
        int end = json.lastIndexOf('}');
        if (start >= 0 && end > start) {
            json = json.substring(start, end + 1);
        }
        if (B616DataHelper.blank(json)) {
            return fallbackProfile(sourceText);
        }
        try {
            return JSON.parseObject(json);
        } catch (Exception ex) {
            JSONObject profile = fallbackProfile(sourceText);
            profile.put("parseWarning", "AI workflow response is not valid JSON.");
            profile.put("rawPreview", shorten(raw, 180));
            return profile;
        }
    }

    private JSONObject fallbackProfile(String text) {
        JSONObject profile = new JSONObject();
        profile.put("name", "");
        profile.put("college", "");
        profile.put("major", "");
        profile.put("grade", "");
        profile.put("intro", shorten(text, 120));
        profile.put("skillTags", JSON.parseArray("[\"Java\",\"Vue\",\"Spring Boot\",\"AI应用\"]"));
        profile.put("researchInterests", JSON.parseArray("[\"智慧教育\",\"学生画像\",\"项目推荐\"]"));
        JSONObject ability = new JSONObject();
        ability.put("technicalAbility", "具备项目开发基础，待真实 AI 输出进一步确认。");
        ability.put("innovationAbility", "能够结合校园场景提出 AI 应用想法。");
        ability.put("teamworkAbility", "需要从上传材料中补充更多协作证据。");
        ability.put("expressionAbility", "需要从上传材料中补充更多表达展示证据。");
        ability.put("projectExperience", shorten(text, 80));
        profile.put("abilityAnalysis", ability);
        profile.put("growthSuggestions", JSON.parseArray("[\"补充项目经历材料\",\"完善技能标签\",\"上传简历或项目报告后重新分析\"]"));
        return profile;
    }

    private String firstNonBlank(String first, String second) {
        return !B616DataHelper.blank(first) ? first : safe(second);
    }

    private String safe(String value) {
        return value == null ? "" : value.trim();
    }

    private String shorten(String text, int max) {
        if (text == null) {
            return "";
        }
        String value = text.trim();
        return value.length() <= max ? value : value.substring(0, max);
    }
}
