package b616.cq306.cluod01.app01.service;

import java.util.HashMap;
import java.util.Map;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;

import b616.cq306.cluod01.app01.dto.ServiceResult;
import kd.bos.dataentity.entity.DynamicObject;
import kd.bos.orm.query.QCP;
import kd.bos.orm.query.QFilter;
import kd.bos.servicehelper.BusinessDataServiceHelper;
import kd.bos.servicehelper.DispatchServiceHelper;

public class ProfileAiParseService {

    private static final String PROFILE_PARSE_PROCESS_NUMBER = "process-260702B734364B";

    public ServiceResult parseProfile(String studentNo, String text) {
        return parseProfile(studentNo, "", "", text);
    }

    public ServiceResult parseProfile(String studentNo, String fileId, String fileName, String text) {
        studentNo = B616DataHelper.blank(studentNo) ? "S001" : studentNo;
        fileId = safe(fileId);
        fileName = safe(fileName);
        text = safe(text);

        if (B616DataHelper.blank(fileId) && B616DataHelper.blank(text)) {
            return ServiceResult.fail("No fileId or text for AI profile parsing.")
                    .put("studentNo", studentNo)
                    .put("workflowNumber", PROFILE_PARSE_PROCESS_NUMBER);
        }

        try {
            Map<String, String> vars = new HashMap<String, String>();
            vars.put("studentNo", studentNo);
            vars.put("fileId", fileId);
            vars.put("fileName", fileName);
            vars.put("text", text);
            vars.put("docText", text);
            vars.put("documentText", text);

            Object[] params = new Object[] {
                    getProcessFid(PROFILE_PARSE_PROCESS_NUMBER),
                    firstNonBlank(text, fileId),
                    vars
            };
            Map<String, Object> flowResult = DispatchServiceHelper.invokeBizService(
                    "ai", "gai", "GaiProcessService", "syncCall", params);
            JSONObject resultJson = flowResult == null ? new JSONObject() : new JSONObject(flowResult);
            String raw = extractFlowText(resultJson);
            JSONObject profile = parseJson(raw, text);
            return ServiceResult.ok("AI profile parsed by workflow.")
                    .put("studentNo", studentNo)
                    .put("fileId", fileId)
                    .put("aiProfile", profile)
                    .put("aiRaw", raw)
                    .put("workflowNumber", PROFILE_PARSE_PROCESS_NUMBER)
                    .put("workflowResult", resultJson);
        } catch (Throwable ex) {
            JSONObject fallback = fallbackProfile(text);
            return ServiceResult.ok("AI workflow unavailable, returned local debug profile.")
                    .put("studentNo", studentNo)
                    .put("fileId", fileId)
                    .put("aiProfile", fallback)
                    .put("aiRaw", fallback.toJSONString())
                    .put("workflowNumber", PROFILE_PARSE_PROCESS_NUMBER)
                    .put("debugFallback", true)
                    .put("error", ex.getClass().getName() + ": " + ex.getMessage());
        }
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
        String value = firstNonBlank(data.getString("parsedJson"), data.getString("aiProfile"));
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
