package com.example.attendance;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(name = "attendance_records")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AttendanceRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long employeeId;
    private LocalDate targetDate;

    @Enumerated(EnumType.STRING)
    private WorkStatus workStatus;

    private LocalTime clockInTime;
    private LocalTime clockOutTime;
    private LocalTime breakStartTime; // 追加: 休憩開始時刻
    private Long breakMinutes;        // 追加: 当日の累計休憩時間（分）
    private String workLocation;

    @Column(columnDefinition = "TEXT")
    private String dailyReport;
}