package com.example.adminapp.models;

// Alert model from devices/{deviceId}/alerts
public class Alert {
    private String alertId;
    private String type;
    private String message;
    private long time;

    public Alert() {}

    public Alert(String alertId, String type, String message, long time) {
        this.alertId = alertId;
        this.type = type;
        this.message = message;
        this.time = time;
    }

    public String getAlertId() { return alertId; }
    public void setAlertId(String alertId) { this.alertId = alertId; }

    public String getType() { return type != null ? type : ""; }
    public void setType(String type) { this.type = type; }

    public String getMessage() { return message != null ? message : ""; }
    public void setMessage(String message) { this.message = message; }

    public long getTime() { return time; }
    public void setTime(long time) { this.time = time; }
}
