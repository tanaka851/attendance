package com.example.attendance;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DashboardApiController {

    private final AttendanceRepository repository;
    private final EmployeeRepository employeeRepository;

    private static final ZoneId JST = ZoneId.of("Asia/Tokyo");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private Long getCurrentEmpId(HttpSession session) {
        Long empId = (Long) session.getAttribute("loginEmpId");
        return (empId != null) ? empId : 1L;
    }

    private String formatMinutes(long totalMinutes) {
        long hours = totalMinutes / 60;
        return hours + "時間";
    }

    // 現在の打刻状況 + 今月の勤務概況を取得
    @GetMapping("/dashboard")
    public ResponseEntity<?> getDashboard(HttpSession session) {
        Long empId = getCurrentEmpId(session);
        Employee emp = employeeRepository.findById(empId).orElse(new Employee());
        LocalDate today = LocalDate.now(JST);

        AttendanceRecord record = repository.findByEmployeeIdAndTargetDate(empId, today)
                .orElseGet(() -> AttendanceRecord.builder()
                        .employeeId(empId)
                        .targetDate(today)
                        .workStatus(WorkStatus.BEFORE_WORK)
                        .workLocation("オフィス")
                        .dailyReport("")
                        .build());

        String location = record.getWorkLocation();
        if (location == null || location.isBlank() || location.equals("-") || location.equals("本社オフィス")) {
            location = "オフィス";
        }

        // 今月の勤務概況を集計
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate monthEnd = today.withDayOfMonth(today.lengthOfMonth());
        List<AttendanceRecord> monthlyRecords =
                repository.findByEmployeeIdAndTargetDateBetween(empId, monthStart, monthEnd);

        long totalWorkMinutes = 0;
        long totalOvertimeMinutes = 0;
        int workDays = 0;
        LocalTime now = LocalTime.now(JST);

        for (AttendanceRecord r : monthlyRecords) {
            if (r.getClockInTime() == null) {
                continue;
            }
            workDays++;

            LocalTime endTime = null;
            if (r.getClockOutTime() != null) {
                endTime = r.getClockOutTime();
            } else if (today.equals(r.getTargetDate())) {
                if (r.getWorkStatus() == WorkStatus.WORKING) {
                    endTime = now;
                } else if (r.getWorkStatus() == WorkStatus.ON_BREAK && r.getBreakStartTime() != null) {
                    endTime = r.getBreakStartTime();
                } else if (r.getWorkStatus() == WorkStatus.ON_BREAK) {
                    endTime = now;
                }
            }

            if (endTime != null) {
                long rawMinutes = Math.max(0, Duration.between(r.getClockInTime(), endTime).toMinutes());
                long breakMin = (r.getBreakMinutes() != null) ? r.getBreakMinutes() : 0L;
                long dailyMinutes = Math.max(0, rawMinutes - breakMin);

                totalWorkMinutes += dailyMinutes;
                if (dailyMinutes > 480) { // 1日8時間(480分)を超過した分を残業とする
                    totalOvertimeMinutes += (dailyMinutes - 480);
                }
            }
        }

        String overtimeStatus;
        String overtimeColor;
        if (totalOvertimeMinutes >= 45 * 60) {
            overtimeStatus = "超過";
            overtimeColor = "red";
        } else if (totalOvertimeMinutes >= 30 * 60) {
            overtimeStatus = "注意";
            overtimeColor = "orange";
        } else {
            overtimeStatus = "正常";
            overtimeColor = "green";
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("employeeName", emp.getName() != null ? emp.getName() : "山田太郎");
        response.put("status", record.getWorkStatus().name());
        response.put("statusLabel", record.getWorkStatus().getLabel());
        response.put("clockInTime", record.getClockInTime() != null ? record.getClockInTime().format(TIME_FMT) : "");
        response.put("clockOutTime", record.getClockOutTime() != null ? record.getClockOutTime().format(TIME_FMT) : "");
        response.put("workLocation", location);
        response.put("dailyReport", record.getDailyReport() != null ? record.getDailyReport() : "");
        response.put("monthlyWorkTime", formatMinutes(totalWorkMinutes));
        response.put("monthlyOvertime", formatMinutes(totalOvertimeMinutes));
        response.put("overtimeStatus", overtimeStatus);
        response.put("overtimeColor", overtimeColor);
        response.put("monthlyWorkDays", workDays);

        return ResponseEntity.ok(response);
    }

    // 【U-02】打刻処理 (出勤, 退勤, 休憩)
    @PostMapping("/stamp")
    @Transactional
    public ResponseEntity<?> stamp(@RequestBody Map<String, String> body, HttpSession session) {
        Long empId = getCurrentEmpId(session);
        String type = body.get("stampType");

        if (type == null || type.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "打刻種別が指定されていません。"));
        }

        LocalDate today = LocalDate.now(JST);
        AttendanceRecord record = repository.findByEmployeeIdAndTargetDate(empId, today)
                .orElseGet(() -> AttendanceRecord.builder()
                        .employeeId(empId)
                        .targetDate(today)
                        .workStatus(WorkStatus.BEFORE_WORK)
                        .workLocation(body.getOrDefault("workLocation", "オフィス"))
                        .build());

        String requestedLocation = body.get("workLocation");
        if (requestedLocation != null && !requestedLocation.isBlank()) {
            record.setWorkLocation(requestedLocation);
        }

        LocalTime now = LocalTime.now(JST);
        String message;

        switch (type) {
            case "CLOCK_IN" -> {
                if (record.getClockInTime() == null) {
                    record.setClockInTime(now);
                }
                record.setWorkStatus(WorkStatus.WORKING);
                message = "出勤時刻を記録しました！";
            }
            case "CLOCK_OUT" -> {
                if (record.getWorkStatus() == WorkStatus.ON_BREAK && record.getBreakStartTime() != null) {
                    long added = Math.max(0, Duration.between(record.getBreakStartTime(), now).toMinutes());
                    long current = (record.getBreakMinutes() != null) ? record.getBreakMinutes() : 0L;
                    record.setBreakMinutes(current + added);
                    record.setBreakStartTime(null);
                }
                record.setClockOutTime(now);
                record.setWorkStatus(WorkStatus.LEFT);
                message = "退勤時刻を記録しました！";
            }
            case "BREAK_START" -> {
                if (record.getBreakStartTime() == null) {
                    record.setBreakStartTime(now);
                }
                record.setWorkStatus(WorkStatus.ON_BREAK);
                message = "休憩を開始しました。";
            }
            case "BREAK_END" -> {
                if (record.getBreakStartTime() != null) {
                    long added = Math.max(0, Duration.between(record.getBreakStartTime(), now).toMinutes());
                    long current = (record.getBreakMinutes() != null) ? record.getBreakMinutes() : 0L;
                    record.setBreakMinutes(current + added);
                    record.setBreakStartTime(null);
                }
                record.setWorkStatus(WorkStatus.WORKING);
                message = "休憩を終了しました。";
            }
            default -> {
                return ResponseEntity.badRequest().body(Map.of("message", "不正な打刻種別です: " + type));
            }
        }

        repository.save(record);

        return ResponseEntity.ok(Map.of(
                "message", message,
                "status", record.getWorkStatus().name(),
                "statusLabel", record.getWorkStatus().getLabel(),
                "clockInTime", record.getClockInTime() != null ? record.getClockInTime().format(TIME_FMT) : "",
                "clockOutTime", record.getClockOutTime() != null ? record.getClockOutTime().format(TIME_FMT) : ""
        ));
    }

    // 【U-03 新規】勤務場所の登録
    @PostMapping("/location")
    @Transactional
    public ResponseEntity<?> saveLocation(@RequestBody Map<String, String> body, HttpSession session) {
        Long empId = getCurrentEmpId(session);
        String location = body.get("workLocation");

        if (location == null || location.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "勤務場所を選択してください。"));
        }

        LocalDate today = LocalDate.now(JST);
        AttendanceRecord record = repository.findByEmployeeIdAndTargetDate(empId, today)
                .orElseGet(() -> AttendanceRecord.builder()
                        .employeeId(empId)
                        .targetDate(today)
                        .workStatus(WorkStatus.BEFORE_WORK)
                        .build());

        record.setWorkLocation(location);
        repository.save(record);
        return ResponseEntity.ok(Map.of("message", "勤務場所を「" + location + "」に登録しました！"));
    }

    // 【U-06】作業内容の登録（勤務地が会社以外の場合）
    @PostMapping("/report")
    @Transactional
    public ResponseEntity<?> saveReport(@RequestBody Map<String, String> body, HttpSession session) {
        Long empId = getCurrentEmpId(session);

        LocalDate today = LocalDate.now(JST);
        AttendanceRecord record = repository.findByEmployeeIdAndTargetDate(empId, today)
                .orElseGet(() -> AttendanceRecord.builder()
                        .employeeId(empId)
                        .targetDate(today)
                        .workStatus(WorkStatus.BEFORE_WORK)
                        .workLocation("オフィス")
                        .build());

        if ("オフィス".equals(record.getWorkLocation())) {
            return ResponseEntity.badRequest().body(Map.of("message", "作業内容の登録は勤務地が会社以外の場合のみ行えます。"));
        }

        record.setDailyReport(body.get("report"));
        repository.save(record);
        return ResponseEntity.ok(Map.of("message", "作業内容を登録しました！"));
    }
}