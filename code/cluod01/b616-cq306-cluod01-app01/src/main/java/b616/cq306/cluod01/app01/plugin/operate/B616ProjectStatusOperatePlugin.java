package b616.cq306.cluod01.app01.plugin.operate;

import b616.cq306.cluod01.app01.constant.B616FieldConstants;
import b616.cq306.cluod01.app01.service.ProjectStatusService;
import kd.bos.dataentity.entity.DynamicObject;
import kd.bos.entity.plugin.AbstractOperationServicePlugIn;
import kd.bos.entity.plugin.args.EndOperationTransactionArgs;

public class B616ProjectStatusOperatePlugin extends AbstractOperationServicePlugIn {

    private final ProjectStatusService statusService = new ProjectStatusService();

    @Override
    public void endOperationTransaction(EndOperationTransactionArgs e) {
        super.endOperationTransaction(e);
        DynamicObject[] entities = e.getDataEntities();
        if (entities == null) {
            return;
        }
        for (int i = 0; i < entities.length; i++) {
            DynamicObject entity = entities[i];
            String studentNo = pick(entity, B616FieldConstants.PROJECT_STUDENT_NO,
                    B616FieldConstants.TODO_STUDENT_NO, B616FieldConstants.FEEDBACK_STUDENT_NO,
                    B616FieldConstants.ROADSHOW_STUDENT_NO);
            String projectNo = pick(entity, B616FieldConstants.PROJECT_NO,
                    B616FieldConstants.TODO_PROJECT_NO, B616FieldConstants.FEEDBACK_PROJECT_NO,
                    B616FieldConstants.ROADSHOW_PROJECT_NO, B616FieldConstants.BP_PROJECT_NO);
            String billno = safeGet(entity, B616FieldConstants.BILLNO);
            statusService.refreshProjectStatus(studentNo, projectNo, "operationSave", "operate_plugin", billno);
        }
    }

    private String pick(DynamicObject object, String field1, String field2, String field3, String field4) {
        String value = safeGet(object, field1);
        if (value.length() > 0) return value;
        value = safeGet(object, field2);
        if (value.length() > 0) return value;
        value = safeGet(object, field3);
        if (value.length() > 0) return value;
        return safeGet(object, field4);
    }

    private String pick(DynamicObject object, String field1, String field2, String field3, String field4,
            String field5) {
        String value = pick(object, field1, field2, field3, field4);
        return value.length() > 0 ? value : safeGet(object, field5);
    }

    private String safeGet(DynamicObject object, String field) {
        try {
            Object value = object.get(field);
            return value == null ? "" : value.toString();
        } catch (Exception ex) {
            return "";
        }
    }
}
