package com.example.attendance;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;

@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final EmployeeRepository employeeRepository;
    private final AttendanceRepository attendanceRepository;

    private static final ZoneId JST = ZoneId.of("Asia/Tokyo");

    @Override
    @Transactional
    public void run(String... args) {
        try {
            if (employeeRepository.count() > 0) {
                // 既存データの補正（上司フラグやパスワードが未設定なら補完する）
                for (Employee emp : employeeRepository.findAll()) {
                    boolean changed = false;
                    if ("01".equals(emp.getEmployeeNo()) && emp.getManager() == null) {
                        emp.setManager(true);
                        changed = true;
                    }
                    if (emp.getPassword() == null || emp.getPassword().isBlank()) {
                        emp.setPassword("1234");
                        changed = true;
                    }
                    if (changed) {
                        employeeRepository.save(emp);
                    }
                }
                return;
            }

            LocalDate today = LocalDate.now(JST);

            // 1. 社員データの登録（初期パスワードは全員 "1234"）
            Employee emp1 = employeeRepository.save(Employee.builder()
                    .employeeNo("01").name("山田太郎").department("開発第1部")
                    .phone("090-1234-5678").email("taro@example.com").note("")
                    .manager(true).password("1234").build());

            Employee emp2 = employeeRepository.save(Employee.builder()
                    .employeeNo("02").name("鈴木一郎").department("開発第1部")
                    .phone("080-3333-4444").email("suzuki@example.com").note("午前中外出")
                    .manager(false).password("1234").build());

            Employee emp3 = employeeRepository.save(Employee.builder()
                    .employeeNo("03").name("佐藤花子").department("開発第1部")
                    .phone("090-5555-6666").email("sato@example.com").note("")
                    .manager(false).password("1234").build());

            Employee emp4 = employeeRepository.save(Employee.builder()
                    .employeeNo("04").name("田中次郎").department("開発第1部")
                    .phone("090-7777-8888").email("tanaka@example.com").note("")
                    .manager(false).password("1234").build());

            // 2. 本日の打刻・勤務データ登録
            attendanceRepository.save(AttendanceRecord.builder()
                    .employeeId(emp1.getId()).targetDate(today)
                    .workStatus(WorkStatus.BEFORE_WORK).workLocation("-").build());

            attendanceRepository.save(AttendanceRecord.builder()
                    .employeeId(emp2.getId()).targetDate(today)
                    .workStatus(WorkStatus.BEFORE_WORK).workLocation("-").build());

            attendanceRepository.save(AttendanceRecord.builder()
                    .employeeId(emp3.getId()).targetDate(today)
                    .workStatus(WorkStatus.BEFORE_WORK).workLocation("-").build());

            attendanceRepository.save(AttendanceRecord.builder()
                    .employeeId(emp4.getId()).targetDate(today)
                    .workStatus(WorkStatus.BEFORE_WORK).workLocation("-").build());

            log.info("初期データの登録が正常に完了しました。");

        } catch (Exception e) {
            log.error("初期データ登録中にエラーが発生しました: {}", e.getMessage(), e);
        }
    }
}