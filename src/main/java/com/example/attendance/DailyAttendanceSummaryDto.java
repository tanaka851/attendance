package com.example.attendance;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class DailyAttendanceSummaryDto {
    private String dateLabel;      // 例: "2026/10/01 (木)"
    private boolean weekend;       // 土日判定
    private String statusLabel;    // "勤務中", "休憩中", "退勤済", "未出勤", "-"
    private String workLocation;   // "オフィス", "自宅", "-"
    private String clockInTime;    // "09:00" or "-"
    private String clockOutTime;   // "18:00" or "-"
    private String breakTime;      // "60分" or "-"
    private String workTime;       // "8時間00分" or "-"
    private String overtime;       // "0時間30分" or "-"
    private String dailyReport;    // 作業内容
    private String note;           // 補足
}