package com.example.attendance;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DashboardApiController {

    private final AttendanceRepository repository;
    private final EmployeeRepository employeeRepository;

    private Long getCurrentEmpId(HttpSession session) {
        Long empId = (Long) session.getAttribute("loginEmpId");
        return (empId != null) ? empId : 1L;
    }

    // 現在の打刻状況を取得
    @GetMapping("/dashboard")
    public ResponseEntity<?> getDashboard(HttpSession session) {
        Long empId = getCurrentEmpId(session);
        Employee emp = employeeRepository.findById(empId).orElse(new Employee());

        AttendanceRecord record = repository.findByEmployeeIdAndTargetDate(empId, LocalDate.now())
                .orElseGet(() -> AttendanceRecord.builder()
                        .employeeId(empId)
                        .targetDate(LocalDate.now())
                        .workStatus(WorkStatus.BEFORE_WORK)
                        .workLocation("オフィス")
                        .dailyReport("")
                        .build());

        String location = record.getWorkLocation();
        if (location == null || location.isBlank() || location.equals("-") || location.equals("本社オフィス")) {
            location = "オフィス";
        }

        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("HH:mm");

        return ResponseEntity.ok(Map.of(
                "employeeName", emp.getName() != null ? emp.getName() : "山田太郎",
                "status", record.getWorkStatus().name(),
                "statusLabel", record.getWorkStatus().getLabel(),
                "clockInTime", record.getClockInTime() != null ? record.getClockInTime().format(fmt) : "",
                "clockOutTime", record.getClockOutTime() != null ? record.getClockOutTime().format(fmt) : "",
                "workLocation", location,
                "dailyReport", record.getDailyReport() != null ? record.getDailyReport() : ""
        ));
    }

    // 【U-02】打刻処理 (出勤, 退勤, 休憩)
    @PostMapping("/stamp")
    public ResponseEntity<?> stamp(@RequestBody Map<String, String> body, HttpSession session) {
        Long empId = getCurrentEmpId(session);
        String type = body.get("stampType");

        AttendanceRecord record = repository.findByEmployeeIdAndTargetDate(empId, LocalDate.now())
                .orElseGet(() -> AttendanceRecord.builder()
                        .employeeId(empId)
                        .targetDate(LocalDate.now())
                        .workStatus(WorkStatus.BEFORE_WORK)
                        .workLocation(body.getOrDefault("workLocation", "オフィス"))
                        .build());

        if (body.containsKey("workLocation")) {
            record.setWorkLocation(body.get("workLocation"));
        }

        LocalTime now = LocalTime.now();
        String message = "打刻が完了しました";

        switch (type) {
            case "CLOCK_IN" -> {
                record.setClockInTime(now);
                record.setWorkStatus(WorkStatus.WORKING);
                message = "出勤時刻を記録しました！";
            }
            case "CLOCK_OUT" -> {
                record.setClockOutTime(now);
                record.setWorkStatus(WorkStatus.LEFT);
                message = "退勤時刻を記録しました！";
            }
            case "BREAK_START" -> {
                record.setWorkStatus(WorkStatus.ON_BREAK);
                message = "休憩を開始しました。";
            }
            case "BREAK_END" -> {
                record.setWorkStatus(WorkStatus.WORKING);
                message = "休憩を終了しました。";
            }
        }
        repository.save(record);
        return ResponseEntity.ok(Map.of("message", message));
    }

    // 【U-03 新規】勤務場所の登録
    @PostMapping("/location")
    public ResponseEntity<?> saveLocation(@RequestBody Map<String, String> body, HttpSession session) {
        Long empId = getCurrentEmpId(session);
        String location = body.get("workLocation");

        if (location == null || location.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "勤務場所を選択してください。"));
        }

        AttendanceRecord record = repository.findByEmployeeIdAndTargetDate(empId, LocalDate.now())
                .orElseGet(() -> AttendanceRecord.builder()
                        .employeeId(empId)
                        .targetDate(LocalDate.now())
                        .workStatus(WorkStatus.BEFORE_WORK)
                        .build());

        record.setWorkLocation(location);
        repository.save(record);
        return ResponseEntity.ok(Map.of("message", "勤務場所を「" + location + "」に登録しました！"));
    }

    // 【U-06】作業内容の登録（勤務地が会社以外の場合）
    @PostMapping("/report")
    public ResponseEntity<?> saveReport(@RequestBody Map<String, String> body, HttpSession session) {
        Long empId = getCurrentEmpId(session);

        AttendanceRecord record = repository.findByEmployeeIdAndTargetDate(empId, LocalDate.now())
                .orElseGet(() -> AttendanceRecord.builder()
                        .employeeId(empId)
                        .targetDate(LocalDate.now())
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