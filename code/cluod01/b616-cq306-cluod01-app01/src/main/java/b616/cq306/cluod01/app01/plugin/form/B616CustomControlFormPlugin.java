package b616.cq306.cluod01.app01.plugin.form;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.EventObject;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import b616.cq306.cluod01.app01.constant.B616FieldConstants;
import b616.cq306.cluod01.app01.constant.B616PageConstants;
import b616.cq306.cluod01.app01.dto.ServiceResult;
import b616.cq306.cluod01.app01.service.BpAssistantService;
import b616.cq306.cluod01.app01.service.DashboardService;
import b616.cq306.cluod01.app01.service.MentorFeedbackService;
import b616.cq306.cluod01.app01.service.ProfileAiParseService;
import b616.cq306.cluod01.app01.service.ProjectRecommendationService;
import b616.cq306.cluod01.app01.service.ProjectStatusService;
import b616.cq306.cluod01.app01.service.RoadshowService;
import b616.cq306.cluod01.app01.service.StudentProfileService;
import kd.ai.sdk.SDKClient;
import kd.ai.sdk.config.SDKConfig;
import kd.ai.sdk.model.assistant.ConversationMessage;
import kd.ai.sdk.model.assistant.ConversationRequest;
import kd.ai.sdk.model.assistant.Skill;
import kd.ai.sdk.model.assistant.SkillTypeEnum;
import kd.ai.sdk.model.session.CreateSessionRequest;
import kd.ai.sdk.model.session.CreateSessionResponse;
import kd.bos.bill.BillShowParameter;
import kd.bos.bill.OperationStatus;
import kd.bos.context.RequestContext;
import kd.bos.db.DB;
import kd.bos.ext.form.control.CustomControl;
import kd.bos.fileservice.FileItem;
import kd.bos.fileservice.FileService;
import kd.bos.fileservice.FileServiceFactory;
import kd.bos.form.FormShowParameter;
import kd.bos.form.ShowType;
import kd.bos.form.control.IFrame;
import kd.bos.form.events.CustomEventArgs;
import kd.bos.form.plugin.AbstractFormPlugin;
import kd.bos.dataentity.entity.DynamicObject;
import kd.bos.id.ID;
import kd.bos.logging.Log;
import kd.bos.logging.LogFactory;
import kd.bos.metadata.form.control.IFrameAp;
import kd.bos.orm.query.QCP;
import kd.bos.orm.query.QFilter;
import kd.bos.print.api.PrintTask;
import kd.bos.print.api.PrintWork;
import kd.bos.print.core.service.PrtAttach;
import kd.bos.print.service.BosPrintServiceHelper;
import kd.bos.servicehelper.AttachmentServiceHelper;
import kd.bos.servicehelper.BusinessDataServiceHelper;
import kd.bos.url.UrlService;
import kd.bos.util.FileNameUtils;

public class B616CustomControlFormPlugin extends AbstractFormPlugin {

    private static final String EVENT_B616 = "b616Event";

    private final DashboardService dashboardService = new DashboardService();
    private final MentorFeedbackService feedbackService = new MentorFeedbackService();
    private final ProjectStatusService statusService = new ProjectStatusService();
    private final StudentProfileService studentProfileService = new StudentProfileService();
    private final ProfileAiParseService profileAiParseService = new ProfileAiParseService();
    private final ProjectRecommendationService recommendationService = new ProjectRecommendationService();
    private final RoadshowService roadshowService = new RoadshowService();
    private final BpAssistantService bpAssistantService = new BpAssistantService();
    private String currentCustomControlKey;
    private Log logger = LogFactory.getLog(B616CustomControlFormPlugin.class);
    private String entityKey = "b616_amp_bp_record";
    private String ATTKEY = "attachmentpanel";
    @Override
    public void afterBindData(EventObject e) {
        super.afterBindData(e);
        pushData("load");
       // test();
        IFrame iFrame = getControl("b616_iframeap");
        if(iFrame != null) {
            iFrame.setSrc("http://127.0.0.1:8881/ierp/ai/h5/chat.do?accountId=1565321489509515264&assistant=2516854744513798146");
        }
    }

    private void test(){
        SDKConfig config = SDKConfig.builder()
                .debug(true)         // 启用调试模式
                .build();
        SDKClient client = new SDKClient(config);
        // 创建新会话
        CreateSessionRequest sessionRequest = CreateSessionRequest.builder()
                .assistantId(2513256407902478344L)
                .build();
        CreateSessionResponse sessionResponse = client.getSessionService()
                .createSession(sessionRequest);
        String sessionId = sessionResponse.getSessionId();
        // 创建对话请求
        Map<String,String> params = new HashMap<>();
        List<Skill> skills = sessionResponse.getSkills();
        for(Skill skill : skills){

        }
        String skillId = "2498130339206028296";
        ConversationRequest chatRequest = ConversationRequest.builder()
                .sessionId(sessionId)
                .message(ConversationMessage.builder()
                        .query("1")
                        .skillNumber(skillId)
                        .skillType(SkillTypeEnum.PROCESS)
                        .inputParams(params)
                        .build())
                .chatTraceId("your-chat-traceId")
                .build();

// 流式对话
        client.getAssistantService().chat(chatRequest)
                .forEach(message -> {
                    // 消息处理回调(**共23种消息**)，以下只是其中的部分消息
                    if (message.isChat()) {
                        System.out.println("消息: " + message.getChatData().getMessage());
                    } else if (message.isStreamStart()) {
                        //System.err.println("流式消息: " + message.getStreamStart().getId());
                    } else if (message.isStreamDone()) {
                       // System.err.println("流式消息结束: " + message.getStreamDone().getId());
                    } else if (message.isError()) {
                        System.err.println("错误: " + message.getErrorData().toString());
                    }
                });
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
            pushData("refresh", args);
        } else if ("refreshProjectStatus".equals(action)) {
            refreshProjectStatus(args);
        } else if ("deleteProject".equals(action)) {
            deleteProject(args);
        } else if ("replyFeedback".equals(action) || "submitStudentReply".equals(action)) {
            replyFeedback(args, action);
        } else if ("submitFeedback".equals(action)) {
            submitFeedback(args);
        } else if ("submitRoadshowDrill".equals(action) || "saveRoadshowDrill".equals(action)) {
//            saveRoadshow(args, "submitRoadshowDrill".equals(action));
        } else if ("roadshowAgentScore".equals(action) || "roadshowAgentChat".equals(action) || "sendRoadshowToAgent".equals(action)) {
            roadshowAssistant(args, action);
        } else if ("generateBp".equals(action) || "bpAgentChat".equals(action) || "sendBpToAgent".equals(action)) {
            bpAssistant(args, action);
        }
        else if ("editBpContent".equals(action)||"viewBp".equals(action)) {
            viewBp(args, action);
        } else if ("printBpPdf".equals(action) || "printToPdf".equals(action)) {
            printBpPdf(args);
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

    /**
     * 打开BP记录页面
     * @param args
     * @param action
     */
    private void viewBp(JSONObject args, String action) {
        String billPkId = firstNonBlank(args.getString("billPkId"), args.getString("pkId"));
        BillShowParameter parameter = new BillShowParameter();
        parameter.setFormId(entityKey);
        parameter.setPkId(billPkId);
        parameter.setStatus(OperationStatus.EDIT);
        parameter.getOpenStyle().setShowType(ShowType.Modal);
        this.getView().showForm(parameter);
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

    private void deleteProject(JSONObject args) {
        ServiceResult result = statusService.deleteProject(
                firstNonBlank(readText(args, "studentNo", "fk_b616_student_no", "b616_textfield"), getParam("studentNo")),
                firstNonBlank(readText(args, "projectNo", "fk_b616_project_no", "b616_textfield1"), getParam("projectNo")));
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
        String fileType = readText(args, "fileType", "mimeType", "contentType");
        String fileBase64 = readText(args, "fileBase64", "fileContentBase64", "base64");
        String profileText = readText(args, "profileText", "pageProfileText", "fallbackText");
        String text = readText(args, "text", "content", "documentText");
        long fileSize = 0L;
        try {
            fileSize = args.getLongValue("fileSize");
        } catch (Exception ignore) {
            fileSize = 0L;
        }
        ServiceResult result = studentProfileService.recordProfileFile(studentNo, fileName, fileSize);
        if (!blank(fileId) || !blank(text) || !blank(fileBase64)) {
            result = profileAiParseService.parseProfile(studentNo, fileId, fileName, fileType, fileBase64, text, profileText);
            JSONObject aiProfile = aiProfile(result);
            boolean debugFallback = result != null && result.getData() != null && Boolean.TRUE.equals(result.getData().get("debugFallback"));
            if (aiProfile != null && !debugFallback) {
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
        if (blank(intro)) {
            intro = aiProfile.getString("bio");
        }
        if (blank(intro)) {
            intro = aiProfile.getString("direction");
        }
        if (blank(intro) && aiProfile.getJSONArray("evidence") != null) {
            intro = joinJsonArray(aiProfile.getJSONArray("evidence"), " / ");
        }
        profile.put("bio", intro);
        if (aiProfile.getJSONArray("skillTags") != null) {
            profile.put("tags", aiProfile.getJSONArray("skillTags"));
        } else if (aiProfile.getJSONArray("skills") != null) {
            profile.put("tags", aiProfile.getJSONArray("skills"));
        } else if (aiProfile.getJSONArray("keywords") != null) {
            profile.put("tags", aiProfile.getJSONArray("keywords"));
        } else if (aiProfile.getJSONArray("tags") != null) {
            profile.put("tags", aiProfile.getJSONArray("tags"));
        }
        return profile;
    }

    private String joinJsonArray(JSONArray array, String delimiter) {
        if (array == null || array.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < array.size(); i++) {
            String value = array.getString(i);
            if (blank(value)) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(delimiter);
            }
            builder.append(value.trim());
        }
        return builder.toString();
    }


    private void recommendTopics(JSONObject args) {
        String studentNo = firstNonBlank(readText(args, "studentNo", "fk_b616_student_no", "b616_textfield"), getParam("studentNo"));
        String need = firstNonBlank(readText(args, "need", "text", "query"), "");
        String originalNeed = firstNonBlank(readText(args, "originalNeed", "userNeed", "rawNeed"), "");
        JSONObject payload = args.getJSONObject("payload");
        if (payload != null && blank(need)) {
            need = firstNonBlank(payload.getString("need"), firstNonBlank(payload.getString("text"), payload.getString("query")));
        }
        if (payload != null && blank(originalNeed)) {
            originalNeed = firstNonBlank(payload.getString("originalNeed"), payload.getString("userNeed"));
        }
        if (!blank(originalNeed) && need.indexOf(originalNeed) < 0) {
            need = firstNonBlank(need, "Knowledge base search") + " User requirement: " + originalNeed;
        }
        JSONArray excludeTitles = args.getJSONArray("excludeTitles");
        if (excludeTitles == null && payload != null) {
            excludeTitles = payload.getJSONArray("excludeTitles");
        }
        boolean changeBatch = args.getBooleanValue("changeBatch") || (payload != null && payload.getBooleanValue("changeBatch"));
        int batchNo = args.getIntValue("batchNo");
        if (batchNo <= 0 && payload != null) {
            batchNo = payload.getIntValue("batchNo");
        }
        if (changeBatch || (excludeTitles != null && !excludeTitles.isEmpty())) {
            StringBuilder batchNeed = new StringBuilder(firstNonBlank(need, "Please recommend a fresh batch of topics."));
            batchNeed.append(" Requirement: do not repeat the topics currently shown.");
            if (excludeTitles != null && !excludeTitles.isEmpty()) {
                batchNeed.append(" Existing titles: ").append(excludeTitles.toJSONString());
            }
            batchNeed.append(" Please retrieve different cases, directions, or advisors from the knowledge base. Batch: ").append(System.currentTimeMillis());
            need = batchNeed.toString();
        }
        ServiceResult result = recommendationService.recommendTopics(studentNo, need, excludeTitles, batchNo);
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
        ServiceResult result;
        if ("roadshowAgentScore".equals(action)) {
            result = roadshowService.scoreWithWorkflow(
                    firstNonBlank(readText(args, "studentNo", "fk_b616_student_no", "b616_textfield"), getParam("studentNo")),
                    firstNonBlank(readText(args, "projectNo", "fk_b616_project_no", "b616_textfield1"), getParam("projectNo")),
                    fields,
                    args.getJSONArray("materials"),
                    messages);
        } else {
            result = roadshowService.chatWithAssistant(
                    firstNonBlank(readText(args, "studentNo", "fk_b616_student_no", "b616_textfield"), getParam("studentNo")),
                    firstNonBlank(readText(args, "projectNo", "fk_b616_project_no", "b616_textfield1"), getParam("projectNo")),
                    question,
                    fields,
                    messages);
        }
        result.put("frontAction", action);
        pushResultAndDashboard(result);
    }

    private String defaultRoadshowQuestion(String action) {
        if ("roadshowAgentScore".equals(action)) {
            return "Please score the current roadshow materials and give improvement suggestions.";
        }
        return "Please review the current roadshow training record and suggest the next practice plan.";
    }
    private void bpAssistant(JSONObject args, String action) {
        String question = firstNonBlank(firstNonBlank(readText(args, "question", "prompt", "query"), args.getString("text")), defaultBpQuestion(action));
        JSONObject payload = args.getJSONObject("payload");
        if (payload == null) {
            payload = args.getJSONObject("data");
        }
        JSONArray messages = args.getJSONArray("agentMessages");
        JSONObject data = args.getJSONObject("data");
        if (messages == null && data != null) {
            messages = data.getJSONArray("agentMessages");
        }
        ServiceResult result;
        if ("generateBp".equals(action)) {
            result = bpAssistantService.generateBpWithWorkflow(
                    firstNonBlank(readText(args, "studentNo", "fk_b616_student_no", "b616_textfield"), getParam("studentNo")),
                    firstNonBlank(readText(args, "projectNo", "fk_b616_project_no", "b616_textfield1"), getParam("projectNo")),
                    payload,
                    messages);
        } else {
            result = bpAssistantService.chatWithAssistant(
                    firstNonBlank(readText(args, "studentNo", "fk_b616_student_no", "b616_textfield"), getParam("studentNo")),
                    firstNonBlank(readText(args, "projectNo", "fk_b616_project_no", "b616_textfield1"), getParam("projectNo")),
                    question,
                    payload,
                    messages);
        }
        result.put("frontAction", action);
        pushResultAndDashboard(result);
    }

    private String defaultBpQuestion(String action) {
        if ("generateBp".equals(action)) {
            return "Please generate or optimize the business plan for the current project and list the missing information for the next step.";
        }
        return "Please advise on BP highlights, business model, market analysis, and roadshow expression for the current project.";
    }

    private void printBpPdf(JSONObject args) {
        String tplNumber = firstNonBlank(args.getString("tplNumber"), "b616_amp_bp_record_prtpl");
        String billPkId = firstNonBlank(args.getString("billPkId"), args.getString("pkId"));
        String billNo = firstNonBlank(args.getString("billNo"), args.getString("billno"));
        String formId = firstNonBlank(args.getString("formId"), B616FieldConstants.BP_RECORD);
        String projectNo = firstNonBlank(readText(args, "projectNo", "fk_b616_project_no", "b616_textfield"), getParam("projectNo"));
        if (blank(billPkId) && !blank(billNo)) {
            billPkId = resolveBillPkId(formId, billNo);
        }
        if (blank(billPkId)) {
            ServiceResult result = ServiceResult.fail("打印失败：未找到BP记录主键，请先确认该记录已保存。")
                    .put("studentNo", firstNonBlank(readText(args, "studentNo", "fk_b616_student_no", "b616_textfield"), getParam("studentNo")))
                    .put("projectNo", projectNo);
            pushResultAndDashboard(result);
            this.getView().showErrorNotification(result.getMessage());
            return;
        }
        try {
            try {
                //把历史已有的pdf进行删除，然后上传新的pdf文件
                List<Map<String, Object>> attachments = AttachmentServiceHelper.getAttachments(entityKey, billPkId, ATTKEY);
                if (attachments != null && !attachments.isEmpty()) {
                    String finalBillPkId = billPkId;
                    attachments.forEach(attachment -> AttachmentServiceHelper.remove(entityKey, finalBillPkId, attachment.get("uid")));
                }
            } catch (Exception e1) {
                logger.error("附件删除失败", e1);
            }

            String tplId = BosPrintServiceHelper.getTplIdByNum(tplNumber);
            if (blank(tplId)) {
                ServiceResult result = ServiceResult.fail("打印失败：未找到打印模板 " + tplNumber)
                        .put("studentNo", firstNonBlank(readText(args, "studentNo", "fk_b616_student_no", "b616_textfield"), getParam("studentNo")))
                        .put("projectNo", projectNo);
                pushResultAndDashboard(result);
                this.getView().showErrorNotification(result.getMessage());
                return;
            }

            PrintWork work = new PrintWork();
            work.setPrintLang("zh_CN");
            work.setExpType("1");
            List<PrintTask> taskList = new ArrayList<PrintTask>();
            PrintTask task = new PrintTask();
            task.setFormId(formId);
            task.setTplId(tplId);
            List<Object> pkIds = new ArrayList<Object>();
            pkIds.add(billPkId);
            task.setPkIds(pkIds);
            taskList.add(task);
            work.setTaskList(taskList);

            PrtAttach attach = BosPrintServiceHelper.execPrint(work);
            List<PrtAttach.AttachDetail> details = attach == null ? null : attach.getAttachDetail();
            if (details == null || details.isEmpty()) {
                ServiceResult result = ServiceResult.fail("打印失败：打印服务未返回PDF文件。")
                        .put("studentNo", firstNonBlank(readText(args, "studentNo", "fk_b616_student_no", "b616_textfield"), getParam("studentNo")))
                        .put("projectNo", projectNo);
                pushResultAndDashboard(result);
                this.getView().showErrorNotification(result.getMessage());
                return;
            }
            PrtAttach.AttachDetail detail = details.get(0);

            //获取生成的pdf在文件服务器中的路径
            String path = attach.getAttachDetail().get(0).getFilePath();
            //因为打印生成的临时文件，后续会自动清理，故而需要业务上传的文件服务器转存。
            InputStream inputStream = BosPrintServiceHelper.getFileInputStream(path);
            List<Map<String, Object>> attachmentList = new ArrayList<>();
            String fileName = projectNo + "_" + billNo +"_"+ detail.getFileName();
            Map<String, Object> stringObjectMap = uploadFileToCache(entityKey, inputStream, fileName);
            if (stringObjectMap.isEmpty()) {
                ServiceResult result = ServiceResult.fail("打印失败：打印服务未返回PDF文件。")
                        .put("studentNo", firstNonBlank(readText(args, "studentNo", "fk_b616_student_no", "b616_textfield"), getParam("studentNo")))
                        .put("projectNo", projectNo);
                pushResultAndDashboard(result);
                this.getView().showErrorNotification(result.getMessage());
                return;
            }
            attachmentList.add(stringObjectMap);
            AttachmentServiceHelper.upload(entityKey, billPkId, ATTKEY, attachmentList);
            // 获取当前域名上下文地址
            String domainUrl = UrlService.getDomainContextUrl();
            // 拼接附件下载地址
            String fileUrl = "attachment/download.do?path=" + stringObjectMap.get("url");

            ServiceResult result = ServiceResult.ok("PDF生成成功")
                    .put("studentNo", firstNonBlank(readText(args, "studentNo", "fk_b616_student_no", "b616_textfield"), getParam("studentNo")))
                    .put("projectNo", projectNo)
                    .put("tplNumber", tplNumber)
                    .put("tplId", tplId)
                    .put("billPkId", billPkId)
                    .put("attachId", detail.getAttachId())
                    .put("fileName", fileName)
                    .put("filePath", detail.getFilePath())
                    .put("downloadUrl", fileUrl);
            pushResultAndDashboard(result);
            this.getView().showMessage("PDF生成成功: " + fileName);
        } catch (Throwable ex) {
            ServiceResult result = ServiceResult.fail("打印失败: " + ex.getMessage())
                    .put("studentNo", firstNonBlank(readText(args, "studentNo", "fk_b616_student_no", "b616_textfield"), getParam("studentNo")))
                    .put("projectNo", projectNo)
                    .put("tplNumber", tplNumber)
                    .put("billPkId", billPkId)
                    .put("error", ex.getClass().getName() + ": " + ex.getMessage());
            pushResultAndDashboard(result);
            this.getView().showErrorNotification(result.getMessage());
        }
    }
    /**
     * 上传文件至分布式缓存中，构造附件面板对象
     *
     * @return 附件面板保存的参数Map
     */
    public Map<String, Object> uploadFileToCache(String entityNum, InputStream in, String fileName) {
        // 构造附件面板中的数据信息
        Map<String, Object> attaMap = new HashMap<>(16);
        try {
            // 上传文件流至临时文件服务器
            String url = uploadFile(in, fileName, attaMap);
            attaMap.put("url", url);
            attaMap.put("name", fileName);
            String fileType = "";
            String[] fileNames = fileName.trim().split("\\.");
            if (fileNames.length < 2) {
                logger.error("获取文件类型失败");
            } else {
                fileType = fileNames[fileNames.length - 1];
            }
            attaMap.put("type", fileType);
            attaMap.put("uid", "rc-upload-" + ID.genStringId() + "-" + (int) (Math.random() * 100));
            attaMap.put("status", "success");
            attaMap.put("entityNum", entityNum);
            attaMap.put("client", "web");
            // 当前时间戳
            long time = System.currentTimeMillis();
            attaMap.put("createdate", time);
            attaMap.put("lastModified", time);
        } catch (Exception e) {
            logger.error("uploadFileToCache 上传文件异常", e);
        } finally {
            try {
                in.close();
            } catch (IOException e) {
                logger.error("关闭文件流失败", e);
            }
        }
        return attaMap;
    }

    private static String uploadFile(InputStream inputStream, String filename, Map<String, Object> attaMap) throws Exception {
        FileService fileService = FileServiceFactory.getAttachmentFileService();
        RequestContext requestContext = RequestContext.get();
        long attachId = DB.genLongId("T_BAS_ATTACHMENT");
        String pathParam = FileNameUtils.getAttachmentFileName(requestContext.getTenantId(), requestContext.getAccountId(), attachId, filename);
        FileItem fileItem = new FileItem(filename, pathParam, inputStream);
        String path = fileService.upload(fileItem);
        // 获取文件大小
        attaMap.put("size", AttachmentServiceHelper.getFileSizeByPath(pathParam));
        return path;
    }

    private String resolveBillPkId(String formId, String billNo) {
        try {
            DynamicObject bill = BusinessDataServiceHelper.loadSingle(formId, "id,billno",
                    new QFilter[] { new QFilter("billno", QCP.equals, billNo) });
            Object id = bill == null ? null : bill.get("id");
            return id == null ? "" : String.valueOf(id);
        } catch (Throwable ex) {
            return "";
        }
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
        data.put("dashboard", dashboardService.getStudentDashboard(dashboardStudentNo(result, null), dashboardProjectNo(result, null)));
        setCurrentControlData(data);
        if (result.isSuccess()) {
            this.getView().showSuccessNotification(result.getMessage());
        } else {
            this.getView().showMessage(result.getMessage());
        }
    }

    private void pushData(String reason) {
        pushData(reason, null);
    }

    private void pushData(String reason, JSONObject args) {
        Map<String, Object> data = new HashMap<String, Object>();
        data.put("reason", reason);
        data.put("dashboard", dashboardService.getStudentDashboard(dashboardStudentNo(null, args), dashboardProjectNo(null, args)));
        setCurrentControlData(data, !"load".equals(reason));
    }

    private String dashboardStudentNo(ServiceResult result, JSONObject args) {
        String value = resultValue(result, "studentNo");
        if (blank(value) && args != null) {
            value = readText(args, "studentNo", "fk_b616_student_no", "b616_textfield");
        }
        return firstNonBlank(value, getParam("studentNo"));
    }

    private String dashboardProjectNo(ServiceResult result, JSONObject args) {
        String value = resultValue(result, "projectNo");
        if (blank(value) && args != null) {
            value = readText(args, "projectNo", "fk_b616_project_no", "b616_textfield1");
        }
        return firstNonBlank(value, getParam("projectNo"));
    }

    private String resultValue(ServiceResult result, String key) {
        if (result == null || result.getData() == null || result.getData().get(key) == null) {
            return "";
        }
        return String.valueOf(result.getData().get(key));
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
