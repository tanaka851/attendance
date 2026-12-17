package com.example.attendance;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class AttendanceListDto {
    private Long id;
    private String no;
    private String name;
    private String department;   // 部署名
    private String statusLabel;  // "勤務中", "退勤済", "未出勤"
    private String workLocation; // "オフィス", "自宅", "-"
    private String clockInTime;  // "09:00", "-"
    private String clockOutTime; // "18:00", "-"
    private String phone;
    private String email;
    private String note;
}