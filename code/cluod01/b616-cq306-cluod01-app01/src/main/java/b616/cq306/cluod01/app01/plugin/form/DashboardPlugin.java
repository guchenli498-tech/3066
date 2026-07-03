package b616.cq306.cluod01.app01.plugin.form;

import java.util.EventObject;

import b616.cq306.cluod01.app01.constant.B616PageConstants;
import b616.cq306.cluod01.app01.service.DashboardService;
import kd.bos.ext.form.control.CustomControl;
import kd.bos.form.FormShowParameter;
import kd.bos.form.plugin.AbstractFormPlugin;

public class DashboardPlugin extends AbstractFormPlugin {

    private final DashboardService dashboardService = new DashboardService();

    @Override
    public void afterBindData(EventObject e) {
        super.afterBindData(e);
        FormShowParameter parameter = this.getView().getFormShowParameter();
        String studentNo = parameter == null ? null : parameter.getCustomParam("studentNo");
        String projectNo = parameter == null ? null : parameter.getCustomParam("projectNo");
        setControlData(dashboardService.getStudentDashboard(studentNo, projectNo));
    }

    private void setControlData(Object data) {
        CustomControl control = this.getView().getControl(B616PageConstants.CTRL_STUDENT_DASHBOARD);
        if (control == null) {
            control = this.getView().getControl("studentaidashboard");
        }
        if (control == null) {
            control = this.getView().getControl("b616_helloworld");
        }
        if (control != null) {
            control.setData(data);
        }
    }
}
