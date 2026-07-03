package b616.cq306.cluod01.app01.service;

import com.alibaba.fastjson.JSONObject;

import b616.cq306.cluod01.app01.constant.B616FieldConstants;
import b616.cq306.cluod01.app01.dto.ServiceResult;
import kd.bos.dataentity.entity.DynamicObject;

public class RoadshowService {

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
