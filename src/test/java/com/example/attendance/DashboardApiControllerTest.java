package com.example.attendance;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpSession;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DashboardApiControllerTest {

    @Mock
    private AttendanceRepository repository;

    @Mock
    private EmployeeRepository employeeRepository;

    @InjectMocks
    private DashboardApiController controller;

    @SuppressWarnings("unchecked")
    private Map<String, Object> bodyOf(ResponseEntity<?> res) {
        return (Map<String, Object>) res.getBody();
    }

    @Test
    void UT007_出勤打刻で新規レコード作成() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        when(repository.findByEmployeeIdAndTargetDate(eq(1L), any(LocalDate.class))).thenReturn(Optional.empty());

        ResponseEntity<?> res = controller.stamp(Map.of("stampType", "CLOCK_IN", "workLocation", "自宅"), session);

        assertEquals(HttpStatus.OK, res.getStatusCode());
        Map<String, Object> body = bodyOf(res);
        assertEquals("WORKING", body.get("status"));
        assertEquals("勤務中", body.get("statusLabel"));
        assertFalse(((String) body.get("clockInTime")).isEmpty());
        assertEquals("出勤時刻を記録しました！", body.get("message"));
        verify(repository, times(1)).save(any(AttendanceRecord.class));
    }

    @Test
    void UT008_既に出勤済みなら出勤時刻を上書きしない() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        AttendanceRecord existing = AttendanceRecord.builder()
                .employeeId(1L)
                .targetDate(LocalDate.now())
                .workStatus(WorkStatus.BEFORE_WORK)
                .clockInTime(LocalTime.of(9, 0))
                .build();
        when(repository.findByEmployeeIdAndTargetDate(eq(1L), any(LocalDate.class))).thenReturn(Optional.of(existing));

        ResponseEntity<?> res = controller.stamp(Map.of("stampType", "CLOCK_IN", "workLocation", "オフィス"), session);

        assertEquals(HttpStatus.OK, res.getStatusCode());
        assertEquals("09:00", bodyOf(res).get("clockInTime"));
    }

    @Test
    void UT009_休憩開始打刻() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        AttendanceRecord record = AttendanceRecord.builder()
                .employeeId(1L)
                .targetDate(LocalDate.now())
                .workStatus(WorkStatus.WORKING)
                .clockInTime(LocalTime.of(9, 0))
                .build();
        when(repository.findByEmployeeIdAndTargetDate(eq(1L), any(LocalDate.class))).thenReturn(Optional.of(record));

        ResponseEntity<?> res = controller.stamp(Map.of("stampType", "BREAK_START", "workLocation", "オフィス"), session);

        assertEquals(HttpStatus.OK, res.getStatusCode());
        assertNotNull(record.getBreakStartTime());
        assertEquals("ON_BREAK", bodyOf(res).get("status"));
        assertEquals("休憩中", bodyOf(res).get("statusLabel"));
        assertEquals("休憩を開始しました。", bodyOf(res).get("message"));
    }

    @Test
    void UT010_休憩終了で累計休憩時間が加算される() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        AttendanceRecord record = AttendanceRecord.builder()
                .employeeId(1L)
                .targetDate(LocalDate.now())
                .workStatus(WorkStatus.ON_BREAK)
                .clockInTime(LocalTime.of(9, 0))
                .breakStartTime(LocalTime.now().minusMinutes(30))
                .breakMinutes(15L)
                .build();
        when(repository.findByEmployeeIdAndTargetDate(eq(1L), any(LocalDate.class))).thenReturn(Optional.of(record));

        ResponseEntity<?> res = controller.stamp(Map.of("stampType", "BREAK_END", "workLocation", "オフィス"), session);

        assertEquals(HttpStatus.OK, res.getStatusCode());
        assertEquals(45L, record.getBreakMinutes());
        assertNull(record.getBreakStartTime());
        assertEquals("WORKING", bodyOf(res).get("status"));
        assertEquals("休憩を終了しました。", bodyOf(res).get("message"));
    }

    @Test
    void UT011_休憩中にそのまま退勤打刻() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        AttendanceRecord record = AttendanceRecord.builder()
                .employeeId(1L)
                .targetDate(LocalDate.now())
                .workStatus(WorkStatus.ON_BREAK)
                .clockInTime(LocalTime.of(9, 0))
                .breakStartTime(LocalTime.now().minusMinutes(10))
                .breakMinutes(50L)
                .build();
        when(repository.findByEmployeeIdAndTargetDate(eq(1L), any(LocalDate.class))).thenReturn(Optional.of(record));

        ResponseEntity<?> res = controller.stamp(Map.of("stampType", "CLOCK_OUT", "workLocation", "オフィス"), session);

        assertEquals(HttpStatus.OK, res.getStatusCode());
        assertEquals(60L, record.getBreakMinutes());
        assertNull(record.getBreakStartTime());
        assertNotNull(record.getClockOutTime());
        assertEquals("LEFT", bodyOf(res).get("status"));
        assertEquals("退勤済", bodyOf(res).get("statusLabel"));
    }

    @Test
    void UT012_打刻種別が空で400エラー() {
        MockHttpSession session = new MockHttpSession();
        ResponseEntity<?> res = controller.stamp(Map.of("stampType", ""), session);

        assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
        assertEquals("打刻種別が指定されていません。", bodyOf(res).get("message"));
        verify(repository, never()).save(any());
    }

    @Test
    void UT013_不正な打刻種別で400エラー() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        when(repository.findByEmployeeIdAndTargetDate(eq(1L), any(LocalDate.class))).thenReturn(Optional.empty());

        ResponseEntity<?> res = controller.stamp(Map.of("stampType", "INVALID"), session);

        assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
        assertEquals("不正な打刻種別です: INVALID", bodyOf(res).get("message"));
        verify(repository, never()).save(any());
    }

    @Test
    void UT014_勤務場所の登録成功() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        when(repository.findByEmployeeIdAndTargetDate(eq(1L), any(LocalDate.class))).thenReturn(Optional.empty());

        ResponseEntity<?> res = controller.saveLocation(Map.of("workLocation", "自宅"), session);

        assertEquals(HttpStatus.OK, res.getStatusCode());
        assertEquals("勤務場所を「自宅」に登録しました！", bodyOf(res).get("message"));

        ArgumentCaptor<AttendanceRecord> captor = ArgumentCaptor.forClass(AttendanceRecord.class);
        verify(repository, times(1)).save(captor.capture());
        assertEquals("自宅", captor.getValue().getWorkLocation());
    }

    @Test
    void UT015_勤務場所が空文字で400エラー() {
        MockHttpSession session = new MockHttpSession();
        ResponseEntity<?> res = controller.saveLocation(Map.of("workLocation", "   "), session);

        assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
        assertEquals("勤務場所を選択してください。", bodyOf(res).get("message"));
        verify(repository, never()).save(any());
    }

    @Test
    void UT016_会社以外の勤務場所なら作業内容登録成功() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        AttendanceRecord record = AttendanceRecord.builder()
                .employeeId(1L)
                .targetDate(LocalDate.now())
                .workLocation("自宅")
                .build();
        when(repository.findByEmployeeIdAndTargetDate(eq(1L), any(LocalDate.class))).thenReturn(Optional.of(record));

        ResponseEntity<?> res = controller.saveReport(Map.of("report", "API実装"), session);

        assertEquals(HttpStatus.OK, res.getStatusCode());
        assertEquals("作業内容を登録しました！", bodyOf(res).get("message"));
        assertEquals("API実装", record.getDailyReport());
        verify(repository, times(1)).save(record);
    }

    @Test
    void UT017_勤務場所がオフィスなら作業内容登録で400エラー() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        when(repository.findByEmployeeIdAndTargetDate(eq(1L), any(LocalDate.class))).thenReturn(Optional.empty());

        ResponseEntity<?> res = controller.saveReport(Map.of("report", "API実装"), session);

        assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
        assertEquals("作業内容の登録は勤務地が会社以外の場合のみ行えます。", bodyOf(res).get("message"));
        verify(repository, never()).save(any());
    }

    @Test
    void UT018_未ログインかつ勤怠レコードなしの初期表示() {
        MockHttpSession session = new MockHttpSession();
        when(employeeRepository.findById(1L)).thenReturn(Optional.empty());
        when(repository.findByEmployeeIdAndTargetDate(eq(1L), any(LocalDate.class))).thenReturn(Optional.empty());
        when(repository.findByEmployeeIdAndTargetDateBetween(eq(1L), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of());

        ResponseEntity<?> res = controller.getDashboard(session);
        Map<String, Object> body = bodyOf(res);

        assertEquals(HttpStatus.OK, res.getStatusCode());
        assertEquals("山田太郎", body.get("employeeName"));
        assertEquals("BEFORE_WORK", body.get("status"));
        assertEquals("オフィス", body.get("workLocation"));
        assertEquals("0時間", body.get("monthlyWorkTime"));
        assertEquals("0時間", body.get("monthlyOvertime"));
        assertEquals("正常", body.get("overtimeStatus"));
        assertEquals(0, body.get("monthlyWorkDays"));
    }

    @Test
    void UT019_勤務場所が本社オフィス等はオフィスに正規化される() {
        for (String rawLoc : List.of("本社オフィス", "-", "")) {
            MockHttpSession session = new MockHttpSession();
            session.setAttribute("loginEmpId", 1L);
            AttendanceRecord todayRec = AttendanceRecord.builder()
                    .employeeId(1L)
                    .targetDate(LocalDate.now())
                    .workStatus(WorkStatus.BEFORE_WORK)
                    .workLocation(rawLoc)
                    .build();

            when(employeeRepository.findById(1L)).thenReturn(Optional.of(Employee.builder().name("山田太郎").build()));
            when(repository.findByEmployeeIdAndTargetDate(eq(1L), any(LocalDate.class))).thenReturn(Optional.of(todayRec));
            when(repository.findByEmployeeIdAndTargetDateBetween(eq(1L), any(LocalDate.class), any(LocalDate.class)))
                    .thenReturn(List.of());

            Map<String, Object> body = bodyOf(controller.getDashboard(session));
            assertEquals("オフィス", body.get("workLocation"));
        }
    }

    @Test
    void UT020_月間8時間労働1日は残業0時間() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        AttendanceRecord rec = AttendanceRecord.builder()
                .employeeId(1L)
                .targetDate(LocalDate.now().withDayOfMonth(1))
                .workStatus(WorkStatus.LEFT)
                .clockInTime(LocalTime.of(9, 0))
                .clockOutTime(LocalTime.of(18, 0))
                .breakMinutes(60L)
                .build();

        when(employeeRepository.findById(1L)).thenReturn(Optional.of(Employee.builder().name("山田太郎").build()));
        when(repository.findByEmployeeIdAndTargetDate(eq(1L), any(LocalDate.class))).thenReturn(Optional.empty());
        when(repository.findByEmployeeIdAndTargetDateBetween(eq(1L), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(rec));

        Map<String, Object> body = bodyOf(controller.getDashboard(session));
        assertEquals("8時間", body.get("monthlyWorkTime"));
        assertEquals("0時間", body.get("monthlyOvertime"));
        assertEquals("正常", body.get("overtimeStatus"));
        assertEquals("green", body.get("overtimeColor"));
        assertEquals(1, body.get("monthlyWorkDays"));
    }

    @Test
    void UT021_残業合計29時間59分は正常とgreen() {
        // 残業7h×4日(28h) + 残業1h59m×1日 = 29時間59分
        List<AttendanceRecord> records = List.of(
                createRecord(LocalTime.of(8, 0), LocalTime.of(23, 0), 0L),
                createRecord(LocalTime.of(8, 0), LocalTime.of(23, 0), 0L),
                createRecord(LocalTime.of(8, 0), LocalTime.of(23, 0), 0L),
                createRecord(LocalTime.of(8, 0), LocalTime.of(23, 0), 0L),
                createRecord(LocalTime.of(8, 0), LocalTime.of(17, 59), 0L)
        );
        Map<String, Object> body = executeDashboardWithRecords(records);
        assertEquals("29時間", body.get("monthlyOvertime"));
        assertEquals("正常", body.get("overtimeStatus"));
        assertEquals("green", body.get("overtimeColor"));
    }

    @Test
    void UT022_残業合計30時間00分は注意とorange() {
        // 残業6h×5日 = 30時間00分
        List<AttendanceRecord> records = List.of(
                createRecord(LocalTime.of(8, 0), LocalTime.of(22, 0), 0L),
                createRecord(LocalTime.of(8, 0), LocalTime.of(22, 0), 0L),
                createRecord(LocalTime.of(8, 0), LocalTime.of(22, 0), 0L),
                createRecord(LocalTime.of(8, 0), LocalTime.of(22, 0), 0L),
                createRecord(LocalTime.of(8, 0), LocalTime.of(22, 0), 0L)
        );
        Map<String, Object> body = executeDashboardWithRecords(records);
        assertEquals("30時間", body.get("monthlyOvertime"));
        assertEquals("注意", body.get("overtimeStatus"));
        assertEquals("orange", body.get("overtimeColor"));
    }

    @Test
    void UT023_残業合計44時間59分は注意とorange() {
        // 残業7h×6日(42h) + 残業2h59m×1日 = 44時間59分
        List<AttendanceRecord> records = List.of(
                createRecord(LocalTime.of(8, 0), LocalTime.of(23, 0), 0L),
                createRecord(LocalTime.of(8, 0), LocalTime.of(23, 0), 0L),
                createRecord(LocalTime.of(8, 0), LocalTime.of(23, 0), 0L),
                createRecord(LocalTime.of(8, 0), LocalTime.of(23, 0), 0L),
                createRecord(LocalTime.of(8, 0), LocalTime.of(23, 0), 0L),
                createRecord(LocalTime.of(8, 0), LocalTime.of(23, 0), 0L),
                createRecord(LocalTime.of(8, 0), LocalTime.of(18, 59), 0L)
        );
        Map<String, Object> body = executeDashboardWithRecords(records);
        assertEquals("44時間", body.get("monthlyOvertime"));
        assertEquals("注意", body.get("overtimeStatus"));
        assertEquals("orange", body.get("overtimeColor"));
    }

    @Test
    void UT024_残業合計45時間00分は超過とred() {
        // 残業7h×6日(42h) + 残業3h×1日 = 45時間00分
        List<AttendanceRecord> records = List.of(
                createRecord(LocalTime.of(8, 0), LocalTime.of(23, 0), 0L),
                createRecord(LocalTime.of(8, 0), LocalTime.of(23, 0), 0L),
                createRecord(LocalTime.of(8, 0), LocalTime.of(23, 0), 0L),
                createRecord(LocalTime.of(8, 0), LocalTime.of(23, 0), 0L),
                createRecord(LocalTime.of(8, 0), LocalTime.of(23, 0), 0L),
                createRecord(LocalTime.of(8, 0), LocalTime.of(23, 0), 0L),
                createRecord(LocalTime.of(8, 0), LocalTime.of(19, 0), 0L)
        );
        Map<String, Object> body = executeDashboardWithRecords(records);
        assertEquals("45時間", body.get("monthlyOvertime"));
        assertEquals("超過", body.get("overtimeStatus"));
        assertEquals("red", body.get("overtimeColor"));
    }

    @Test
    void UT025_当日勤務中と休憩中のリアルタイム労働時間集計() {
        // パターン1: 当日勤務中（2時間前に出勤）
        AttendanceRecord workingRec = AttendanceRecord.builder()
                .employeeId(1L)
                .targetDate(LocalDate.now())
                .workStatus(WorkStatus.WORKING)
                .clockInTime(LocalTime.now().minusHours(2))
                .breakMinutes(0L)
                .build();
        Map<String, Object> body1 = executeDashboardWithRecords(List.of(workingRec));
        assertEquals("2時間", body1.get("monthlyWorkTime"));
        assertEquals(1, body1.get("monthlyWorkDays"));

        // パターン2: 当日休憩中（9:00出勤、12:00休憩開始 → 3時間）
        AttendanceRecord breakRec = AttendanceRecord.builder()
                .employeeId(1L)
                .targetDate(LocalDate.now())
                .workStatus(WorkStatus.ON_BREAK)
                .clockInTime(LocalTime.of(9, 0))
                .breakStartTime(LocalTime.of(12, 0))
                .breakMinutes(0L)
                .build();
        Map<String, Object> body2 = executeDashboardWithRecords(List.of(breakRec));
        assertEquals("3時間", body2.get("monthlyWorkTime"));
        assertEquals(1, body2.get("monthlyWorkDays"));
    }

    private AttendanceRecord createRecord(LocalTime in, LocalTime out, long breakMinutes) {
        return AttendanceRecord.builder()
                .employeeId(1L)
                .targetDate(LocalDate.now().withDayOfMonth(1))
                .workStatus(WorkStatus.LEFT)
                .clockInTime(in)
                .clockOutTime(out)
                .breakMinutes(breakMinutes)
                .build();
    }

    private Map<String, Object> executeDashboardWithRecords(List<AttendanceRecord> records) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(Employee.builder().name("山田太郎").build()));
        when(repository.findByEmployeeIdAndTargetDate(eq(1L), any(LocalDate.class))).thenReturn(Optional.empty());
        when(repository.findByEmployeeIdAndTargetDateBetween(eq(1L), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(records);
        return bodyOf(controller.getDashboard(session));
    }
}