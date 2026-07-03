package b616.cq306.cluod01.app01.dto;

import java.util.HashMap;
import java.util.Map;

public class ServiceResult {

    private boolean success;
    private String message;
    private Map<String, Object> data;

    public ServiceResult() {
        this.data = new HashMap<String, Object>();
    }

    public static ServiceResult ok(String message) {
        ServiceResult result = new ServiceResult();
        result.setSuccess(true);
        result.setMessage(message);
        return result;
    }

    public static ServiceResult fail(String message) {
        ServiceResult result = new ServiceResult();
        result.setSuccess(false);
        result.setMessage(message);
        return result;
    }

    public ServiceResult put(String key, Object value) {
        this.data.put(key, value);
        return this;
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public Map<String, Object> getData() {
        return data;
    }

    public void setData(Map<String, Object> data) {
        this.data = data;
    }
}
